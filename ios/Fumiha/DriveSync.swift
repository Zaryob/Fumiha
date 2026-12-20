import AuthenticationServices
import CryptoKit
import Foundation
import FumihaKit
import Security
import UIKit

/// Sync through the reader's own Google Drive: the one file in the app's hidden Drive folder that
/// Android writes as well, holding the same SyncState and merged the same way (planSync and
/// mergeSync in the shared data module). Fumiha keeps no account and runs no server.
///
/// Signing in is OAuth 2.0 for installed apps with PKCE, in the system browser sheet
/// (ASWebAuthenticationSession), and the tokens live in the Keychain. Everything else is Drive REST
/// v3 over URLSession: no third-party SDK. Without a client id in the build the option is hidden.
final class DriveSync: @unchecked Sendable {
    static let fileName = "fumiha-sync.json"

    private static let scope = "https://www.googleapis.com/auth/drive.appdata"
    private static let authorizeURL = "https://accounts.google.com/o/oauth2/v2/auth"
    private static let tokenURL = "https://oauth2.googleapis.com/token"
    private static let revokeURL = "https://oauth2.googleapis.com/revoke"
    private static let filesURL = "https://www.googleapis.com/drive/v3/files"
    private static let uploadURL = "https://www.googleapis.com/upload/drive/v3/files"
    private static let attempts = 3

    private enum Account {
        static let refresh = "refresh"
        static let access = "access"
        static let expires = "expires"
    }

    private let clientID: String
    private let tokens: TokenStoring
    private let defaults: UserDefaults
    private let fixedSupport: URL?
    private let session: URLSession
    private var webSession: ASWebAuthenticationSession?
    private var presenter: WebAuthPresenter?

    /// The client id comes from the build setting FUMIHA_GOOGLE_IOS_CLIENT_ID, through Info.plist.
    /// A build without one offers no Drive: an unset setting can reach the plist as its own name.
    static var configuredClientID: String {
        let raw = Bundle.main.object(forInfoDictionaryKey: "FumihaGoogleIOSClientID") as? String ?? ""
        return normalize(raw)
    }

    private static func normalize(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.contains("$(") ? "" : trimmed
    }

    /// In the app, the user's Keychain and the app's settings. A test gives its own token store,
    /// settings, a folder for what this device keeps, and a session whose requests it answers.
    init(
        clientID: String? = nil,
        tokens: TokenStoring = KeychainTokenStore(service: "io.github.zaryob.fumiha.drive"),
        defaults: UserDefaults = .standard,
        support: URL? = nil,
        session: URLSession = .shared
    ) {
        self.clientID = Self.normalize(clientID ?? Self.configuredClientID)
        self.tokens = tokens
        self.defaults = defaults
        self.fixedSupport = support
        self.session = session
    }

    /// Whether this build carries an iOS OAuth client.
    var available: Bool { !clientID.isEmpty }

    /// Whether a Google account is connected here.
    var connected: Bool { tokens.read(Account.refresh) != nil }

    /// Whether the reader chose Drive and it is the provider that syncs. A connected account that
    /// was turned off keeps its token, so choosing Drive again needs no browser.
    var enabled: Bool {
        get { defaults.bool(forKey: "sync.drive.on") }
        set { defaults.set(newValue, forKey: "sync.drive.on") }
    }

    /// The provider running now: chosen, with an account behind it.
    var active: Bool { connected && enabled }

    var lastSync: Date? {
        let seconds = defaults.double(forKey: "sync.drive.last")
        return seconds > 0 ? Date(timeIntervalSince1970: seconds) : nil
    }

    /// Chosen from the settings: one provider at a time, so iCloud goes off. Its copy stays, and
    /// turning iCloud back on merges again.
    func chooseDrive(_ icloud: ICloudSync) {
        icloud.enabled = false
        enabled = true
    }

    /// iCloud chosen instead: Drive goes off and keeps its token for a later return.
    func chooseICloud(_ icloud: ICloudSync) {
        enabled = false
        icloud.enabled = true
    }

    // MARK: - Signing in

    /// An installed-app client answers at its own reversed id.
    var redirectScheme: String {
        clientID.split(separator: ".").reversed().joined(separator: ".")
    }
    private var redirectURI: String { "\(redirectScheme):/oauth2redirect" }

