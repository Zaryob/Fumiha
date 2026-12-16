import CryptoKit
import Foundation
import FumihaKit
import PDFKit
import UIKit
import UniformTypeIdentifiers

struct Book: Identifiable, Equatable, Sendable {
    let id: String
    let filename: String
    let format: String
    let title: String
    let author: String?
    let pages: Int
    let size: Int64
    let modified: Int64
    let added: Int64
    var page: Int
    var progress: Int?
    var bookmarks: Set<Int>
    var lastOpened: Date
    var favorite: Bool
    var shelfId: Int64?
    var series: String
    var tags: [String]

    init(
        id: String,
        filename: String = "",
        format: String = BookFormat.pdf.name,
        title: String,
        author: String? = nil,
        pages: Int,
        size: Int64 = 0,
        modified: Int64 = 0,
        added: Int64 = Int64((Date().timeIntervalSince1970 * 1000.0).rounded()),
        page: Int = 1,
        progress: Int? = nil,
        bookmarks: Set<Int> = [],
        lastOpened: Date = Date(),
        favorite: Bool = false,
        shelfId: Int64? = nil,
        series: String = "",
        tags: [String] = []
    ) {
        self.id = id
        self.filename = filename.isEmpty ? "\(title).pdf" : filename
        self.format = format
        self.title = title
        self.author = author
        self.pages = pages
        self.size = size
        self.modified = modified
        self.added = added
        self.page = page
        self.progress = progress
        self.bookmarks = bookmarks
        self.lastOpened = lastOpened
        self.favorite = favorite
        self.shelfId = shelfId
        self.series = series
        self.tags = tags
    }

    func toSharedBook() -> FumihaKit.Book {
        let resolvedFormat = BookFormat.entries.first { $0.name == format } ?? .pdf
        let openedMs = Int64((lastOpened.timeIntervalSince1970 * 1000.0).rounded())
        return FumihaKit.Book(
            id: id,
            filename: filename,
            format: resolvedFormat,
            title: title,
            author: author ?? "",
            pages: KotlinInt(value: Int32(pages)),
            size: size,
            modified: modified,
            added: added,
            opened: KotlinLong(value: openedMs),
            favorite: favorite,
            progress: progress.map { KotlinInt(value: Int32($0)) },
            shelfId: shelfId.map { KotlinLong(value: $0) },
            locations: [],
            series: series,
            seriesIndex: 0,
            tags: tags
        )
    }
}

enum BookError: LocalizedError, Equatable {
    case invalidPDF, locked, unreadable

    var errorDescription: String? {
        switch self {
        case .invalidPDF: String(localized: "Choose a readable PDF with at least one page.")
        case .locked: String(localized: "This PDF needs a password. Import an unlocked copy.")
        case .unreadable: String(localized: "The book could not be opened.")
        }
    }
}

private struct LegacyBookRecord: Decodable {
    let id: String
    let title: String
    let author: String?
    let pages: Int
    let page: Int
    let bookmarks: Set<Int>
    let lastOpened: Date
}

/// Each book's PDF and cover live under its own SHA-256 directory, while catalog metadata,
/// reading positions, shelves, bookmarks, and study notebooks live in the v10 SQLite catalog.
final class BookStore: @unchecked Sendable {
    let root: URL
    private let lock = NSLock()
    private var cachedDatabase: CatalogDatabase?

    init(root: URL = URL.applicationSupportDirectory.appending(path: "Books", directoryHint: .isDirectory)) {
        self.root = root
    }

    func pdf(_ book: Book) -> URL { root.appending(path: book.id).appending(path: "book.pdf") }
    func cover(_ book: Book) -> URL { root.appending(path: book.id).appending(path: "cover.jpg") }
    func databaseURL() -> URL { root.appending(path: "fumiha.db") }

    func database() throws -> CatalogDatabase {
        lock.lock()
        defer { lock.unlock() }
        if let cachedDatabase { return cachedDatabase }
        let db = try CatalogDatabase(url: databaseURL())
        cachedDatabase = db
        return db
    }

    func books() async throws -> [Book] {
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        return try db.books()
    }

    func save(_ book: Book) throws {
        try database().saveBookState(book)
    }

