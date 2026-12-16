import CryptoKit
import Foundation
import FumihaKit
import PDFKit
import UniformTypeIdentifiers

struct Book: Identifiable, Codable, Equatable {
    let id: String
    let title: String
    let author: String?
    let pages: Int
    var page = 1
    var bookmarks = Set<Int>()
    var lastOpened = Date()
}

enum BookError: LocalizedError {
    case invalidPDF, locked, unreadable

    var errorDescription: String? {
        switch self {
        case .invalidPDF: String(localized: "Choose a readable PDF with at least one page.")
        case .locked: String(localized: "This PDF needs a password. Import an unlocked copy.")
        case .unreadable: String(localized: "The book could not be opened.")
        }
    }
}

/// Each book has its own directory. Page turns only rewrite that book's small JSON file.
struct BookStore: Sendable {
    var root = URL.applicationSupportDirectory.appending(path: "Books", directoryHint: .isDirectory)

    func pdf(_ book: Book) -> URL { root.appending(path: book.id).appending(path: "book.pdf") }
    func cover(_ book: Book) -> URL { root.appending(path: book.id).appending(path: "cover.jpg") }

    private func load(_ folder: URL) throws -> Book {
        let data = try Data(contentsOf: folder.appending(path: "book.json"))
        let book = try JSONDecoder().decode(Book.self, from: data)
        guard book.id == folder.lastPathComponent, book.pages > 0,
              book.page > 0, book.page <= book.pages else { throw BookError.unreadable }
        return book
    }

    func books() async throws -> [Book] {
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        let folders = try FileManager.default.contentsOfDirectory(
            at: root, includingPropertiesForKeys: nil, options: .skipsHiddenFiles
        )
        // One unreadable entry must not hide the other books.
        return folders.compactMap { try? load($0) }.sorted { $0.lastOpened > $1.lastOpened }
    }

    func save(_ book: Book) throws {
        let url = root.appending(path: book.id).appending(path: "book.json")
        try JSONEncoder().encode(book).write(to: url, options: .atomic)
    }

    func remove(_ book: Book) throws {
        try FileManager.default.removeItem(at: root.appending(path: book.id))
    }

    func importPDF(from source: URL) async throws -> Book {
        let scoped = source.startAccessingSecurityScopedResource()
        defer { if scoped { source.stopAccessingSecurityScopedResource() } }
        let type = try source.resourceValues(forKeys: [.contentTypeKey]).contentType
        guard BookFormat.companion.detect(name: source.lastPathComponent, mime: type?.preferredMIMEType ?? "") == .pdf
        else { throw BookError.invalidPDF }

        let files = FileManager.default
        let staging = root.appending(path: ".\(UUID())", directoryHint: .isDirectory)
        try files.createDirectory(at: staging, withIntermediateDirectories: true)
        defer { try? files.removeItem(at: staging) }
        let copy = staging.appending(path: "book.pdf")
        var coordinationError: NSError?
        var copyError: Error?
        NSFileCoordinator().coordinate(readingItemAt: source, error: &coordinationError) { url in
            do { try files.copyItem(at: url, to: copy) }
            catch { copyError = error }
        }
        if let error = coordinationError ?? copyError { throw error }

        // A renamed PDF should reopen with its place and bookmarks intact.
        let id = try fingerprint(copy)
        let destination = root.appending(path: id, directoryHint: .isDirectory)
        if files.fileExists(atPath: destination.path) { return try load(destination) }

        guard let document = PDFDocument(url: copy) else { throw BookError.invalidPDF }
        guard !document.isLocked else { throw BookError.locked }
        guard document.pageCount > 0, let first = document.page(at: 0) else { throw BookError.invalidPDF }
        func attribute(_ key: PDFDocumentAttribute) -> String? {
            let value = document.documentAttributes?[key] as? String
            guard let text = value?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else { return nil }
            return text
        }
        let title = LibraryModelsKt.resolveBookTitle(
            title: attribute(.titleAttribute) ?? "",
            filename: source.lastPathComponent
        )
        let author = attribute(.authorAttribute)
            .map { LibraryModelsKt.cleanMetadataText(text: $0) }
            .flatMap { $0.isEmpty ? nil : $0 }
        let book = Book(id: id, title: title, author: author, pages: document.pageCount)
        let cover = first.thumbnail(of: CGSize(width: 300, height: 420), for: .cropBox)
        try cover.jpegData(compressionQuality: 0.85)?.write(to: staging.appending(path: "cover.jpg"))
        try JSONEncoder().encode(book).write(to: staging.appending(path: "book.json"))
        try files.moveItem(at: staging, to: destination)
        return book
    }

    private func fingerprint(_ url: URL) throws -> String {
        let file = try FileHandle(forReadingFrom: url)
        defer { try? file.close() }
        var hash = SHA256()
        while let data = try file.read(upToCount: 1 << 20), !data.isEmpty {
            hash.update(data: data)
        }
        return hash.finalize().map { String(format: "%02x", $0) }.joined()
    }
}