    /// Opens Google's consent screen and keeps the tokens that come back. Call on the main thread.
    @MainActor
    func signIn(presentationAnchor anchor: ASPresentationAnchor) async throws {
        guard available else { throw DriveError.notConfigured }
        let verifier = PKCE.verifier()
        let state = PKCE.verifier()
        defer {
            webSession = nil
            presenter = nil
        }
        var components = URLComponents(string: Self.authorizeURL)!
        components.queryItems = [
            URLQueryItem(name: "client_id", value: clientID),
            URLQueryItem(name: "redirect_uri", value: redirectURI),
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "scope", value: Self.scope),
            // A refresh token is what keeps the reader signed in between syncs.
            URLQueryItem(name: "access_type", value: "offline"),
            URLQueryItem(name: "code_challenge", value: PKCE.challenge(for: verifier)),
            URLQueryItem(name: "code_challenge_method", value: "S256"),
            URLQueryItem(name: "state", value: state),
        ]
        let callback = try await openBrowser(components.url!, anchor: anchor)
        try await finishSignIn(callback, verifier: verifier, state: state)
    }

    /// The browser sheet, kept alive until the user answers.
    @MainActor
    private func openBrowser(_ url: URL, anchor: ASPresentationAnchor) async throws -> URL {
        try await withCheckedThrowingContinuation { continuation in
            let presenter = WebAuthPresenter(anchor: anchor)
            let session = ASWebAuthenticationSession(url: url, callbackURLScheme: redirectScheme) { url, error in
                if let error {
                    continuation.resume(throwing: error)
                } else if let url {
                    continuation.resume(returning: url)
                } else {
                    continuation.resume(throwing: DriveError.cancelled)
                }
            }
            session.presentationContextProvider = presenter
            // The Google session already on the device is the account the reader expects.
            session.prefersEphemeralWebBrowserSession = false
            self.presenter = presenter
            webSession = session
            if !session.start() {
                continuation.resume(throwing: DriveError.cancelled)
            }
        }
    }

    private func finishSignIn(_ callback: URL, verifier: String, state: String) async throws {
        guard let items = URLComponents(url: callback, resolvingAgainstBaseURL: false)?.queryItems else {
            throw DriveError.badAnswer
        }
        let fields = Dictionary(items.compactMap { item in item.value.map { (item.name, $0) } }, uniquingKeysWith: { first, _ in first })
        guard fields["state"] == state else { throw DriveError.badAnswer }
        guard let code = fields["code"], !code.isEmpty else { throw DriveError.cancelled }
        let answer = try await postForm(Self.tokenURL, fields: [
            "client_id": clientID,
            "code": code,
            "code_verifier": verifier,
            "redirect_uri": redirectURI,
            "grant_type": "authorization_code",
        ])
        guard let refresh = answer["refresh_token"] as? String, !refresh.isEmpty else {
            throw DriveError.badAnswer
        }
        try tokens.write(refresh, account: Account.refresh)
        try storeAccess(answer)
        // A first sync starts afresh, as on Android; what this device kept for the old copy is stale.
        try? FileManager.default.removeItem(at: baseURL)
    }

    private func storeAccess(_ answer: [String: Any]) throws {
        guard let access = answer["access_token"] as? String else { return }
        let seconds = (answer["expires_in"] as? NSNumber)?.doubleValue ?? 3600
        try tokens.write(access, account: Account.access)
        try tokens.write(String(Date().timeIntervalSince1970 + seconds), account: Account.expires)
    }

    /// The token that opens the folder, refreshed when it has run out. Call off the main thread.
    private func accessToken() async throws -> String {
        let now = Date().timeIntervalSince1970
        if let access = tokens.read(Account.access),
           let expires = tokens.read(Account.expires).flatMap(Double.init),
           expires > now + 60 {
            return access
        }
        guard let refresh = tokens.read(Account.refresh) else { throw DriveError.notConnected }
        let answer = try await postForm(Self.tokenURL, fields: [
            "client_id": clientID,
            "refresh_token": refresh,
            "grant_type": "refresh_token",
        ])
        guard let access = answer["access_token"] as? String else { throw DriveError.noAccess }
        try storeAccess(answer)
        return access
    }

    // MARK: - Syncing

    /// A sync that has written Drive and waits for this device to take `merged`; see `accept`.
    struct Pending {
        let merged: SyncState
        fileprivate let json: String
        fileprivate let account: String
    }

    /// Merges `local` with the Drive copy and writes the result back, like Android's DriveSync:
    /// read, plan, check the copy did not change meanwhile, then write. A copy that is there but
    /// cannot be read stops the sync with an error and nothing is written. Call off the main thread.
    func sync(local: SyncState) async throws -> Pending {
        guard let account = tokens.read(Account.refresh) else { throw DriveError.notConnected }
        try? FileManager.default.removeItem(at: supportDirectory.appendingPathComponent("before-last-sync.json"))
        let base = try? String(contentsOf: baseURL, encoding: .utf8)
        for _ in 0..<Self.attempts {
            let token = try await accessToken()
            let fileID = try await findFile(token: token)
            var remote: (id: String, text: String, etag: String?)?
            if let fileID {
                let (text, etag) = try await download(fileID, token: token)
                remote = (fileID, text, etag)
            }
            let plan = try LibrarySyncKt.planSync(local: local, remotes: remote.map { [$0.text] } ?? [], base: base)
            let json = plan.merged.toJson()
            if plan.write {
                if let remote {
                    // Another device may have written since this one read: re-read rather than write over it.
                    let (md5, etag) = try await metadata(remote.id, token: token)
                    guard holds(md5: md5, text: remote.text) else { continue }
                    do {
                        try await upload(remote.id, json: json, etag: etag ?? remote.etag, token: token)
                    } catch DriveError.conflict {
                        continue
                    }
                } else {
                    // Two devices that found none at once may each have made one; the later one replans.
                    guard try await findFile(token: token) == nil else { continue }
                    try await upload(nil, json: json, etag: nil, token: token)
                }
            }
            return Pending(merged: plan.merged, json: json, account: account)
        }
        throw DriveError.unstable
    }

    /// Records that this device now holds what `pending` wrote, so the next sync knows what was
    /// removed since. Call only once the merged state is taken in full.
    func accept(_ pending: Pending) throws {
        guard tokens.read(Account.refresh) == pending.account else { return }
        try FileManager.default.createDirectory(at: supportDirectory, withIntermediateDirectories: true)
        try pending.json.write(to: baseURL, atomically: true, encoding: .utf8)
        defaults.set(Date().timeIntervalSince1970, forKey: "sync.drive.last")
    }

    /// Deletes the Drive copy, takes back the permission and forgets the account. What is on this
    /// device stays. Without a connection the local account is still forgotten, as on Android.
    func disconnectAndDelete() async {
        if let token = try? await accessToken() {
            if let fileID = try? await findFile(token: token) {
                var request = URLRequest(url: URL(string: "\(Self.filesURL)/\(fileID)")!)
                request.httpMethod = "DELETE"
                request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
                _ = try? await session.data(for: request)
            }
        }
        if let refresh = tokens.read(Account.refresh) {
            _ = try? await postForm(Self.revokeURL, fields: ["token": refresh])
        }
        try? FileManager.default.removeItem(at: baseURL)
        tokens.clear()
        defaults.removeObject(forKey: "sync.drive.on")
        defaults.removeObject(forKey: "sync.drive.last")
    }

    // MARK: - Drive REST

    /// The one file's id, or nil when this folder has none.
    private func findFile(token: String) async throws -> String? {
        var components = URLComponents(string: Self.filesURL)!
        components.queryItems = [
            URLQueryItem(name: "spaces", value: "appDataFolder"),
            // All devices take the first file made, when a race left two.
            URLQueryItem(name: "orderBy", value: "createdTime"),
            URLQueryItem(name: "fields", value: "files(id)"),
            URLQueryItem(name: "q", value: "name = '\(Self.fileName)'"),
        ]
        let (data, _) = try await get(components.url!, token: token)
        let files = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        let id = (files?["files"] as? [[String: Any]])?.first?["id"] as? String
        return (id?.isEmpty == false) ? id : nil
    }

    private func download(_ fileID: String, token: String) async throws -> (String, String?) {
        var components = URLComponents(string: "\(Self.filesURL)/\(fileID)")!
        components.queryItems = [URLQueryItem(name: "alt", value: "media")]
        let (data, response) = try await get(components.url!, token: token)
        guard let text = String(data: data, encoding: .utf8) else { throw DriveError.unreadable }
        return (text, response.value(forHTTPHeaderField: "ETag"))
    }

    private func metadata(_ fileID: String, token: String) async throws -> (String?, String?) {
        var components = URLComponents(string: "\(Self.filesURL)/\(fileID)")!
        components.queryItems = [URLQueryItem(name: "fields", value: "md5Checksum")]
        let (data, response) = try await get(components.url!, token: token)
        let file = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        return (file?["md5Checksum"] as? String, response.value(forHTTPHeaderField: "ETag"))
    }

    /// Whether the Drive copy is still the `text` read from it. A missing md5 says nothing changed.
    private func holds(md5: String?, text: String) -> Bool {
        guard let md5, !md5.isEmpty else { return true }
        let mine = Insecure.MD5.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined()
        return md5.lowercased() == mine
    }

    private func upload(_ fileID: String?, json: String, etag: String?, token: String) async throws {
        if let fileID {
            var components = URLComponents(string: "\(Self.uploadURL)/\(fileID)")!
            components.queryItems = [URLQueryItem(name: "uploadType", value: "media")]
            var request = URLRequest(url: components.url!)
            request.httpMethod = "PATCH"
            authorize(&request, token: token)
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            // The copy must be the one just read; 412 means another device got there first.
            if let etag { request.setValue(etag, forHTTPHeaderField: "If-Match") }
            request.httpBody = Data(json.utf8)
            _ = try await send(request)
            return
        }
        let boundary = "fumiha\(PKCE.verifier())"
        let metadata = try JSONSerialization.data(withJSONObject: [
            "name": Self.fileName,
            "parents": ["appDataFolder"],
        ])
        var body = Data()
        body.append("--\(boundary)\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".data(using: .utf8)!)
        body.append(metadata)
        body.append("\r\n--\(boundary)\r\nContent-Type: application/json\r\n\r\n".data(using: .utf8)!)
        body.append(Data(json.utf8))
        body.append("\r\n--\(boundary)--".data(using: .utf8)!)
        var components = URLComponents(string: Self.uploadURL)!
        components.queryItems = [URLQueryItem(name: "uploadType", value: "multipart")]
        var request = URLRequest(url: components.url!)
        request.httpMethod = "POST"
        authorize(&request, token: token)
        request.setValue("multipart/related; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        request.httpBody = body
        _ = try await send(request)
    }

    private func authorize(_ request: inout URLRequest, token: String) {
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
    }

    private func get(_ url: URL, token: String) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url)
        authorize(&request, token: token)
        return try await send(request)
    }

    private func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw DriveError.badAnswer }
        switch http.statusCode {
        case 200..<300: return (data, http)
        case 412: throw DriveError.conflict
        default: throw DriveError.http(http.statusCode)
        }
    }

    private func postForm(_ url: String, fields: [String: String]) async throws -> [String: Any] {
        var request = URLRequest(url: URL(string: url)!)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.httpBody = Data(fields.map { "\(escape($0.key))=\(escape($0.value))" }.joined(separator: "&").utf8)
        let (data, response) = try await session.data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else { throw DriveError.http(status) }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
    }

    private func escape(_ text: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return text.addingPercentEncoding(withAllowedCharacters: allowed) ?? text
    }

    // MARK: - What this device keeps

    private var supportDirectory: URL {
        let directory = fixedSupport ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Sync", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory
    }
    private var baseURL: URL { supportDirectory.appendingPathComponent("drive-base.json") }
}

