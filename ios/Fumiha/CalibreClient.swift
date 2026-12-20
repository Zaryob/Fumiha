import Foundation
import FumihaKit

extension CalibreUiFeed: @retroactive @unchecked Sendable {}

/// Native iOS OPDS / Calibre Content Server client using `URLSession` and `XMLParser`.
/// Network calls run ONLY when the user explicitly opens and connects to Calibre.
enum CalibreClient {
    enum ClientError: Error, LocalizedError {
        case invalidAddress
        case authenticationRequired
        case requestFailed(String)

        var errorDescription: String? {
            switch self {
            case .invalidAddress: return "Enter an HTTP or HTTPS server address."
            case .authenticationRequired: return "Authentication failed."
            case let .requestFailed(msg): return msg
            }
        }
    }

    static func validateRootAddress(_ raw: String) throws -> URL {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let components = URLComponents(string: trimmed),
              let scheme = components.scheme?.lowercased(),
              scheme == "http" || scheme == "https",
              components.host?.isEmpty == false, components.user == nil, components.password == nil,
              components.query == nil, components.fragment == nil,
              let url = components.url
        else {
            throw ClientError.invalidAddress
        }
        return url.lastPathComponent == "opds" ? url : url.appendingPathComponent("opds")
    }

    static func fetchFeed(
        url: URL,
        rootURL: URL,
        username: String,
        password: String
    ) async throws -> CalibreUiFeed {
        guard sameOrigin(url, rootURL) else { throw ClientError.invalidAddress }
        let session = makeSession(url: rootURL, username: username, password: password)
        defer { session.invalidateAndCancel() }
        let (data, response) = try await session.data(
            for: request(url, accept: "application/atom+xml, application/xml, text/xml")
        )
        try validate(response)
        return try parseAtomFeed(data: data, feedURL: response.url ?? url, rootURL: rootURL)
    }

    static func downloadBook(
        from url: URL,
        mime: String,
        fileExtension: String,
        suggestedName: String,
        username: String,
        password: String
    ) async throws -> URL {
        let session = makeSession(url: url, username: username, password: password)
        defer { session.invalidateAndCancel() }
        let (file, response) = try await session.download(for: request(url, accept: mime))
        defer { try? FileManager.default.removeItem(at: file) }
        try validate(response)
        let safeTitle = suggestedName
            .replacingOccurrences(of: "/", with: "-")
            .replacingOccurrences(of: ":", with: "-")
        let ext = fileExtension.lowercased()
        let tempDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("FumihaCalibre-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
        let dest = tempDir.appendingPathComponent("\(safeTitle.isEmpty ? "book" : safeTitle).\(ext)")
        do {
            try FileManager.default.moveItem(at: file, to: dest)
        } catch {
            try? FileManager.default.removeItem(at: tempDir)
            throw error
        }
        return dest
    }

    static func searchURL(for feed: CalibreUiFeed, query: String, rootURL: URL) -> URL? {
        guard let template = feed.searchTemplate, !template.isEmpty else { return nil }
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        guard let encoded = query.addingPercentEncoding(withAllowedCharacters: allowed) else { return nil }
        let filled = template
            .replacingOccurrences(of: "{searchTerms}", with: encoded)
            .replacingOccurrences(of: "%7BsearchTerms%7D", with: encoded, options: .caseInsensitive)
        guard let base = URL(string: feed.url), let resolved = URL(string: filled, relativeTo: base)?.absoluteURL else {
            return nil
        }
        return sameOrigin(resolved, rootURL) ? resolved : nil
    }

    private static func request(_ url: URL, accept: String) -> URLRequest {
        var request = URLRequest(url: url, timeoutInterval: 20)
        request.setValue(accept, forHTTPHeaderField: "Accept")
        return request
    }

    private static func makeSession(url: URL, username: String, password: String) -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.urlCredentialStorage = nil
        let delegate = ServerDelegate(server: url, username: username, password: password)
        return URLSession(configuration: configuration, delegate: delegate, delegateQueue: nil)
    }

    // Match Android's Calibre client. Wait for a challenge and scope credentials to this server.
    private final class ServerDelegate: NSObject, URLSessionTaskDelegate {
        let server: URL
        let username: String
        let password: String

        init(server: URL, username: String, password: String) {
            self.server = server
            self.username = username.trimmingCharacters(in: .whitespacesAndNewlines)
            self.password = password
        }

        func urlSession(_ session: URLSession, task: URLSessionTask,
                        willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest) async -> URLRequest? {
            guard let url = request.url, CalibreClient.sameOrigin(url, server) else { return nil }
            return request
        }

        func urlSession(_ session: URLSession, task: URLSessionTask,
                        didReceive challenge: URLAuthenticationChallenge) async
            -> (URLSession.AuthChallengeDisposition, URLCredential?) {
            let space = challenge.protectionSpace
            if space.authenticationMethod == NSURLAuthenticationMethodServerTrust {
                return (.performDefaultHandling, nil)
            }
            guard challenge.previousFailureCount == 0, !username.isEmpty,
                  CalibreClient.acceptsChallenge(space, server: server) else {
                return (.rejectProtectionSpace, nil)
            }
            return (.useCredential, URLCredential(user: username, password: password, persistence: .none))
        }
    }

    private static func port(_ url: URL) -> Int {
        url.port ?? (url.scheme?.lowercased() == "https" ? 443 : 80)
    }