    func remove(_ book: Book) throws {
        try database().removeBook(id: book.id)
        let dir = root.appending(path: book.id)
        if FileManager.default.fileExists(atPath: dir.path) {
            try FileManager.default.removeItem(at: dir)
        }
    }

    func setFavorite(_ book: Book, favorite: Bool) throws {
        try database().setFavorite(bookId: book.id, favorite: favorite)
    }

    func shelves() throws -> [CatalogShelf] {
        try database().shelves()
    }

    func createShelf(name: String) throws -> CatalogShelf {
        try database().createShelf(name: name)
    }

    func deleteShelf(id: Int64) throws {
        try database().deleteShelf(id: id)
    }

    func assignShelf(bookId: String, shelfId: Int64?) throws {
        try database().assignShelf(bookId: bookId, shelfId: shelfId)
    }

    func exportBackupJSON() throws -> String {
        try database().exportBackupJSON()
    }

    func restoreBackupJSON(_ raw: String) throws -> RestoreResult {
        try database().restoreBackupJSON(raw)
    }

    /// The folder grant is valid only for this import. Keep local copies, as for a single file.
    func importFolder(_ folder: URL) async throws -> Int {
        let scoped = folder.startAccessingSecurityScopedResource()
        defer { if scoped { folder.stopAccessingSecurityScopedResource() } }
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        let keys: Set<URLResourceKey> = [.isRegularFileKey, .isSymbolicLinkKey]
        guard let files = FileManager.default.enumerator(at: folder, includingPropertiesForKeys: Array(keys),
            options: [.skipsHiddenFiles, .skipsPackageDescendants]) else { throw BookError.unreadable }
        var ids = Set<String>()
        while let url = files.nextObject() as? URL {
            try Task.checkCancellation()
            guard url.pathExtension.lowercased() == "pdf",
                  let info = try? url.resourceValues(forKeys: keys),
                  info.isRegularFile == true, info.isSymbolicLink != true else { continue }
            if let book = try? autoreleasepool(invoking: { try copyPDF(from: url, into: db) }) {
                ids.insert(book.id)
            }
        }
        return ids.count
    }

    func importPDF(from source: URL) async throws -> Book {
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        return try copyPDF(from: source, into: db)
    }

    private func copyPDF(from source: URL, into db: CatalogDatabase) throws -> Book {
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

        // A renamed PDF should reopen with its place, shelf, and bookmarks intact.
        let id = try fingerprint(copy)
        let destination = root.appending(path: id, directoryHint: .isDirectory)
        if let existing = try db.book(id: id), files.fileExists(atPath: destination.appending(path: "book.pdf").path) {
            return existing
        }

        guard let document = PDFDocument(url: copy) else { throw BookError.invalidPDF }
        guard !document.isLocked else { throw BookError.locked }
        guard document.pageCount > 0, let first = document.page(at: 0) else { throw BookError.invalidPDF }

        func attribute(_ key: PDFDocumentAttribute) -> String? {
            let value = document.documentAttributes?[key] as? String
            guard let text = value?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else { return nil }
            return text
        }

        let filename = source.lastPathComponent
        let title = LibraryModelsKt.resolveBookTitle(
            title: attribute(.titleAttribute) ?? "",
            filename: filename
        )
        let author = attribute(.authorAttribute)
            .map { LibraryModelsKt.cleanMetadataText(text: $0) }
            .flatMap { $0.isEmpty ? nil : $0 }

        let attrs = try files.attributesOfItem(atPath: copy.path)
        let fileSize = (attrs[.size] as? NSNumber)?.int64Value ?? 0
        let modifiedMs = Int64((((attrs[.modificationDate] as? Date) ?? Date()).timeIntervalSince1970 * 1000.0).rounded())
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())

        let cover = first.thumbnail(of: CGSize(width: 300, height: 420), for: .cropBox)
        try cover.jpegData(compressionQuality: 0.85)?.write(to: staging.appending(path: "cover.jpg"))