/// The browser sheet needs the window it is shown over.
private final class WebAuthPresenter: NSObject, ASWebAuthenticationPresentationContextProviding {
    private let anchor: ASPresentationAnchor

    init(anchor: ASPresentationAnchor) {
        self.anchor = anchor
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        anchor
    }
}

enum DriveError: LocalizedError, Equatable {
    case notConfigured
    case notConnected
    case noAccess
    case cancelled
    case badAnswer
    case unreadable
    case conflict
    case unstable
    case http(Int)

    var errorDescription: String? {
        switch self {
        case .notConfigured: "Google Drive sync is not set up in this build."
        case .notConnected: "No Google account is connected."
        case .noAccess: "Google did not hand out an access token."
        case .cancelled: "Google sign-in was cancelled."
        case .badAnswer: "Google's answer could not be read."
        case .unreadable: "The Drive copy could not be read."
        case .conflict: "The Drive copy changed while syncing."
        case .unstable: "The Drive copy kept changing."
        case .http(let code): "Drive answered \(code)."
        }
    }
}

/// PKCE for the installed-app sign-in: a random verifier and its SHA-256, base64url without padding.
enum PKCE {
    static func verifier() -> String {
        var bytes = [UInt8](repeating: 0, count: 32)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return Data(bytes).base64URLEncodedString()
    }