    static func acceptsChallenge(_ space: URLProtectionSpace, server: URL) -> Bool {
        guard !space.isProxy(), space.host.lowercased() == server.host?.lowercased(),
              space.protocol?.lowercased() == server.scheme?.lowercased(),
              space.port == port(server) else { return false }
        return space.authenticationMethod == NSURLAuthenticationMethodHTTPDigest ||
            (space.authenticationMethod == NSURLAuthenticationMethodHTTPBasic && server.scheme?.lowercased() == "https")
    }

    private static func validate(_ response: URLResponse) throws {
        guard let http = response as? HTTPURLResponse else {
            throw ClientError.requestFailed("No HTTP response")
        }
        if http.statusCode == 401 || http.statusCode == 403 {
            throw ClientError.authenticationRequired
        }
        guard (200..<300).contains(http.statusCode) else {
            throw ClientError.requestFailed("HTTP \(http.statusCode)")
        }
    }

    static func sameOrigin(_ lhs: URL, _ rhs: URL) -> Bool {
        lhs.user == nil && lhs.password == nil && lhs.fragment == nil
            && lhs.scheme?.lowercased() == rhs.scheme?.lowercased()
            && lhs.host?.lowercased() == rhs.host?.lowercased()
            && port(lhs) == port(rhs)
    }

    // MARK: - Pure Offline OPDS Atom XML Parser

    static func parseAtomFeed(data: Data, feedURL: URL, rootURL: URL) throws -> CalibreUiFeed {
        let delegate = OpdsXmlDelegate(feedURL: feedURL, rootURL: rootURL)
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        guard parser.parse() else {
            throw ClientError.requestFailed("Invalid OPDS Atom XML feed")
        }
        return CalibreUiFeed(
            url: feedURL.absoluteString,
            title: delegate.feedTitle.isEmpty ? "Calibre" : delegate.feedTitle,
            entries: delegate.entries,
            nextUrl: delegate.nextUrl,
            previousUrl: delegate.previousUrl,
            searchTemplate: delegate.searchTemplate
        )
    }

    private final class OpdsXmlDelegate: NSObject, XMLParserDelegate {
        private let feedURL: URL
        private let rootURL: URL

        var feedTitle = ""
        var entries: [CalibreUiEntry] = []
        var nextUrl: String?
        var previousUrl: String?
        var searchTemplate: String?

        private var inEntry = false
        private var inAuthor = false
        private var entryTitle = ""
        private var entryAuthors: [String] = []
        private var entryCatalogUrl: String?
        private var entryDownloads: [CalibreUiDownload] = []
        private var buffer = ""

        init(feedURL: URL, rootURL: URL) {
            self.feedURL = feedURL
            self.rootURL = rootURL
        }

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            buffer = ""
            switch local {
            case "entry":
                inEntry = true
                entryTitle = ""
                entryAuthors = []
                entryCatalogUrl = nil
                entryDownloads = []
            case "author" where inEntry:
                inAuthor = true
            case "link":
                let href = attributeDict["href"] ?? ""
                let rel = (attributeDict["rel"] ?? "").lowercased()
                let type = (attributeDict["type"] ?? "").lowercased()
                guard !href.isEmpty,
                      let resolved = URL(string: href, relativeTo: feedURL)?.absoluteURL,
                      CalibreClient.sameOrigin(resolved, rootURL)
                else { return }

                if !inEntry {
                    if rel == "next" { nextUrl = resolved.absoluteString }
                    else if rel == "previous" || rel == "prev" { previousUrl = resolved.absoluteString }
                    else if rel == "search" && (type.contains("atom+xml") || type.contains("opds") || href.contains("{searchTerms}")) {
                        if href.contains("{searchTerms}") {
                            searchTemplate = resolved.absoluteString
                                .replacingOccurrences(of: "%7BsearchTerms%7D", with: "{searchTerms}", options: .caseInsensitive)
                        } else if type.contains("atom+xml") {
                            let sep = resolved.absoluteString.contains("?") ? "&" : "?"
                            searchTemplate = "\(resolved.absoluteString)\(sep)query={searchTerms}"
                        }
                    }
                } else {
                    if rel.hasPrefix("http://opds-spec.org/acquisition") || rel.contains("acquisition") {
                        if let format = BookFormat.companion.detect(name: resolved.lastPathComponent, mime: type) {
                            entryDownloads.append(CalibreUiDownload(url: resolved.absoluteString, format: format))
                        }
                    } else if type.contains("application/atom+xml") || type.contains("profile=opds-catalog") {
                        if entryCatalogUrl == nil {
                            entryCatalogUrl = resolved.absoluteString
                        }
                    }
                }
            default:
                break
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            buffer += string
        }

        func parser(
            _ parser: XMLParser,
            didEndElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            let text = buffer.trimmingCharacters(in: .whitespacesAndNewlines)
            switch local {
            case "title":
                if inEntry {
                    if entryTitle.isEmpty { entryTitle = text }
                } else if feedTitle.isEmpty {
                    feedTitle = text
                }
            case "name" where inAuthor && inEntry:
                if !text.isEmpty { entryAuthors.append(text) }
            case "author":
                inAuthor = false
            case "entry":
                entries.append(
                    CalibreUiEntry(
                        title: entryTitle.isEmpty ? "Untitled" : entryTitle,
                        author: entryAuthors.joined(separator: ", "),
                        catalogUrl: entryDownloads.isEmpty ? entryCatalogUrl : nil,
                        downloads: entryDownloads
                    )
                )
                inEntry = false
            default:
                break
            }
            buffer = ""
        }
    }
}
