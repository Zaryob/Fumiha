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
    /// Where the reader is, in the form both apps keep, when [page] alone does not say it.
    var location: String?
    /// The places of the bookmarks that are more than a page, or have its first words, by their numbers in [bookmarks].
    var bookmarkPlaces: [Int: String]
    var lastOpened: Date
    var favorite: Bool
    var shelfIds: Set<Int64>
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
        location: String? = nil,
        bookmarkPlaces: [Int: String] = [:],
        lastOpened: Date = Date(),
        favorite: Bool = false,
        shelfIds: Set<Int64> = [],
        series: String = "",
        tags: [String] = []
    ) {
        self.id = id
        self.filename = filename.isEmpty ? "\(title).\(format.lowercased())" : filename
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
        self.location = location
        self.bookmarkPlaces = bookmarkPlaces
        self.lastOpened = lastOpened
        self.favorite = favorite
        self.shelfIds = shelfIds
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
            shelfIds: Set(shelfIds.map { KotlinLong(value: $0) }),
            locations: [],
            series: series,
            seriesIndex: 0,
            tags: tags,
            position: page > 1 ? String(page) : nil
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

/// A folder of the reader's own, in Files or iCloud Drive, watched for books.
struct BookFolder: Codable, Sendable {
    let id: String
    var name: String
    /// The system's leave to read the folder again.
    var bookmark: Data
    /// The files read so far, by their path in the folder, with their size and date.
    var seen: [String: String] = [:]
    /// The book each of them became.
    var books: [String: String] = [:]
    /// The books among them that could not be read when they were last tried, by the same paths.
    var unread: [String]?
}

/// Each book's PDF and cover live under its own SHA-256 directory, while catalog metadata,
/// reading positions, shelves, bookmarks, and study notebooks live in the v11 SQLite catalog.
final class BookStore: @unchecked Sendable {
    let root: URL
    private let lock = NSLock()
    private var cachedDatabase: CatalogDatabase?
    /// Held while the list of removed books changes: a book added again meanwhile must not be deleted.
    private let removalLock = NSLock()

    init(root: URL = URL.applicationSupportDirectory.appending(path: "Books", directoryHint: .isDirectory)) {
        self.root = root
    }

    func pdf(_ book: Book) -> URL { bookFile(book) }

    func bookFile(_ book: Book) -> URL {
        let dir = root.appending(path: book.id)
        let ext = Self.storageExtension(for: book)
        let candidate = dir.appending(path: "book.\(ext)")
        if FileManager.default.fileExists(atPath: candidate.path) {
            return candidate
        }
        return dir.appending(path: "book.pdf")
    }

    private static func storageExtension(for book: Book) -> String {
        let lowerFile = book.filename.lowercased()
        if lowerFile.hasSuffix(".fb2.zip") { return "fb2.zip" }
        switch book.format.uppercased() {
        case "EPUB": return "epub"
        case "TXT": return "txt"
        case "FB2": return lowerFile.hasSuffix(".fbz") ? "fbz" : "fb2"
        case "MOBI": return "mobi"
        case "CBZ": return "cbz"
        case "CBR": return "cbr"
        case "DJVU": return "djvu"
        default: return "pdf"
        }
    }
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
        let removed = Set(removedBooks())
        return try db.books().filter { !removed.contains($0.id) }
    }

    /// See [CatalogDatabase.saveBookState] for [before].
    func save(_ book: Book, before: Book? = nil) throws {
        try database().saveBookState(book, before: before)
    }

    // MARK: - Removal that can be taken back

    private func removedURL() -> URL { root.appending(path: "removed.json") }

    /// The books out of the library that can still be put back. Only this list says so: the books, their
    /// marks and their files are as they were, and [finishRemovals] deletes them. The list is on disk, so
    /// that an app closed meanwhile takes the removal up again when it next starts.
    func removedBooks() -> [String] {
        (try? Data(contentsOf: removedURL())).flatMap { try? JSONDecoder().decode([String].self, from: $0) } ?? []
    }

    private func keepRemoved(_ ids: [String]) throws {
        if !ids.isEmpty {
            try JSONEncoder().encode(ids).write(to: removedURL(), options: .atomic)
        } else if FileManager.default.fileExists(atPath: removedURL().path) {
            try FileManager.default.removeItem(at: removedURL())
        }
    }

    /// Takes books out of the library and keeps all there is of them, until [putBack] or [finishRemovals].
    func setAside(_ ids: [String]) throws {
        try removalLock.withLock {
            let before = removedBooks()
            try keepRemoved(before + ids.filter { !before.contains($0) })
        }
    }

    func putBack(_ ids: [String]) throws {
        try removalLock.withLock {
            let before = removedBooks()
            guard before.contains(where: ids.contains) else { return }
            try keepRemoved(before.filter { !ids.contains($0) })
        }
    }

    /// Deletes for good the books that were set aside. A book leaves the list only once it is wholly gone,
    /// so one cut short or refused is deleted the next time.
    func finishRemovals() {
        removalLock.withLock {
            let ids = removedBooks()
            guard !ids.isEmpty else { return }
            let left = ids.filter { id in
                do { try erase(id) } catch { return true }
                return false
            }
            try? keepRemoved(left)
        }
    }

    func remove(_ book: Book) throws { try erase(book.id) }

    private func erase(_ id: String) throws {
        try database().removeBook(id: id)
        let dir = root.appending(path: id)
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

    func setOnShelf(bookIds: [String], shelfId: Int64, on: Bool) throws {
        try database().setOnShelf(bookIds: bookIds, shelfId: shelfId, on: on)
    }

    func exportBackupJSON() throws -> String {
        try database().exportBackupJSON()
    }

    /// This device's part of a sync with `place`: its library now, what it keeps for other devices, and
    /// when books were read; and the books taken from there last time (planSync in the data module).
    /// Reading settings are not shared from iOS yet, so a copy from Android keeps its own.
    func syncState(profile: SyncProfile? = nil, place: String = "icloud") throws -> (state: SyncState, held: Set<String>?) {
        let own = try database().syncLibrary(place: place)
        let state = SyncState(library: own.library, settings: [:], settingsAt: 0, generation: "", profile: profile,
                              readingLog: own.log.isEmpty ? nil : own.log)
        return (state, own.held)
    }

    func applySync(local: LibraryBackup, merged: LibraryBackup, log: ReadingLog? = nil, place: String = "icloud") throws {
        try database().applySync(local: local, merged: merged, log: log, place: place)
    }

    func restoreBackupJSON(_ raw: String) throws -> RestoreResult {
        try database().restoreBackupJSON(raw)
    }

    /// Imports a folder's books and keeps watching it: what is put in it later comes with the next scan.
    /// The library keeps copies of its own, as for a single file.
    func importFolder(_ folder: URL) async throws -> Int {
        let scoped = folder.startAccessingSecurityScopedResource()
        defer { if scoped { folder.stopAccessingSecurityScopedResource() } }
        let kept = folders.first { known in
            var stale = false
            let url = try? URL(resolvingBookmarkData: known.bookmark, bookmarkDataIsStale: &stale)
            return url?.standardizedFileURL == folder.standardizedFileURL
        }
        var watched = try kept ?? BookFolder(id: UUID().uuidString, name: folder.lastPathComponent, bookmark: folder.bookmarkData())
        // Chosen again by hand, a folder brings back the books removed from the library meanwhile.
        watched.seen = [:]
        let ids = try await readFolder(folder, into: &watched)
        keepFolder(watched)
        return ids.count
    }

    /// What a look through the watched folders came to: how many books came, the folders that could no
    /// longer be opened, and the files that could not be read and were not told of before.
    struct FolderScan: Sendable {
        var added = 0
        var lost: [String] = []
        var unread: [String] = []
    }

    /// Looks through every watched folder and copies the books that are new in it. Returns how many came.
    func scanFolders() async -> Int { await lookThroughFolders().added }

    func lookThroughFolders() async -> FolderScan {
        var scan = FolderScan()
        for var folder in folders {
            var stale = false
            guard !Task.isCancelled else { break }
            guard let url = try? URL(resolvingBookmarkData: folder.bookmark, bookmarkDataIsStale: &stale) else {
                scan.lost.append(folder.name)
                continue
            }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            if stale, let fresh = try? url.bookmarkData() { folder.bookmark = fresh }
            let known = Set(folder.unread ?? [])
            do {
                scan.added += try await readFolder(url, into: &folder).count
                scan.unread += (folder.unread ?? []).filter { !known.contains($0) }
            } catch is CancellationError {
                break
            } catch {
                scan.lost.append(folder.name)
            }
            // One let go of meanwhile is not taken up again.
            if folders.contains(where: { $0.id == folder.id }) { keepFolder(folder) }
        }
        return scan
    }

    private func readFolder(_ folder: URL, into watched: inout BookFolder) async throws -> Set<String> {
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        let keys: Set<URLResourceKey> = [.isRegularFileKey, .isSymbolicLinkKey, .fileSizeKey, .contentModificationDateKey]
        guard let files = FileManager.default.enumerator(at: folder, includingPropertiesForKeys: Array(keys),
            options: [.skipsHiddenFiles, .skipsPackageDescendants]) else { throw BookError.unreadable }
        let base = folder.standardizedFileURL.path
        var ids = Set<String>()
        var unread: [String] = []
        while let url = files.nextObject() as? URL {
            try Task.checkCancellation()
            let format = Self.detectFormat(for: url, mime: "")
            guard Self.isSupportedOnIos(format),
                  let info = try? url.resourceValues(forKeys: keys),
                  info.isRegularFile == true, info.isSymbolicLink != true else { continue }
            // A file already read is passed over while it stays as it was, also when its book has been removed here.
            let name = String(url.standardizedFileURL.path.dropFirst(base.count))
            let stamp = "\(info.fileSize ?? 0):\(Int(info.contentModificationDate?.timeIntervalSince1970 ?? 0))"
            guard watched.seen[name] != stamp else { continue }
            if let book = try? autoreleasepool(invoking: { try copyBook(from: url, into: db, requiredFormat: nil) }) {
                ids.insert(book.id)
                watched.seen[name] = stamp
                watched.books[name] = book.id
            } else if !Task.isCancelled {
                unread.append(name)
            }
        }
        watched.unread = unread
        return ids
    }

    private func foldersURL() -> URL { root.appending(path: "folders.json") }

    /// The folders watched for books. Each one's books are copied into the library.
    var folders: [BookFolder] {
        (try? Data(contentsOf: foldersURL())).flatMap { try? JSONDecoder().decode([BookFolder].self, from: $0) } ?? []
    }

    private func keepFolder(_ folder: BookFolder) {
        var all = folders
        if let at = all.firstIndex(where: { $0.id == folder.id }) { all[at] = folder } else { all.append(folder) }
        try? JSONEncoder().encode(all).write(to: foldersURL(), options: .atomic)
    }

    /// Stops watching a folder. The books that came from it are the library's own copies and stay.
    func forgetFolder(id: String) {
        try? JSONEncoder().encode(folders.filter { $0.id != id }).write(to: foldersURL(), options: .atomic)
    }

    func importPDF(from source: URL) async throws -> Book {
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        return try copyBook(from: source, into: db, requiredFormat: .pdf)
    }

    func importBook(from source: URL) async throws -> Book {
        let db = try database()
        try migrateLegacyBookJsonIfNeeded(using: db)
        return try copyBook(from: source, into: db, requiredFormat: nil)
    }

    private static func detectFormat(for url: URL, mime: String) -> BookFormat? {
        let name = url.lastPathComponent
        if let detected = BookFormat.companion.detect(name: name, mime: mime) {
            return detected
        }
        let lower = name.lowercased()
        if lower.hasSuffix(".fb2.zip") || lower.hasSuffix(".fbz") { return .fb2 }
        if lower.hasSuffix(".djv") || lower.hasSuffix(".djvu") { return .djvu }
        if lower.hasSuffix(".prc") || lower.hasSuffix(".azw") { return .mobi }
        return nil
    }

    private static func isSupportedOnIos(_ format: BookFormat?) -> Bool {
        guard let format else { return false }
        switch format {
        case .pdf, .epub, .txt, .fb2, .mobi, .cbz, .cbr, .djvu: return true
        default: return false
        }
    }

    private func copyBook(from source: URL, into db: CatalogDatabase, requiredFormat: BookFormat?) throws -> Book {
        let scoped = source.startAccessingSecurityScopedResource()
        defer { if scoped { source.stopAccessingSecurityScopedResource() } }
        let type = try? source.resourceValues(forKeys: [.contentTypeKey]).contentType
        let detected = Self.detectFormat(for: source, mime: type?.preferredMIMEType ?? "")
        if let requiredFormat, detected != requiredFormat {
            throw BookError.invalidPDF
        }
        guard let format = detected, Self.isSupportedOnIos(format) else {
            throw BookError.unreadable
        }

        let files = FileManager.default
        let staging = root.appending(path: ".\(UUID())", directoryHint: .isDirectory)
        try files.createDirectory(at: staging, withIntermediateDirectories: true)
        defer { try? files.removeItem(at: staging) }

        let filename = source.lastPathComponent
        let lowerFile = filename.lowercased()
        let storedExt: String = {
            if lowerFile.hasSuffix(".fb2.zip") { return "fb2.zip" }
            if format == .fb2 && lowerFile.hasSuffix(".fbz") { return "fbz" }
            switch format {
            case .epub: return "epub"
            case .txt: return "txt"
            case .fb2: return "fb2"
            case .mobi: return "mobi"
            case .cbz: return "cbz"
            case .cbr: return "cbr"
            case .djvu: return "djvu"
            default: return "pdf"
            }
        }()
        let bookFilename = "book.\(storedExt)"
        let copy = staging.appending(path: bookFilename)
        var coordinationError: NSError?
        var copyError: Error?
        NSFileCoordinator().coordinate(readingItemAt: source, error: &coordinationError) { url in
            do { try files.copyItem(at: url, to: copy) }
            catch { copyError = error }
        }
        if let error = coordinationError ?? copyError { throw error }

        // A renamed book should reopen with its place, shelf, and bookmarks intact.
        let id = try fingerprint(copy)
        let destination = root.appending(path: id, directoryHint: .isDirectory)
        // Added again just after it was removed, a book stays.
        try putBack([id])
        if let existing = try db.book(id: id), files.fileExists(atPath: bookFile(existing).path) {
            return existing
        }

        let title: String
        let author: String?
        let pageCount: Int
        let coverData: Data?

        if format == .pdf {
            guard let document = PDFDocument(url: copy) else { throw BookError.invalidPDF }
            guard !document.isLocked else { throw BookError.locked }
            guard document.pageCount > 0, let first = document.page(at: 0) else { throw BookError.invalidPDF }
            func attribute(_ key: PDFDocumentAttribute) -> String? {
                let value = document.documentAttributes?[key] as? String
                guard let text = value?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else { return nil }
                return text
            }
            title = LibraryModelsKt.resolveBookTitle(title: attribute(.titleAttribute) ?? "", filename: filename)
            author = attribute(.authorAttribute)
                .map { LibraryModelsKt.cleanMetadataText(text: $0) }
                .flatMap { $0.isEmpty ? nil : $0 }
            pageCount = document.pageCount
            let cover = first.thumbnail(of: CGSize(width: 300, height: 420), for: .cropBox)
            coverData = cover.jpegData(compressionQuality: 0.85)
        } else {
            let inspection = try BookDocumentLoader.inspect(url: copy, format: format)
            title = LibraryModelsKt.resolveBookTitle(title: inspection.title, filename: filename)
            let cleanedAuthor = LibraryModelsKt.cleanMetadataText(text: inspection.author)
            author = cleanedAuthor.isEmpty ? nil : cleanedAuthor
            pageCount = max(1, inspection.pageCount)
            coverData = inspection.coverData
        }

        let attrs = try files.attributesOfItem(atPath: copy.path)
        let fileSize = (attrs[.size] as? NSNumber)?.int64Value ?? 0
        let modifiedMs = Int64((((attrs[.modificationDate] as? Date) ?? Date()).timeIntervalSince1970 * 1000.0).rounded())
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())

        if let coverData {
            try coverData.write(to: staging.appending(path: "cover.jpg"))
        }

        if !files.fileExists(atPath: destination.path) {
            try files.moveItem(at: staging, to: destination)
        } else {
            let destFile = destination.appending(path: bookFilename)
            if !files.fileExists(atPath: destFile.path) {
                try files.moveItem(at: copy, to: destFile)
            }
            let destCover = destination.appending(path: "cover.jpg")
            let stagedCover = staging.appending(path: "cover.jpg")
            if !files.fileExists(atPath: destCover.path), files.fileExists(atPath: stagedCover.path) {
                try files.moveItem(at: stagedCover, to: destCover)
            }
        }

        let storedURL = destination.appending(path: bookFilename)
        try db.upsertBook(
            id: id,
            filename: filename,
            format: format,
            title: title,
            author: author ?? "",
            pages: pageCount,
            size: fileSize,
            modified: modifiedMs,
            added: nowMs,
            opened: nowMs,
            locationURI: storedURL.absoluteString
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
        try saveInk(fields: UiStateKt.encodeInkFieldsList(strokes: strokes), book: book, slot: slot)
    }

    /// The strokes with all they carry: a stroke in an EPUB has a name and the words it stands by.
    func saveInk(fields: [[String: Any]], book: Book, slot: String) throws {
        let payload = fields.isEmpty ? nil : try String(decoding: JSONSerialization.data(withJSONObject: fields), as: UTF8.self)
        try database().saveReaderAttachment(bookId: book.id, kind: "ink", slot: slot, payload: payload)
    }

    @MainActor
    func loadInk(book: Book, into controller: FumihaIosController) throws {
        for (slot, strokes) in try ink(of: book) {
            controller.restoreInk(slot: slot, strokes: strokes)
        }
    }

    func ink(of book: Book) throws -> [String: [[String: Any]]] {
        // Older backups may contain a damaged entry. Keep loading the other pages.
        try database().readerAttachments(bookId: book.id, kind: "ink").compactMapValues {
            try? JSONSerialization.jsonObject(with: Data($0.utf8)) as? [[String: Any]]
        }
    }
}