        if !files.fileExists(atPath: destination.path) {
            try files.moveItem(at: staging, to: destination)
        } else {
            let destPDF = destination.appending(path: "book.pdf")
            if !files.fileExists(atPath: destPDF.path) {
                try files.moveItem(at: copy, to: destPDF)
            }
            let destCover = destination.appending(path: "cover.jpg")
            let stagedCover = staging.appending(path: "cover.jpg")
            if !files.fileExists(atPath: destCover.path), files.fileExists(atPath: stagedCover.path) {
                try files.moveItem(at: stagedCover, to: destCover)
            }
        }

        let pdfURL = destination.appending(path: "book.pdf")
        try db.upsertBook(
            id: id,
            filename: filename,
            format: .pdf,
            title: title,
            author: author ?? "",
            pages: document.pageCount,
            size: fileSize,
            modified: modifiedMs,
            added: nowMs,
            opened: nowMs,
            locationURI: pdfURL.absoluteString
        )

        guard let stored = try db.book(id: id) else {
            throw BookError.unreadable
        }
        return stored
    }

    private func migrateLegacyBookJsonIfNeeded(using db: CatalogDatabase) throws {
        let files = FileManager.default
        let folders = try files.contentsOfDirectory(
            at: root,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: .skipsHiddenFiles
        )
        for folder in folders {
            let jsonURL = folder.appending(path: "book.json")
            guard files.fileExists(atPath: jsonURL.path) else { continue }
            guard let data = try? Data(contentsOf: jsonURL),
                  let legacy = try? JSONDecoder().decode(LegacyBookRecord.self, from: data),
                  legacy.id == folder.lastPathComponent,
                  legacy.pages > 0,
                  legacy.page > 0,
                  legacy.page <= legacy.pages else {
                continue
            }
            let pdfURL = folder.appending(path: "book.pdf")
            guard files.fileExists(atPath: pdfURL.path) else { continue }
            let attrs = try? files.attributesOfItem(atPath: pdfURL.path)
            let fileSize = (attrs?[.size] as? NSNumber)?.int64Value ?? 0
            let modifiedMs = Int64((((attrs?[.modificationDate] as? Date) ?? legacy.lastOpened).timeIntervalSince1970 * 1000.0).rounded())
            let openedMs = Int64((legacy.lastOpened.timeIntervalSince1970 * 1000.0).rounded())

            if try db.book(id: legacy.id) == nil {
                try db.upsertBook(
                    id: legacy.id,
                    filename: "\(legacy.title).pdf",
                    format: .pdf,
                    title: legacy.title,
                    author: legacy.author ?? "",
                    pages: legacy.pages,
                    size: fileSize,
                    modified: modifiedMs,
                    added: openedMs,
                    opened: openedMs,
                    progress: CatalogDatabase.progressForPage(legacy.page, total: legacy.pages),
                    locationURI: pdfURL.absoluteString
                )
                let migratedBook = Book(
                    id: legacy.id,
                    filename: "\(legacy.title).pdf",
                    title: legacy.title,
                    author: legacy.author,
                    pages: legacy.pages,
                    size: fileSize,
                    modified: modifiedMs,
                    added: openedMs,
                    page: legacy.page,
                    progress: CatalogDatabase.progressForPage(legacy.page, total: legacy.pages),
                    bookmarks: legacy.bookmarks,
                    lastOpened: legacy.lastOpened
                )
                try db.saveBookState(migratedBook)
            }
            try? files.removeItem(at: jsonURL)
        }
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

extension BookStore {
    func saveInk(_ strokes: [DemoStroke], book: Book, slot: String) throws {
        let fields = UiStateKt.encodeInkFieldsList(strokes: strokes)
        let payload = fields.isEmpty ? nil : try String(decoding: JSONSerialization.data(withJSONObject: fields), as: UTF8.self)
        try database().saveReaderAttachment(bookId: book.id, kind: "ink", slot: slot, payload: payload)
    }

    @MainActor
    func loadInk(book: Book, into controller: FumihaIosController) throws {
        let pages = try database().readerAttachments(bookId: book.id, kind: "ink")
        for (slot, payload) in pages {
            // Older backups may contain a damaged entry. Keep loading the other pages.
            guard let strokes = try? JSONSerialization.jsonObject(with: Data(payload.utf8)) as? [[String: Any]] else { continue }
            controller.restoreInk(slot: slot, strokes: strokes)
        }
    }
}