    static func challenge(for verifier: String) -> String {
        Data(SHA256.hash(data: Data(verifier.utf8))).base64URLEncodedString()
    }
}

private extension Data {
    func base64URLEncodedString() -> String {
        base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}

/// Somewhere to keep the tokens. The app uses the Keychain; a test gives its own.
protocol TokenStoring: AnyObject {
    func read(_ account: String) -> String?
    func write(_ value: String?, account: String) throws
    func clear()
}

/// The Keychain, one generic-password item per account, readable only on this device.
final class KeychainTokenStore: TokenStoring, @unchecked Sendable {
    private let service: String

    init(service: String) {
        self.service = service
    }

    private func query(_ account: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
    }

    func read(_ account: String) -> String? {
        var query = query(account)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func write(_ value: String?, account: String) throws {
        guard let value else {
            SecItemDelete(query(account) as CFDictionary)
            return
        }
        let query = query(account)
        let data = Data(value.utf8)
        let update = [kSecValueData as String: data]
        let status = SecItemUpdate(query as CFDictionary, update as CFDictionary)
        if status == errSecItemNotFound {
            var add = query
            add[kSecValueData as String] = data
            add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            let added = SecItemAdd(add as CFDictionary, nil)
            guard added == errSecSuccess else { throw DriveError.badAnswer }
        } else if status != errSecSuccess {
            throw DriveError.badAnswer
        }
    }

    func clear() {
        SecItemDelete([
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
        ] as CFDictionary)
    }
}
