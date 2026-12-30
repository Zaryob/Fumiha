import CryptoKit
import Foundation
import FumihaKit
import PDFKit
import SQLite3
import UIKit

private let sqliteTransient = unsafeBitCast(-1, to: sqlite3_destructor_type.self)

enum CatalogDatabaseError: Error, LocalizedError {
    case openFailed(String)
    case statementFailed(String)
    case invalidShelfName

    var errorDescription: String? {
        switch self {
        case .openFailed(let message), .statementFailed(let message):
            return message
        case .invalidShelfName:
            return String(localized: "Enter a shelf name between 1 and 80 characters.")
        }
    }
}

/// v2 reader attachments use the slot as the ID. Keep Android's locator, boxes and note ink on edits.
struct CatalogAnnotationRecord {
    let id: String
    var fields: [String: Any]
    /// The chapter of the open EPUB the mark is in. The page both apps keep is its position in the book.
    var chapterPage: Int32?

    var page: Int32 { chapterPage ?? keptPage }
    var keptPage: Int32 { (fields["page"] as? NSNumber)?.int32Value ?? 0 }
    var locator: BookLocator? { BookLocator(fields["locator"] as? String) }
    /// The mark's place as a quote in a notebook keeps it; empty where the page says it all.
    var citation: String { locator?.citation(text: quote) ?? "" }
    var quote: String { fields["text"] as? String ?? fields["quote"] as? String ?? "" }
    var note: String { fields["note"] as? String ?? "" }
    var chapter: String { fields["chapter"] as? String ?? "" }
    var createdAt: Int64 { (fields["createdAt"] as? NSNumber)?.int64Value ?? 0 }
    var colorIndex: Int32 { ((fields["hlc"] ?? fields["colorIndex"]) as? NSNumber)?.int32Value ?? -1 }
    var style: String {
        fields["style"] as? String ?? (fields["underline"] as? Bool == true ? "underline" : "highlight")
    }
    var boxes: [[Double]] { fields["boxes"] as? [[Double]] ?? [] }
    var ink: [[String: Any]] { fields["ink"] as? [[String: Any]] ?? [] }
    /// The handwriting as it is drawn, all its strokes in one box.
    var drawnInk: [[String: Any]] { NoteInkKt.wholeNoteInk(strokes: NoteInkKt.openedNoteInk(saved: ink)) as? [[String: Any]] ?? ink }
}

struct CatalogShelf: Identifiable, Equatable, Sendable {
    let id: Int64
    let name: String
}

struct CatalogStudyNotebook: Identifiable, Equatable, Sendable {
    let id: String
    let title: String
    let template: String
    let bookId: String?
    let updatedAt: Int64
    let cover: String
    let deletedAt: Int64
}

struct CatalogReadingStatsSnapshot: Equatable, Sendable {
    let todayMillis: Int64
    let daysMillis: [Int64]
    let totalMillis: Int64
    let booksMillis: [String: Int64]
    /// Each book's time since today began, and since this week's Monday began.
    var todayBooksMillis: [String: Int64] = [:]
    var weekBooksMillis: [String: Int64] = [:]
}

struct CatalogStudyEntry: Identifiable, Equatable, Sendable {
    let id: String
    let notebookId: String
    let kind: String
    let body: String
    let quote: String
    let bookId: String?
    let bookTitle: String
    let page: Int?
    let location: String?
    let inkPayload: String?
    let createdAt: Int64
    let sortOrder: Int
}

struct CatalogStudyPage: Equatable, Sendable {
    let notebookId: String
    let page: Int
    let payload: String
    let updatedAt: Int64
}

/// Native SQLite catalog matching Android's `LibraryDatabase` v11 schema and v2 JSON backup format.
final class CatalogDatabase: @unchecked Sendable {
    static let schemaVersionNumber = 11
    static let localSourceURI = "local://books"
    static let localSourceName = "Fumiha"

    private let queue = DispatchQueue(label: "io.github.zaryob.fumiha.catalogdb")
    private var db: OpaquePointer?
    /// When books were read and which book each file is, worked out once: the watch asks for the time
    /// read as pages turn. Dropped whenever a session, a book or a sync changes either.
    private var knownReading: (log: ReadingLog, ids: [BookFile: [String]])?

    init(url: URL) throws {
        try FileManager.default.createDirectory(
            at: url.deletingLastPathComponent(),
            withIntermediateDirectories: true
        )
        var handle: OpaquePointer?
        let flags = SQLITE_OPEN_READWRITE | SQLITE_OPEN_CREATE | SQLITE_OPEN_FULLMUTEX
        if sqlite3_open_v2(url.path, &handle, flags, nil) != SQLITE_OK {
            let message = handle.flatMap { String(cString: sqlite3_errmsg($0)) } ?? "sqlite3_open_v2 failed"
            if let handle { sqlite3_close(handle) }
            throw CatalogDatabaseError.openFailed(message)
        }
        self.db = handle
        try queue.sync {
            try execute("PRAGMA foreign_keys = ON;")
            try migrateIfNeeded()
        }
    }

    deinit {
        if let db {
            sqlite3_close(db)
        }
    }

    func schemaVersion() throws -> Int {
        try queue.sync {
            try queryInt("PRAGMA user_version;")
        }
    }

    func tableNames() throws -> Set<String> {
        try queue.sync {
            let rows = try query("SELECT name FROM sqlite_master WHERE type = 'table'") { stmt in
                columnText(stmt, 0) ?? ""
            }
            return Set(rows)
        }
    }

    // MARK: - Books & Locations

    func upsertBook(
        id: String,
        filename: String,
        format: BookFormat,
        title: String,
        author: String,
        pages: Int?,
        size: Int64,
        modified: Int64,
        added: Int64,
        opened: Int64?,
        favorite: Bool = false,
        progress: Int? = nil,
        series: String = "",
        seriesIndex: Int = 0,
        tags: [String] = [],
        locationURI: String
    ) throws {
        try queue.sync {
            knownReading = nil
            try transaction {
                try ensureLocalSource()
                let tagsJson = encodeTags(tags)
                let exists = try queryInt(
                    "SELECT COUNT(*) FROM books WHERE id = ?",
                    bindings: [.text(id)]
                ) > 0
                if exists {
                    try execute(
                        """
                        UPDATE books
                        SET filename = ?, format = ?, title = ?, author = ?, pages = ?, size = ?, modified = ?,
                            series = ?, series_index = ?, tags = ?, hidden = 0
                        WHERE id = ?
                        """,
                        bindings: [
                            .text(filename), .text(format.name), .text(title), .text(author),
                            pages.map { .int64(Int64($0)) } ?? .null,
                            .int64(size), .int64(modified),
                            .text(series), .int64(Int64(seriesIndex)), .text(tagsJson),
                            .text(id),
                        ]
                    )
                } else {
                    try execute(
                        """
                        INSERT INTO books (
                            id, filename, format, title, author, pages, size, modified, added, opened,
                            favorite, progress, hidden, series, series_index, tags
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                        """,
                        bindings: [
                            .text(id), .text(filename), .text(format.name), .text(title), .text(author),
                            pages.map { .int64(Int64($0)) } ?? .null,
                            .int64(size), .int64(modified), .int64(added),
                            opened.map { .int64($0) } ?? .null,
                            .int64(favorite ? 1 : 0),
                            progress.map { .int64(Int64($0)) } ?? .null,
                            .text(series), .int64(Int64(seriesIndex)), .text(tagsJson),
                        ]
                    )
                }
                try execute(
                    "INSERT OR REPLACE INTO locations (book, source, folder, uri) VALUES (?, ?, ?, ?)",
                    bindings: [
                        .text(id),
                        .text(Self.localSourceURI),
                        .text(Self.localSourceURI),
                        .text(locationURI),
                    ]
                )
                try takeWaiting()
            }
        }
    }

    func books() throws -> [Book] {
        try queue.sync {
            try readBooksUnlocked(whereClause: "WHERE hidden = 0")
                .sorted { $0.lastOpened > $1.lastOpened }
        }
    }

    func book(id: String) throws -> Book? {
        try queue.sync {
            try readBooksUnlocked(whereClause: "WHERE id = ?", bindings: [.text(id)]).first
        }
    }

    /// Removes a book and all that was kept of it here. The time read in it stays, and where the book
    /// was synced, so does what the other devices are to have of it, kept like a book of theirs.
    func removeBook(id: String) throws {
        try queue.sync {
            knownReading = nil
            try transaction {
                // The time in the tour's sample book is none of the reader's.
                if try !isSample(id) {
                    let time = try ownReadingTimes(bookId: id)
                    try keepReadingLog(ReadingLog.companion.of(times: time))
                }
                let digest = Self.sha256Hex(id)
                if try everHeld().contains(digest),
                   let record = try exportBackupUnlocked(always: [digest]).books.first(where: { $0.id == digest }) {
                    try putElsewhere(record)
                    try execute(
                        "UPDATE elsewhere_books SET removed_at = ? WHERE id = ?",
                        bindings: [.int64(Int64((Date().timeIntervalSince1970 * 1000.0).rounded())), .text(digest)]
                    )
                }
                try execute("DELETE FROM books WHERE id = ?", bindings: [.text(id)])
            }
        }
    }

    /// Writes what is kept of [book]. Of its bookmarks only what differs from [before], the record as
    /// it was read, is written: another device may have changed the others since. Without it they are
    /// written as [book] has them.
    func saveBookState(_ book: Book, before: Book? = nil) throws {
        try queue.sync {
            try transaction {
                let clampedPage = max(1, min(book.page, max(1, book.pages)))
                // A page that is only reached finishes no book.
                let computedProgress = book.progress ?? min(99, Self.progressForPage(clampedPage, total: book.pages))
                let openedMs = Int64((book.lastOpened.timeIntervalSince1970 * 1000.0).rounded())

                try execute(
                    """
                    UPDATE books
                    SET opened = ?, favorite = ?, progress = ?
                    WHERE id = ?
                    """,
                    bindings: [
                        .int64(openedMs),
                        .int64(book.favorite ? 1 : 0),
                        .int64(Int64(computedProgress)),
                        .text(book.id),
                    ]
                )

                let kept = try query("SELECT location FROM reading_positions WHERE book = ?", bindings: [.text(book.id)]) { stmt in
                    columnText(stmt, 0) ?? ""
                }.first
                // A place that has not moved stays as it was written, by whichever device wrote it.
                let moved = book.location.map { $0 != kept } ?? (Self.decodePdfPage(from: kept) != clampedPage)
                if moved {
                    try execute(
                        "INSERT OR REPLACE INTO reading_positions (book, location) VALUES (?, ?)",
                        bindings: [.text(book.id), .text(book.location ?? Self.encodePdfPosition(page: clampedPage))]
                    )
                    try execute(
                        "INSERT OR REPLACE INTO reading_position_times (book, saved_at) VALUES (?, ?)",
                        bindings: [.text(book.id), .int64(Int64((Date().timeIntervalSince1970 * 1000.0).rounded()))]
                    )
                }

                func payloads(_ book: Book) -> [Int: String] {
                    Dictionary(uniqueKeysWithValues: book.bookmarks.filter { $0 > 0 }.map {
                        ($0, book.bookmarkPlaces[$0] ?? Self.encodePdfPosition(page: $0))
                    })
                }
                let marks = payloads(book)
                let known = before.map(payloads) ?? [:]
                if before == nil {
                    try execute(
                        "DELETE FROM reader_attachments WHERE book = ? AND kind = 'bookmark'",
                        bindings: [.text(book.id)]
                    )
                }
                for mark in known.keys where marks[mark] == nil {
                    try execute(
                        "DELETE FROM reader_attachments WHERE book = ? AND kind = 'bookmark' AND slot = ?",
                        bindings: [.text(book.id), .text(String(mark))]
                    )
                }
                for (mark, payload) in marks where known[mark] != payload {
                    try execute(
                        "INSERT OR REPLACE INTO reader_attachments (book, kind, slot, payload) VALUES (?, 'bookmark', ?, ?)",
                        bindings: [.text(book.id), .text(String(mark)), .text(payload)]
                    )
                }
            }
        }
    }

    func setFavorite(bookId: String, favorite: Bool) throws {
        try queue.sync {
            try execute(
                "UPDATE books SET favorite = ? WHERE id = ?",
                bindings: [.int64(favorite ? 1 : 0), .text(bookId)]
            )
        }
    }

    func recordOpened(bookId: String, at openedMs: Int64) throws {
        try queue.sync {
            try transaction {
                try execute(
                    "UPDATE books SET opened = ? WHERE id = ?",
                    bindings: [.int64(openedMs), .text(bookId)]
                )
                try execute(
                    "INSERT INTO reading_history (book, opened) SELECT id, ? FROM books WHERE id = ?",
                    bindings: [.int64(openedMs), .text(bookId)]
                )
            }
        }
    }

    // MARK: - Shelves

    func shelves() throws -> [CatalogShelf] {
        try queue.sync {
            try query("SELECT id, name FROM shelves ORDER BY name COLLATE NOCASE, id") { stmt in
                CatalogShelf(id: sqlite3_column_int64(stmt, 0), name: columnText(stmt, 1) ?? "")
            }
        }
    }

    func createShelf(name: String) throws -> CatalogShelf {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed.count <= 80 else {
            throw CatalogDatabaseError.invalidShelfName
        }
        return try queue.sync {
            let key = trimmed.lowercased()
            try execute(
                "INSERT OR IGNORE INTO shelves (name, name_key) VALUES (?, ?)",
                bindings: [.text(trimmed), .text(key)]
            )
            let rows = try query(
                "SELECT id, name FROM shelves WHERE name_key = ?",
                bindings: [.text(key)]
            ) { stmt in
                CatalogShelf(id: sqlite3_column_int64(stmt, 0), name: columnText(stmt, 1) ?? trimmed)
            }
            guard let shelf = rows.first else {
                throw CatalogDatabaseError.statementFailed("Failed to resolve created shelf")
            }
            return shelf
        }
    }

    func renameShelf(id: Int64, name: String) throws {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed.count <= 80 else {
            throw CatalogDatabaseError.invalidShelfName
        }
        try queue.sync {
            try transaction {
                try changeShelfElsewhere(id: id, renamed: trimmed)
                try execute(
                    "UPDATE shelves SET name = ?, name_key = ? WHERE id = ?",
                    bindings: [.text(trimmed), .text(trimmed.lowercased()), .int64(id)]
                )
            }
        }
    }

    /// Removes a shelf; the books on it stay in the library and on their other shelves.
    func deleteShelf(id: Int64) throws {
        try queue.sync {
            try transaction {
                try changeShelfElsewhere(id: id, renamed: nil)
                try execute("DELETE FROM shelves WHERE id = ?", bindings: [.int64(id)])
            }
        }
    }

    /// The books of other devices follow a shelf that is renamed here, or removed; without that a sync would bring it back for them.
    private func changeShelfElsewhere(id: Int64, renamed: String?) throws {
        guard let name = try query("SELECT name FROM shelves WHERE id = ?", bindings: [.int64(id)], map: { columnText($0, 0) ?? "" }).first else { return }
        for record in try elsewhereRecords() {
            let changed = record.withShelfChanged(name: name, renamed: renamed)
            if changed != record { try putElsewhere(changed) }
        }
    }

    /// Puts books on a shelf or takes them from it; what other shelves they stand on stays as it is.
    func setOnShelf(bookIds: [String], shelfId: Int64, on: Bool) throws {
        try queue.sync {
            try transaction {
                for book in bookIds {
                    try execute(
                        on ? "INSERT OR IGNORE INTO book_shelves (book, shelf) SELECT b.id, s.id FROM books b, shelves s WHERE b.id = ? AND s.id = ?"
                            : "DELETE FROM book_shelves WHERE book = ? AND shelf = ?",
                        bindings: [.text(book), .int64(shelfId)]
                    )
                }
            }
        }
    }

    /// The shelves of every book that stands on any.
    private func shelvesByBook() throws -> [String: Set<Int64>] {
        let pairs = try query("SELECT book, shelf FROM book_shelves") { (columnText($0, 0) ?? "", sqlite3_column_int64($0, 1)) }
        return Dictionary(grouping: pairs, by: { $0.0 }).mapValues { Set($0.map(\.1)) }
    }

    private func addShelfName(_ name: String) throws {
        try execute("INSERT OR IGNORE INTO shelves (name, name_key) VALUES (?, ?)", bindings: [.text(name), .text(name.lowercased())])
    }

    /// Puts a book on the shelf named `shelf`, made if there is none, and leaves it on its others.
    private func putOnShelf(_ shelf: String, bookId: String) throws {
        try addShelfName(shelf)
        try execute("INSERT OR IGNORE INTO book_shelves (book, shelf) SELECT ?, id FROM shelves WHERE name_key = ?",
                    bindings: [.text(bookId), .text(shelf.lowercased())])
    }

    // MARK: - Positions, Attachments, Sessions & Coverage

    func readingPosition(bookId: String) throws -> String? {
        try queue.sync {
            try query("SELECT location FROM reading_positions WHERE book = ?", bindings: [.text(bookId)]) { stmt in
                columnText(stmt, 0) ?? ""
            }.first
        }
    }

    /// When the book's place was last saved, here or on a device it is synced with.
    func readingPositionSavedAt(bookId: String) throws -> Int64? {
        try queue.sync {
            try query("SELECT saved_at FROM reading_position_times WHERE book = ?", bindings: [.text(bookId)]) { stmt in
                sqlite3_column_int64(stmt, 0)
            }.first
        }
    }

    func saveReadingPosition(bookId: String, location: String, progress: Int) throws {
        try queue.sync {
            try transaction {
                try execute(
                    "INSERT OR REPLACE INTO reading_positions (book, location) VALUES (?, ?)",
                    bindings: [.text(bookId), .text(location)]
                )
                try execute(
                    "INSERT OR REPLACE INTO reading_position_times (book, saved_at) VALUES (?, ?)",
                    bindings: [.text(bookId), .int64(Int64((Date().timeIntervalSince1970 * 1000.0).rounded()))]
                )
                try execute(
                    "UPDATE books SET progress = ? WHERE id = ? AND (progress IS NULL OR progress < 100)",
                    bindings: [.int64(Int64(max(0, min(100, progress)))), .text(bookId)]
                )
            }
        }
    }

    func markFinished(bookId: String) throws {
        try queue.sync { try execute("UPDATE books SET progress = 100 WHERE id = ?", bindings: [.text(bookId)]) }
    }

    func resetReadingPosition(bookId: String) throws {
        try queue.sync {
            try transaction {
                try execute("DELETE FROM reading_positions WHERE book = ?", bindings: [.text(bookId)])
                try execute("DELETE FROM reading_position_times WHERE book = ?", bindings: [.text(bookId)])
                try execute("UPDATE books SET progress = NULL WHERE id = ?", bindings: [.text(bookId)])
            }
        }
    }

    func readerAttachments(bookId: String, kind: String) throws -> [String: String] {
        try queue.sync {
            let pairs = try query(
                "SELECT slot, payload FROM reader_attachments WHERE book = ? AND kind = ? ORDER BY slot",
                bindings: [.text(bookId), .text(kind)]
            ) { stmt in
                (columnText(stmt, 0) ?? "", columnText(stmt, 1) ?? "")
            }
            return Dictionary(pairs, uniquingKeysWith: { _, new in new })
        }
    }

    func saveReaderAttachment(bookId: String, kind: String, slot: String, payload: String?) throws {
        try queue.sync {
            if let payload {
                try execute(
                    "INSERT OR REPLACE INTO reader_attachments (book, kind, slot, payload) VALUES (?, ?, ?, ?)",
                    bindings: [.text(bookId), .text(kind), .text(slot), .text(payload)]
                )
            } else {
                try execute(
                    "DELETE FROM reader_attachments WHERE book = ? AND kind = ? AND slot = ?",
                    bindings: [.text(bookId), .text(kind), .text(slot)]
                )
            }
        }
    }

    func annotations(bookId: String) throws -> [CatalogAnnotationRecord] {
        let rows = try readerAttachments(bookId: bookId, kind: "annotation")
        return rows.compactMap { key, payload -> CatalogAnnotationRecord? in
            guard let fields = try? JSONSerialization.jsonObject(with: Data(payload.utf8)) as? [String: Any] else { return nil }
            let record = CatalogAnnotationRecord(id: key, fields: fields)
            return record.page > 0 && !record.quote.isEmpty ? record : nil
        }.sorted { lhs, rhs in
            if lhs.page != rhs.page { return lhs.page < rhs.page }
            return lhs.createdAt > rhs.createdAt
        }
    }

    func allAnnotations() throws -> [(bookId: String, record: CatalogAnnotationRecord)] {
        try queue.sync {
            let rows = try query(
                "SELECT book, slot, payload FROM reader_attachments WHERE kind = 'annotation' ORDER BY book, slot"
            ) { stmt in
                (columnText(stmt, 0) ?? "", columnText(stmt, 1) ?? "", columnText(stmt, 2) ?? "")
            }
            return rows.compactMap { bookId, key, payload in
                guard !bookId.isEmpty,
                      let fields = try? JSONSerialization.jsonObject(with: Data(payload.utf8)) as? [String: Any] else { return nil }
                let record = CatalogAnnotationRecord(id: key, fields: fields)
                guard record.page > 0, !record.quote.isEmpty || !record.note.isEmpty else { return nil }
                return (bookId: bookId, record: record)
            }.sorted { $0.record.createdAt > $1.record.createdAt }
        }
    }

    func saveAnnotation(_ record: CatalogAnnotationRecord, bookId: String) throws {
        var fields = record.fields
        // The shared record form (READING_RECORD_FORMAT in the data module), read alike on Android.
        fields["v"] = 1
        fields["text"] = record.quote
        fields["hlc"] = record.colorIndex
        fields["underline"] = ReadingRecordsKt.markSaysUnderline(style: record.style)
        let json = try String(decoding: JSONSerialization.data(withJSONObject: fields), as: UTF8.self)
        try saveReaderAttachment(bookId: bookId, kind: "annotation", slot: record.id, payload: json)
    }

    func deleteAnnotations(ids: [String], bookId: String) throws {
        try queue.sync {
            try transaction {
                for id in ids where !id.isEmpty {
                    try execute(
                        "DELETE FROM reader_attachments WHERE book = ? AND kind = 'annotation' AND slot = ?",
                        bindings: [.text(bookId), .text(id)]
                    )
                }
            }
        }
    }

    func recordReadingSession(bookId: String, started: Int64, duration: Int64) throws {
        guard duration > 0 else { return }
        try queue.sync {
            knownReading = nil
            try execute(
                "INSERT INTO reading_sessions (book, started, duration) SELECT id, ?, ? FROM books WHERE id = ?",
                bindings: [.int64(started), .int64(duration), .text(bookId)]
            )
        }
    }

    /// The time read in a book on this device, which is what its pace here is judged by.
    func readingMillis(bookId: String) throws -> Int64 {
        try queue.sync {
            try query(
                "SELECT COALESCE(SUM(duration), 0) FROM reading_sessions WHERE book = ?",
                bindings: [.text(bookId)]
            ) { stmt in
                sqlite3_column_int64(stmt, 0)
            }.first ?? 0
        }
    }

    /// The time read on every device synced with, each minute once however many it was read on.
    func readingStatsSnapshot(now: Date = Date(), calendar: Calendar = .current) throws -> CatalogReadingStatsSnapshot {
        let todayStart = calendar.startOfDay(for: now)
        func start(ofDay offset: Int) -> Int64 {
            let day = calendar.date(byAdding: .day, value: offset, to: todayStart) ?? todayStart.addingTimeInterval(Double(offset) * 86_400)
            return Int64((day.timeIntervalSince1970 * 1000.0).rounded())
        }
        return try queue.sync {
            let (log, ids) = try reading()
            func byId(_ millis: [BookFile: KotlinLong]) -> [String: Int64] {
                var result: [String: Int64] = [:]
                for (file, value) in millis { for id in ids[file] ?? [] { result[id] = value.int64Value } }
                return result
            }
            let boundaries = (-6...1).map { KotlinLong(value: start(ofDay: $0)) }
            let days = log.daysMillis(boundaries: boundaries).map(\.int64Value)
            // Calendar weekday is 1 on Sunday; the statistics week starts on Monday.
            let daysSinceMonday = (calendar.component(.weekday, from: now) + 5) % 7
            return CatalogReadingStatsSnapshot(
                todayMillis: days[6],
                daysMillis: days,
                totalMillis: log.totalMillis(),
                booksMillis: byId(log.booksMillis()),
                todayBooksMillis: byId(log.booksMillis(from: start(ofDay: 0), to: start(ofDay: 1))),
                weekBooksMillis: byId(log.booksMillis(from: start(ofDay: -daysSinceMonday), to: start(ofDay: 1)))
            )
        }
    }

    /// Reading time per calendar day over the `days` days ending today, oldest first, on every device.
    func readingDays(days: Int = 366, now: Date = Date(), calendar: Calendar = .current) throws -> [Int64] {
        let count = max(1, days)
        let todayStart = calendar.startOfDay(for: now)
        let boundaries = (0...count).compactMap { calendar.date(byAdding: .day, value: $0 - (count - 1), to: todayStart) }
            .map { KotlinLong(value: Int64(($0.timeIntervalSince1970 * 1000.0).rounded())) }
        guard boundaries.count == count + 1 else { return [] }
        return try queue.sync { try reading().log.daysMillis(boundaries: boundaries).map(\.int64Value) }
    }

    /// What reading a book took: the days it was read on and the time, on every device.
    func bookRead(bookId: String, calendar: Calendar = .current) throws -> BookRead? {
        try queue.sync {
            let (all, ids) = try reading()
            guard let file = ids.first(where: { $0.value.contains(bookId) })?.key else { return nil }
            // No statistic counts the tour's sample book, but its own last page says how it was read.
            let log = SampleBookKt.isSampleBook(filename: file.filename)
                ? ReadingLog.companion.of(times: try ownReadingTimes(bookId: bookId)) : all
            return log.bookRead(book: file) { moment in
                let day = calendar.startOfDay(for: Date(timeIntervalSince1970: Double(moment.int64Value) / 1000))
                return KotlinLong(value: Int64(day.timeIntervalSince1970))
            }
        }
    }

    private func reading() throws -> (log: ReadingLog, ids: [BookFile: [String]]) {
        if let knownReading { return knownReading }
        var ids: [BookFile: [String]] = [:]
        for row in try readRawBookRowsUnlocked() { ids[row.backupKey().file, default: []].append(row.id) }
        for book in try elsewhereRows() { ids[book.key.file, default: []].append(Self.elsewhereID + book.id) }
        let found = (log: try readingLog(), ids: ids)
        knownReading = found
        return found
    }

    /// The name this device reads under in the log, made up the first time.
    private func syncDevice() throws -> String {
        if let known = try query("SELECT id FROM sync_device LIMIT 1", map: { columnText($0, 0) ?? "" }).first { return known }
        let made = LibrarySyncKt.doNewSyncId()
        try execute("INSERT INTO sync_device VALUES (?)", bindings: [.text(made)])
        return made
    }

    private func isSample(_ bookId: String) throws -> Bool {
        try query("SELECT filename FROM books WHERE id = ?", bindings: [.text(bookId)]) { columnText($0, 0) ?? "" }
            .contains { SampleBookKt.isSampleBook(filename: $0) }
    }

    /// The time read here, in `bookId` alone or in every book but the tour's sample book.
    private func ownReadingTimes(bookId: String? = nil) throws -> [ReadTime] {
        let device = try syncDevice()
        let files = Dictionary(uniqueKeysWithValues: try readRawBookRowsUnlocked().map { ($0.id, $0.backupKey().file) })
        return try query(
            "SELECT book, started, duration FROM reading_sessions" + (bookId == nil ? "" : " WHERE book = ?"),
            bindings: bookId.map { [.text($0)] } ?? []
        ) { stmt in
            files[columnText(stmt, 0) ?? ""].flatMap { file -> ReadTime? in
                if bookId == nil && SampleBookKt.isSampleBook(filename: file.filename) { return nil }
                let started = sqlite3_column_int64(stmt, 1)
                return ReadTime(device: device, book: file, spans: [ReadSpan(start: started, end: started + sqlite3_column_int64(stmt, 2))])
            }
        }.compactMap { $0 }
    }

    /// When every book was read on every device: what syncs brought, and what this device recorded itself.
    private func readingLog() throws -> ReadingLog {
        try keptReadingLog().plus(other: ReadingLog.companion.of(times: ownReadingTimes()))
    }

    private func keptReadingLog() throws -> ReadingLog {
        let rows = try query("SELECT device, filename, format, size, title, author, spans FROM reading_log") { stmt in
            (columnText(stmt, 0) ?? "",
             BookFile(filename: columnText(stmt, 1) ?? "", format: columnText(stmt, 2) ?? "", size: sqlite3_column_int64(stmt, 3),
                      title: columnText(stmt, 4) ?? "", author: columnText(stmt, 5) ?? ""),
             columnText(stmt, 6) ?? "")
        }
        return ReadingLog.companion.of(times: try rows.map { device, book, spans in
            ReadTime(device: device, book: book, spans: try ReadingLogKt.readSpans(raw: spans))
        })
    }

    /// Adds `log` to what is kept; nothing kept is ever taken away.
    private func keepReadingLog(_ log: ReadingLog) throws {
        let kept = try keptReadingLog()
        let known = Set(kept.times)
        for time in kept.plus(other: log).times where !known.contains(time) {
            try execute(
                "INSERT OR REPLACE INTO reading_log VALUES (?, ?, ?, ?, ?, ?, ?)",
                bindings: [
                    .text(time.device), .text(time.book.filename), .text(time.book.format), .int64(time.book.size),
                    .text(time.book.title), .text(time.book.author), .text(ReadingLogKt.writeSpans(spans: time.spans)),
                ]
            )
        }
    }

    func readingCoverage(bookId: String, revision: String) throws -> Data? {
        try queue.sync {
            try query(
                "SELECT visited FROM reading_coverage WHERE book = ? AND revision = ?",
                bindings: [.text(bookId), .text(revision)]
            ) { stmt in
                columnBlob(stmt, 0) ?? Data()
            }.first
        }
    }

    func saveReadingCoverage(bookId: String, revision: String, visited: Data) throws {
        try queue.sync {
            try execute(
                "INSERT OR REPLACE INTO reading_coverage (book, revision, visited) VALUES (?, ?, ?)",
                bindings: [.text(bookId), .text(revision), .blob(visited)]
            )
        }
    }

    // MARK: - Study Notebooks

    func studyNotebooks(binned: Bool = false) throws -> [CatalogStudyNotebook] {
        try queue.sync {
            try query(
                """
                SELECT id, title, template, book_id, updated_at, cover, deleted_at
                FROM study_notebooks
                WHERE \(binned ? "deleted_at > 0" : "deleted_at = 0")
                ORDER BY deleted_at DESC, updated_at DESC, title ASC
                """
            ) { stmt in
                CatalogStudyNotebook(
                    id: columnText(stmt, 0) ?? "",
                    title: columnText(stmt, 1) ?? "",
                    template: columnText(stmt, 2) ?? "dot",
                    bookId: columnText(stmt, 3),
                    updatedAt: sqlite3_column_int64(stmt, 4),
                    cover: columnText(stmt, 5) ?? "",
                    deletedAt: sqlite3_column_int64(stmt, 6)
                )
            }
        }
    }

    /// How many pages each notebook has, by its id.
    func studyPageCounts() throws -> [String: Int] {
        try queue.sync {
            let rows = try query("SELECT notebook_id, COUNT(*) FROM study_pages GROUP BY notebook_id") { stmt in
                (columnText(stmt, 0) ?? "", Int(sqlite3_column_int64(stmt, 1)))
            }
            return Dictionary(rows, uniquingKeysWith: { first, _ in first })
        }
    }

    func saveStudyNotebook(_ notebook: CatalogStudyNotebook) throws {
        try queue.sync {
            try execute(
                """
                INSERT OR REPLACE INTO study_notebooks (id, title, template, book_id, updated_at, cover, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                bindings: [
                    .text(notebook.id),
                    .text(notebook.title),
                    .text(notebook.template),
                    notebook.bookId.map { .text($0) } ?? .null,
                    .int64(notebook.updatedAt),
                    .text(notebook.cover),
                    .int64(notebook.deletedAt),
                ]
            )
        }
    }

    func studyEntries(notebookId: String) throws -> [CatalogStudyEntry] {
        try queue.sync {
            try query(
                """
                SELECT id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                FROM study_entries
                WHERE notebook_id = ?
                ORDER BY sort_order ASC, created_at DESC
                """,
                bindings: [.text(notebookId)]
            ) { stmt in
                CatalogStudyEntry(
                    id: columnText(stmt, 0) ?? "",
                    notebookId: columnText(stmt, 1) ?? "",
                    kind: columnText(stmt, 2) ?? "text",
                    body: columnText(stmt, 3) ?? "",
                    quote: columnText(stmt, 4) ?? "",
                    bookId: columnText(stmt, 5),
                    bookTitle: columnText(stmt, 6) ?? "",
                    page: columnOptionalInt(stmt, 7),
                    location: columnText(stmt, 8),
                    inkPayload: columnText(stmt, 9),
                    createdAt: sqlite3_column_int64(stmt, 10),
                    sortOrder: Int(sqlite3_column_int(stmt, 11))
                )
            }
        }
    }

    func studyPages(notebookId: String) throws -> [CatalogStudyPage] {
        try queue.sync {
            try query(
                """
                SELECT notebook_id, page, payload, updated_at
                FROM study_pages
                WHERE notebook_id = ?
                ORDER BY page ASC
                """,
                bindings: [.text(notebookId)]
            ) { stmt in
                CatalogStudyPage(
                    notebookId: columnText(stmt, 0) ?? "",
                    page: Int(sqlite3_column_int(stmt, 1)),
                    payload: columnText(stmt, 2) ?? "",
                    updatedAt: sqlite3_column_int64(stmt, 3)
                )
            }
        }
    }

    func allStudyEntries() throws -> [CatalogStudyEntry] {
        try queue.sync {
            try query(
                """
                SELECT id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                FROM study_entries
                ORDER BY sort_order ASC, created_at DESC
                """
            ) { stmt in
                CatalogStudyEntry(
                    id: columnText(stmt, 0) ?? "",
                    notebookId: columnText(stmt, 1) ?? "",
                    kind: columnText(stmt, 2) ?? "text",
                    body: columnText(stmt, 3) ?? "",
                    quote: columnText(stmt, 4) ?? "",
                    bookId: columnText(stmt, 5),
                    bookTitle: columnText(stmt, 6) ?? "",
                    page: columnOptionalInt(stmt, 7),
                    location: columnText(stmt, 8),
                    inkPayload: columnText(stmt, 9),
                    createdAt: sqlite3_column_int64(stmt, 10),
                    sortOrder: Int(sqlite3_column_int(stmt, 11))
                )
            }
        }
    }

    func saveStudyEntry(_ entry: CatalogStudyEntry) throws {
        try queue.sync {
            try transaction {
                try execute(
                    """
                    INSERT OR REPLACE INTO study_entries
                        (id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    bindings: [
                        .text(entry.id),
                        .text(entry.notebookId),
                        .text(entry.kind),
                        .text(entry.body),
                        .text(entry.quote),
                        entry.bookId.map { .text($0) } ?? .null,
                        .text(entry.bookTitle),
                        entry.page.map { .int64(Int64($0)) } ?? .null,
                        entry.location.map { .text($0) } ?? .null,
                        entry.inkPayload.map { .text($0) } ?? .null,
                        .int64(entry.createdAt),
                        .int64(Int64(entry.sortOrder)),
                    ]
                )
                try execute(
                    "UPDATE study_notebooks SET updated_at = ? WHERE id = ?",
                    bindings: [.int64(entry.createdAt), .text(entry.notebookId)]
                )
            }
        }
    }

    func deleteStudyEntry(id: String) throws {
        try queue.sync {
            try transaction {
                // A notebook counts as changed when anything in it is: a sync tells two copies apart by this.
                try execute(
                    "UPDATE study_notebooks SET updated_at = ? WHERE id = (SELECT notebook_id FROM study_entries WHERE id = ?)",
                    bindings: [.int64(Int64((Date().timeIntervalSince1970 * 1000.0).rounded())), .text(id)]
                )
                try execute("DELETE FROM study_entries WHERE id = ?", bindings: [.text(id)])
            }
        }
    }

    func relinkStudyBook(
        oldBookId: String?,
        newBookId: String,
        newBookTitle: String,
        oldBookTitle: String,
        entryId: String?
    ) throws {
        try queue.sync {
            try transaction {
                if let oldBookId, !oldBookId.isEmpty {
                    try execute(
                        "UPDATE study_entries SET book_id = ?, book_title = ? WHERE book_id = ?",
                        bindings: [.text(newBookId), .text(newBookTitle), .text(oldBookId)]
                    )
                } else if !oldBookTitle.isEmpty {
                    try execute(
                        "UPDATE study_entries SET book_id = ?, book_title = ? WHERE book_title = ?",
                        bindings: [.text(newBookId), .text(newBookTitle), .text(oldBookTitle)]
                    )
                }
                if let entryId, !entryId.isEmpty {
                    try execute(
                        "UPDATE study_entries SET book_id = ?, book_title = ? WHERE id = ?",
                        bindings: [.text(newBookId), .text(newBookTitle), .text(entryId)]
                    )
                }
            }
        }
    }

    func reorderStudyEntries(notebookId: String, orderedIds: [String]) throws {
        try queue.sync {
            try transaction {
                for (index, entryId) in orderedIds.enumerated() {
                    try execute(
                        "UPDATE study_entries SET sort_order = ? WHERE id = ? AND notebook_id = ?",
                        bindings: [.int64(Int64(index)), .text(entryId), .text(notebookId)]
                    )
                }
                try execute("UPDATE study_notebooks SET updated_at = ? WHERE id = ?",
                            bindings: [.int64(Int64((Date().timeIntervalSince1970 * 1000.0).rounded())), .text(notebookId)])
            }
        }
    }

    func renameStudyNotebook(id: String, title: String, updatedAt: Int64) throws {
        try queue.sync {
            try execute(
                "UPDATE study_notebooks SET title = ?, updated_at = ? WHERE id = ?",
                bindings: [.text(title), .int64(updatedAt), .text(id)]
            )
        }
    }

    func updateStudyNotebookTemplate(id: String, template: String, updatedAt: Int64) throws {
        try queue.sync {
            try execute(
                "UPDATE study_notebooks SET template = ?, updated_at = ? WHERE id = ?",
                bindings: [.text(template), .int64(updatedAt), .text(id)]
            )
        }
    }

    func updateStudyNotebookCover(id: String, cover: String, updatedAt: Int64) throws {
        try queue.sync {
            try execute(
                "UPDATE study_notebooks SET cover = ?, updated_at = ? WHERE id = ?",
                bindings: [.text(cover), .int64(updatedAt), .text(id)]
            )
        }
    }

    func softDeleteStudyNotebook(id: String, deletedAt: Int64) throws {
        try queue.sync {
            try execute(
                "UPDATE study_notebooks SET deleted_at = ?, updated_at = ? WHERE id = ?",
                bindings: [.int64(deletedAt), .int64(deletedAt), .text(id)]
            )
        }
    }

    func restoreStudyNotebook(id: String, updatedAt: Int64) throws {
        try queue.sync {
            try execute(
                "UPDATE study_notebooks SET deleted_at = 0, updated_at = ? WHERE id = ?",
                bindings: [.int64(updatedAt), .text(id)]
            )
        }
    }

    func permanentlyDeleteStudyNotebook(id: String) throws {
        try queue.sync {
            try transaction {
                try execute("DELETE FROM study_entries WHERE notebook_id = ?", bindings: [.text(id)])
                try execute("DELETE FROM study_pages WHERE notebook_id = ?", bindings: [.text(id)])
                try execute("DELETE FROM study_notebooks WHERE id = ?", bindings: [.text(id)])
            }
        }
    }

    func saveStudyPage(_ page: CatalogStudyPage) throws {
        try queue.sync {
            try transaction {
                try execute(
                    "INSERT OR REPLACE INTO study_pages (notebook_id, page, payload, updated_at) VALUES (?, ?, ?, ?)",
                    bindings: [
                        .text(page.notebookId),
                        .int64(Int64(page.page)),
                        .text(page.payload),
                        .int64(page.updatedAt),
                    ]
                )
                try execute(
                    "UPDATE study_notebooks SET updated_at = ? WHERE id = ?",
                    bindings: [.int64(page.updatedAt), .text(page.notebookId)]
                )
            }
        }
    }

    func deleteStudyPage(notebookId: String, page: Int) throws {
        try queue.sync {
            try execute(
                "DELETE FROM study_pages WHERE notebook_id = ? AND page = ?",
                bindings: [.text(notebookId), .int64(Int64(page))]
            )
        }
    }

    func allStudyPages() throws -> [CatalogStudyPage] {
        try queue.sync {
            try query(
                """
                SELECT notebook_id, page, payload, updated_at
                FROM study_pages
                ORDER BY notebook_id ASC, page ASC
                """
            ) { stmt in
                CatalogStudyPage(
                    notebookId: columnText(stmt, 0) ?? "",
                    page: Int(sqlite3_column_int(stmt, 1)),
                    payload: columnText(stmt, 2) ?? "",
                    updatedAt: sqlite3_column_int64(stmt, 3)
                )
            }
        }
    }

    func saveStudyPages(notebookId: String, pages: [(Int, String)], updatedAt: Int64) throws {
        guard !pages.isEmpty else { return }
        try queue.sync {
            try transaction {
                for (page, payload) in pages {
                    if payload.isEmpty {
                        try execute(
                            "DELETE FROM study_pages WHERE notebook_id = ? AND page = ?",
                            bindings: [.text(notebookId), .int64(Int64(page))]
                        )
                    } else {
                        try execute(
                            "INSERT OR REPLACE INTO study_pages (notebook_id, page, payload, updated_at) VALUES (?, ?, ?, ?)",
                            bindings: [
                                .text(notebookId),
                                .int64(Int64(page)),
                                .text(payload),
                                .int64(updatedAt),
                            ]
                        )
                    }
                }
                try execute(
                    "UPDATE study_notebooks SET updated_at = ? WHERE id = ?",
                    bindings: [.int64(updatedAt), .text(notebookId)]
                )
            }
        }
    }

    // MARK: - Cross-Platform v2 Backup & Restore

    func exportBackupJSON() throws -> String {
        try exportBackup().toJson()
    }

    func exportBackup() throws -> LibraryBackup {
        try queue.sync { try exportBackupUnlocked() }
    }

    /// The library with what the books in `always` keep too when that is nothing, and without the copies in `without`.
    private func exportBackupUnlocked(always: Set<String> = [], without: Set<String> = []) throws -> LibraryBackup {
        do {
            let shelfRows = try query("SELECT id, name FROM shelves ORDER BY id") { stmt in
                (sqlite3_column_int64(stmt, 0), columnText(stmt, 1) ?? "")
            }

            let posRows = try query("SELECT book, location FROM reading_positions") { stmt in
                (columnText(stmt, 0) ?? "", columnText(stmt, 1) ?? "")
            }
            let positions = Dictionary(posRows, uniquingKeysWith: { _, new in new })
            let timeRows = try query("SELECT book, saved_at FROM reading_position_times") { stmt in
                (columnText(stmt, 0) ?? "", sqlite3_column_int64(stmt, 1))
            }
            let placedAt = Dictionary(timeRows, uniquingKeysWith: { _, new in new })

            let attRows = try query(
                """
                SELECT book, kind, slot, payload
                FROM reader_attachments
                WHERE kind IN ('annotation', 'ink', 'notebook', 'bookmark')
                ORDER BY book, kind, slot
                """
            ) { stmt in
                (
                    columnText(stmt, 0) ?? "",
                    BackupAttachment(
                        kind: columnText(stmt, 1) ?? "",
                        slot: columnText(stmt, 2) ?? "",
                        payload: columnText(stmt, 3) ?? ""
                    )
                )
            }
            let attachmentsByBook = Dictionary(grouping: attRows, by: { $0.0 }).mapValues { $0.map(\.1) }

            let allBooks = try readRawBookRowsUnlocked()
            let booksById = Dictionary(uniqueKeysWithValues: allBooks.map { ($0.id, $0) })

            let backupBooks: [BackupBook] = allBooks.compactMap { row in
                let digest = Self.sha256Hex(row.id)
                if without.contains(digest) { return nil }
                let names = shelfRows.filter { row.shelfIds.contains($0.0) }.map(\.1)
                let position = positions[row.id]
                let notes = attachmentsByBook[row.id] ?? []
                if names.isEmpty && position == nil && row.progress == nil && notes.isEmpty && !always.contains(digest) {
                    return nil
                }
                return BackupBook(
                    id: digest,
                    key: row.backupKey(),
                    shelf: names.first,
                    progress: row.progress.map { KotlinInt(value: Int32($0)) },
                    location: position,
                    opened: row.opened.map { KotlinLong(value: $0) },
                    attachments: notes,
                    placedAt: position == nil ? nil : placedAt[row.id].map { KotlinLong(value: $0) },
                    shelves: names
                )
            }

            let studyNotebooks = try query(
                "SELECT id, title, template, book_id, updated_at, cover FROM study_notebooks WHERE deleted_at = 0"
            ) { stmt -> BackupStudyNotebook in
                let rawBookId = columnText(stmt, 3)
                let resolved = rawBookId.flatMap { booksById[$0] }
                return BackupStudyNotebook(
                    id: columnText(stmt, 0) ?? "",
                    title: columnText(stmt, 1) ?? "",
                    template: columnText(stmt, 2) ?? "dot",
                    bookId: rawBookId.map { Self.sha256Hex($0) },
                    bookKey: resolved?.backupKey(),
                    updatedAt: sqlite3_column_int64(stmt, 4),
                    cover: columnText(stmt, 5) ?? ""
                )
            }

            let studyEntries = try query(
                """
                SELECT id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                FROM study_entries
                WHERE notebook_id IN (SELECT id FROM study_notebooks WHERE deleted_at = 0)
                """
            ) { stmt -> BackupStudyEntry in
                let rawBookId = columnText(stmt, 5)
                let resolved = rawBookId.flatMap { booksById[$0] }
                return BackupStudyEntry(
                    id: columnText(stmt, 0) ?? "",
                    notebookId: columnText(stmt, 1) ?? "",
                    kind: columnText(stmt, 2) ?? "text",
                    body: columnText(stmt, 3) ?? "",
                    quote: columnText(stmt, 4) ?? "",
                    bookId: rawBookId.map { Self.sha256Hex($0) },
                    bookKey: resolved?.backupKey(),
                    bookTitle: columnText(stmt, 6) ?? "",
                    page: columnOptionalInt(stmt, 7).map { KotlinInt(value: Int32($0)) },
                    location: columnText(stmt, 8),
                    inkPayload: columnText(stmt, 9),
                    createdAt: sqlite3_column_int64(stmt, 10),
                    sortOrder: sqlite3_column_int(stmt, 11)
                )
            }

            let studyPages = try query(
                """
                SELECT notebook_id, page, payload
                FROM study_pages
                WHERE notebook_id IN (SELECT id FROM study_notebooks WHERE deleted_at = 0)
                ORDER BY notebook_id, page
                """
            ) { stmt in
                BackupStudyPage(
                    notebookId: columnText(stmt, 0) ?? "",
                    page: sqlite3_column_int(stmt, 1),
                    payload: columnText(stmt, 2) ?? ""
                )
            }

            return LibraryBackup(
                shelves: shelfRows.map(\.1),
                books: backupBooks,
                studyNotebooks: studyNotebooks,
                studyEntries: studyEntries,
                studyPages: studyPages
            ).withoutSample()
        }
    }

    /// What this device brings to a sync with `place`: its own library, and what it keeps for other devices.
    func syncLibrary(place: String) throws -> SyncLibrary {
        try queue.sync {
            knownReading = nil
            return try transaction {
                try takeWaiting()
                let held = Set(try query("SELECT book FROM sync_held WHERE place = ?", bindings: [.text(place)]) { columnText($0, 0) ?? "" })
                return SyncLibrary(library: try librarySynced(try syncCopies()), log: try readingLog(), held: held.isEmpty ? nil : held)
            }
        }
    }

    /// The books that take part in a sync, one for each file; see syncedCopies in the data module.
    private func syncCopies() throws -> [SyncCopy] {
        let here = Set(try query("SELECT DISTINCT book FROM locations") { columnText($0, 0) ?? "" })
        let all = try readRawBookRowsUnlocked().filter { !SampleBookKt.isSampleBook(filename: $0.filename) }.map { row in
            SyncCopy(id: Self.sha256Hex(row.id), key: row.backupKey(), here: here.contains(row.id),
                     opened: row.opened.map { KotlinLong(value: $0) })
        }
        return SyncBooksKt.syncedCopies(copies: all, held: try everHeld())
    }

    private func everHeld() throws -> Set<String> {
        Set(try query("SELECT DISTINCT book FROM sync_held") { columnText($0, 0) ?? "" })
    }

    private func librarySynced(_ copies: [SyncCopy]) throws -> LibraryBackup {
        let taking = Set(copies.map(\.id))
        let others = Set(try readRawBookRowsUnlocked().map { Self.sha256Hex($0.id) }).subtracting(taking)
        let library = try exportBackupUnlocked(always: try everHeld(), without: others)
        return LibraryBackup(
            shelves: library.shelves, books: library.books + (try elsewhereRecords()), studyNotebooks: library.studyNotebooks,
            studyEntries: library.studyEntries, studyPages: library.studyPages
        )
    }

    /// Before the id of a book whose file is on another device, so that no book here can have the same.
    static let elsewhereID = "elsewhere:"

    /// The books whose file is on another device, those the reader removed here among them.
    func elsewhereBooks() throws -> [ElsewhereBook] {
        try queue.sync { try elsewhereRows() }
    }

    private func elsewhereRows() throws -> [ElsewhereBook] {
        try query("SELECT id, filename, format, size, title, author, progress, opened, removed_at FROM elsewhere_books") { stmt in
            ElsewhereBook(
                id: columnText(stmt, 0) ?? "", key: elsewhereKey(stmt),
                progress: columnOptionalInt(stmt, 6).map { KotlinInt(value: Int32($0)) },
                opened: columnOptionalInt64(stmt, 7).map { KotlinLong(value: $0) },
                removedAt: columnOptionalInt64(stmt, 8).map { KotlinLong(value: $0) }
            )
        }
    }

    private func elsewhereKey(_ stmt: OpaquePointer) -> BackupBookKey {
        let format = columnText(stmt, 2) ?? ""
        return BackupBookKey(
            filename: columnText(stmt, 1) ?? "", format: BookFormat.entries.first { $0.name == format } ?? .pdf,
            size: sqlite3_column_int64(stmt, 3), title: columnText(stmt, 4) ?? "", author: columnText(stmt, 5) ?? ""
        )
    }

    private func elsewhereRecords() throws -> [BackupBook] {
        let rows = try query("SELECT book, kind, slot, payload FROM elsewhere_attachments ORDER BY book, kind, slot") { stmt in
            (columnText(stmt, 0) ?? "",
             BackupAttachment(kind: columnText(stmt, 1) ?? "", slot: columnText(stmt, 2) ?? "", payload: columnText(stmt, 3) ?? ""))
        }
        let attachments = Dictionary(grouping: rows, by: { $0.0 }).mapValues { $0.map(\.1) }
        let shelves = Dictionary(uniqueKeysWithValues: try query("SELECT book, names FROM elsewhere_shelves") { stmt in
            (columnText(stmt, 0) ?? "", SyncBooksKt.readShelves(text: columnText(stmt, 1) ?? ""))
        })
        return try query(
            "SELECT id, filename, format, size, title, author, shelf, progress, location, opened, placed_at FROM elsewhere_books ORDER BY id"
        ) { stmt in
            let id = columnText(stmt, 0) ?? ""
            return BackupBook(
                id: id, key: elsewhereKey(stmt), shelf: columnText(stmt, 6),
                progress: columnOptionalInt(stmt, 7).map { KotlinInt(value: Int32($0)) },
                location: columnText(stmt, 8), opened: columnOptionalInt64(stmt, 9).map { KotlinLong(value: $0) },
                attachments: attachments[id] ?? [], placedAt: columnOptionalInt64(stmt, 10).map { KotlinLong(value: $0) },
                shelves: shelves[id]
            )
        }
    }

    private func putElsewhere(_ record: BackupBook) throws {
        let removedAt = try query(
            "SELECT removed_at FROM elsewhere_books WHERE id = ? AND removed_at IS NOT NULL", bindings: [.text(record.id)]
        ) { sqlite3_column_int64($0, 0) }.first
        try execute("DELETE FROM elsewhere_books WHERE id = ?", bindings: [.text(record.id)])
        try execute(
            "INSERT INTO elsewhere_books VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            bindings: [
                .text(record.id), .text(record.key.filename), .text(record.key.format.name), .int64(record.key.size),
                .text(record.key.title), .text(record.key.author), record.shelf.map { .text($0) } ?? .null,
                record.progress.map { .int64($0.int64Value) } ?? .null, record.location.map { .text($0) } ?? .null,
                record.opened.map { .int64($0.int64Value) } ?? .null, record.placedAt.map { .int64($0.int64Value) } ?? .null,
                removedAt.map { .int64($0) } ?? .null,
            ]
        )
        if let shelves = record.shelves {
            try execute("INSERT INTO elsewhere_shelves VALUES (?, ?)", bindings: [.text(record.id), .text(SyncBooksKt.writeShelves(names: shelves))])
        }
        for attachment in record.attachments {
            try execute(
                "INSERT OR REPLACE INTO elsewhere_attachments VALUES (?, ?, ?, ?)",
                bindings: [.text(record.id), .text(attachment.kind), .text(attachment.slot), .text(attachment.payload)]
            )
        }
    }

    /// Gives every book here what was kept of it while its file was on other devices alone: the place,
    /// the shelves, the marks and the notes. It is done as the file comes, before the book can be opened at its
    /// first page and that taken for the place last reached.
    private func takeWaiting() throws {
        guard try queryInt("SELECT COUNT(*) FROM elsewhere_books") > 0 else { return }
        let copies = Dictionary(uniqueKeysWithValues: try syncCopies().filter(\.here).map { ($0.key.file, $0) })
        let waiting = try elsewhereRecords().filter { copies[$0.key.file] != nil }
        guard !waiting.isEmpty else { return }
        let ids = Dictionary(uniqueKeysWithValues: try readRawBookRowsUnlocked().map { (Self.sha256Hex($0.id), $0.id) })
        let library = Dictionary(uniqueKeysWithValues: try exportBackupUnlocked().books.map { ($0.id, $0) })
        for record in waiting {
            guard let copy = copies[record.key.file], let book = ids[copy.id] else { continue }
            let own = library[copy.id] ?? BackupBook(
                id: copy.id, key: copy.key, shelf: nil, progress: nil, location: nil, opened: copy.opened, attachments: [], placedAt: nil, shelves: nil
            )
            let joined = SyncBooksKt.joinBooks(mine: own, theirs: record)
            try writePlace(joined, bookId: book)
            for shelf in joined.onShelves { try putOnShelf(shelf, bookId: book) }
            for attachment in joined.attachments { try writeAttachment(attachment, bookId: book) }
            // What each cloud's last sync knew of the record, it now knows of the book.
            try execute("INSERT OR IGNORE INTO sync_held (place, book) SELECT place, ? FROM sync_held WHERE book = ?",
                        bindings: [.text(copy.id), .text(record.id)])
            if record.id != copy.id { try execute("DELETE FROM sync_held WHERE book = ?", bindings: [.text(record.id)]) }
            try execute("DELETE FROM elsewhere_books WHERE id = ?", bindings: [.text(record.id)])
        }
    }

    private func writePlace(_ record: BackupBook, bookId: String) throws {
        if let location = record.location {
            try execute("INSERT OR REPLACE INTO reading_positions (book, location) VALUES (?, ?)",
                        bindings: [.text(bookId), .text(location)])
            if let at = record.placedAt {
                try execute("INSERT OR REPLACE INTO reading_position_times (book, saved_at) VALUES (?, ?)",
                            bindings: [.text(bookId), .int64(at.int64Value)])
            }
        }
        try execute(
            "UPDATE books SET progress = COALESCE(?, progress), opened = COALESCE(?, opened) WHERE id = ?",
            bindings: [
                record.progress.map { .int64($0.int64Value) } ?? .null,
                record.opened.map { .int64($0.int64Value) } ?? .null,
                .text(bookId),
            ]
        )
    }

    private func writeAttachment(_ attachment: BackupAttachment, bookId: String) throws {
        try execute(
            "INSERT OR REPLACE INTO reader_attachments (book, kind, slot, payload) VALUES (?, ?, ?, ?)",
            bindings: [.text(bookId), .text(attachment.kind), .text(attachment.slot), .text(attachment.payload)]
        )
    }

    func restoreBackupJSON(_ raw: String) throws -> RestoreResult {
        let backup = try LibraryBackup.companion.fromJson(raw: raw)
        return try restoreBackup(backup)
    }

    func restoreBackup(_ backup: LibraryBackup) throws -> RestoreResult {
        try queue.sync {
            var matched: Int32 = 0
            try transaction {
                let allBooks = try readRawBookRowsUnlocked()
                let byDigest = Dictionary(uniqueKeysWithValues: allBooks.map { (Self.sha256Hex($0.id), $0) })
                let byKey = Dictionary(grouping: allBooks, by: { $0.backupKey().file })
                let incomingCounts = Dictionary(
                    backup.books.map { ($0.key.file, 1) },
                    uniquingKeysWith: +
                )

                var exactMatches: [String: RawBookRow] = [:]
                for record in backup.books {
                    if let local = byDigest[record.id], local.format == record.key.format {
                        exactMatches[record.id] = local
                    }
                }
                var restoredIds = Set(exactMatches.values.map(\.id))

                for name in backup.shelves + backup.books.flatMap(\.onShelves) { try addShelfName(name) }

                var resolvedBookByDigest: [String: RawBookRow] = [:]
                for record in backup.books {
                    let matchKey = record.key.file
                    let resolved: RawBookRow?
                    if let exact = exactMatches[record.id] {
                        resolved = exact
                    } else if record.key.size > 0,
                              incomingCounts[matchKey] == 1,
                              let candidates = byKey[matchKey],
                              candidates.count == 1,
                              let single = candidates.first,
                              restoredIds.insert(single.id).inserted {
                        resolved = single
                    } else {
                        resolved = nil
                    }

                    guard let book = resolved else { continue }
                    resolvedBookByDigest[record.id] = book
                    matched += 1

                    // A backup puts a book back on its shelves and takes it from none it has come to stand on since.
                    for shelf in record.onShelves { try putOnShelf(shelf, bookId: book.id) }

                    let existingPos = try query(
                        "SELECT location FROM reading_positions WHERE book = ?",
                        bindings: [.text(book.id)]
                    ) { stmt in columnText(stmt, 0) ?? "" }.first

                    if existingPos == nil && book.progress == nil {
                        if let loc = record.location {
                            try execute(
                                "INSERT INTO reading_positions (book, location) VALUES (?, ?)",
                                bindings: [.text(book.id), .text(loc)]
                            )
                        }
                        if record.progress != nil || record.opened != nil {
                            try execute(
                                "UPDATE books SET progress = ?, opened = COALESCE(opened, ?) WHERE id = ?",
                                bindings: [
                                    record.progress.map { .int64($0.int64Value) } ?? .null,
                                    record.opened.map { .int64($0.int64Value) } ?? .null,
                                    .text(book.id),
                                ]
                            )
                        }
                    }

                    for attachment in record.attachments {
                        try execute(
                            "INSERT OR IGNORE INTO reader_attachments (book, kind, slot, payload) VALUES (?, ?, ?, ?)",
                            bindings: [
                                .text(book.id),
                                .text(attachment.kind),
                                .text(attachment.slot),
                                .text(attachment.payload),
                            ]
                        )
                    }
                }

                func resolveStudyBookId(digestId: String?, key: BackupBookKey?) -> String? {
                    if let digestId {
                        if let resolved = resolvedBookByDigest[digestId] { return resolved.id }
                        if let direct = byDigest[digestId] { return direct.id }
                    }
                    if let key, let candidates = byKey[key.file], candidates.count == 1 {
                        return candidates[0].id
                    }
                    return nil
                }

                for nb in backup.studyNotebooks {
                    try execute(
                        "INSERT OR IGNORE INTO study_notebooks (id, title, template, book_id, updated_at, cover) VALUES (?, ?, ?, ?, ?, ?)",
                        bindings: [
                            .text(nb.id),
                            .text(nb.title),
                            .text(nb.template_),
                            resolveStudyBookId(digestId: nb.bookId, key: nb.bookKey).map { .text($0) } ?? .null,
                            .int64(nb.updatedAt),
                            .text(nb.cover),
                        ]
                    )
                    try execute(
                        "UPDATE study_notebooks SET deleted_at = 0 WHERE id = ?",
                        bindings: [.text(nb.id)]
                    )
                }

                for entry in backup.studyEntries {
                    try execute(
                        """
                        INSERT OR IGNORE INTO study_entries (
                            id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        bindings: [
                            .text(entry.id),
                            .text(entry.notebookId),
                            .text(entry.kind),
                            .text(entry.body),
                            .text(entry.quote),
                            resolveStudyBookId(digestId: entry.bookId, key: entry.bookKey).map { .text($0) } ?? .null,
                            .text(entry.bookTitle),
                            entry.page.map { .int64($0.int64Value) } ?? .null,
                            entry.location.map { .text($0) } ?? .null,
                            entry.inkPayload.map { .text($0) } ?? .null,
                            .int64(entry.createdAt),
                            .int64(Int64(entry.sortOrder)),
                        ]
                    )
                }

                let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                for page in backup.studyPages {
                    try execute(
                        """
                        INSERT OR IGNORE INTO study_pages (notebook_id, page, payload, updated_at)
                        SELECT ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM study_notebooks WHERE id = ?)
                        """,
                        bindings: [
                            .text(page.notebookId),
                            .int64(Int64(page.page)),
                            .text(page.payload),
                            .int64(nowMs),
                            .text(page.notebookId),
                        ]
                    )
                }
            }
            let unmatched = Int32(backup.books.count) - matched
            return RestoreResult(matched: matched, unmatched: unmatched)
        }
    }

    /// Makes this library hold `merged`, the state two devices agreed on, where it held `local` when
    /// the sync with `place` began; the same as Android's LibraryDatabase.applySync. What changed here
    /// since is left as it is now, and only what differs is written (takeSync in the data module).
    /// What `merged` dropped was removed on the other device: a mark goes, a notebook goes to the bin,
    /// from which it can be brought back. A book whose file is not here is kept as it is for the
    /// devices that have it, and `log` is the reading time of all of them.
    func applySync(local: LibraryBackup, merged: LibraryBackup, log: ReadingLog? = nil, place: String = "icloud") throws {
        try queue.sync {
            knownReading = nil
            try transaction {
                let copies = try syncCopies()
                let taken = SyncBooksKt.takeSync(local: local, current: try librarySynced(copies), merged: merged, copies: copies)
                let changes = taken.changes
                let byDigest = Dictionary(uniqueKeysWithValues: try readRawBookRowsUnlocked().map { (Self.sha256Hex($0.id), $0) })
                let byFile = Dictionary(uniqueKeysWithValues: copies.compactMap { copy in byDigest[copy.id].map { (copy.key.file, $0) } })
                func bookFor(_ record: BackupBook) -> RawBookRow? { taken.own[record.id].flatMap { byDigest[$0] } }
                for name in merged.shelves { try addShelfName(name) }
                for change in changes.putOnShelves {
                    guard let book = bookFor(change.book) else { continue }
                    try putOnShelf(change.shelf, bookId: book.id)
                }
                for change in changes.takeOffShelves {
                    guard let book = bookFor(change.book) else { continue }
                    try execute("DELETE FROM book_shelves WHERE book = ? AND shelf IN (SELECT id FROM shelves WHERE name_key = ?)",
                                bindings: [.text(book.id), .text(change.shelf.lowercased())])
                }
                for name in changes.removeShelves {
                    try execute("DELETE FROM shelves WHERE name_key = ? AND id NOT IN (SELECT shelf FROM book_shelves)",
                                bindings: [.text(name.lowercased())])
                }
                for record in changes.places {
                    guard let book = bookFor(record) else { continue }
                    try writePlace(record, bookId: book.id)
                }
                for change in changes.removeAttachments {
                    guard let book = bookFor(change.book) else { continue }
                    try execute("DELETE FROM reader_attachments WHERE book = ? AND kind = ? AND slot = ?",
                                bindings: [.text(book.id), .text(change.attachment.kind), .text(change.attachment.slot)])
                }
                for change in changes.putAttachments {
                    guard let book = bookFor(change.book) else { continue }
                    try writeAttachment(change.attachment, bookId: book.id)
                }
                for id in taken.dropElsewhere { try execute("DELETE FROM elsewhere_books WHERE id = ?", bindings: [.text(id)]) }
                for record in taken.putElsewhere { try putElsewhere(record) }
                try execute("DELETE FROM sync_held WHERE place = ?", bindings: [.text(place)])
                for id in taken.held.union([SyncBooksKt.SYNC_HELD_KNOWN]) {
                    try execute("INSERT INTO sync_held VALUES (?, ?)", bindings: [.text(place), .text(id)])
                }
                if let log { try keepReadingLog(log) }
                func studyBookId(_ digestId: String?, _ key: BackupBookKey?) -> String? {
                    if let digestId, let direct = byDigest[digestId] { return direct.id }
                    return key.flatMap { byFile[$0.file]?.id }
                }
                func studyBook(_ digestId: String?, _ key: BackupBookKey?) -> Binding {
                    studyBookId(digestId, key).map { .text($0) } ?? .null
                }
                let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                for nb in changes.putNotebooks {
                    try execute(
                        "INSERT OR IGNORE INTO study_notebooks (id, title, template, book_id, updated_at, cover) VALUES (?, ?, ?, ?, ?, ?)",
                        bindings: [.text(nb.id), .text(nb.title), .text(nb.template_), studyBook(nb.bookId, nb.bookKey),
                                   .int64(nb.updatedAt), .text(nb.cover)]
                    )
                    // One put in the bin here after the other device last changed it stays there.
                    try execute(
                        "UPDATE study_notebooks SET title = ?, template = ?, updated_at = ?, cover = ?, deleted_at = 0 WHERE id = ? AND deleted_at <= ?",
                        bindings: [.text(nb.title), .text(nb.template_), .int64(nb.updatedAt), .text(nb.cover), .text(nb.id), .int64(nb.updatedAt)]
                    )
                }
                for id in changes.binNotebooks {
                    try execute("UPDATE study_notebooks SET deleted_at = ? WHERE id = ? AND deleted_at = 0",
                                bindings: [.int64(nowMs), .text(id)])
                }
                for id in changes.removeEntries {
                    try execute("DELETE FROM study_entries WHERE id = ?", bindings: [.text(id)])
                }
                for entry in changes.putEntries {
                    try execute(
                        """
                        INSERT OR REPLACE INTO study_entries (
                            id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        bindings: [
                            .text(entry.id), .text(entry.notebookId), .text(entry.kind), .text(entry.body), .text(entry.quote),
                            studyBook(entry.bookId, entry.bookKey), .text(entry.bookTitle),
                            entry.page.map { .int64($0.int64Value) } ?? .null,
                            entry.location.map { .text($0) } ?? .null,
                            entry.inkPayload.map { .text($0) } ?? .null,
                            .int64(entry.createdAt), .int64(Int64(entry.sortOrder)),
                        ]
                    )
                }
                for page in changes.removePages {
                    try execute("DELETE FROM study_pages WHERE notebook_id = ? AND page = ?",
                                bindings: [.text(page.notebookId), .int64(Int64(page.page))])
                }
                for page in changes.putPages {
                    try execute(
                        "INSERT OR REPLACE INTO study_pages (notebook_id, page, payload, updated_at) VALUES (?, ?, ?, ?)",
                        bindings: [.text(page.notebookId), .int64(Int64(page.page)), .text(page.payload), .int64(nowMs)]
                    )
                }
                for nb in changes.linkNotebooks {
                    guard let book = studyBookId(nb.bookId, nb.bookKey) else { continue }
                    try execute("UPDATE study_notebooks SET book_id = ? WHERE id = ? AND book_id IS NULL", bindings: [.text(book), .text(nb.id)])
                }
                for entry in changes.linkEntries {
                    guard let book = studyBookId(entry.bookId, entry.bookKey) else { continue }
                    try execute("UPDATE study_entries SET book_id = ? WHERE id = ? AND book_id IS NULL", bindings: [.text(book), .text(entry.id)])
                }
            }
        }
    }

    // MARK: - Helpers

    static func encodePdfPosition(page: Int) -> String {
        "pdf2:\(max(1, page)):page:fit:100:0:0:0"
    }

    static func decodePdfPage(from location: String?) -> Int? {
        guard let location, !location.isEmpty else { return nil }
        let parts = location.split(separator: ":", maxSplits: 7, omittingEmptySubsequences: false)
        if parts.count == 8, parts[0] == "pdf1" || parts[0] == "pdf2", let page = Int(parts[1]), page >= 1 {
            return page
        }
        if let plain = Int(location), plain >= 1 {
            return plain
        }
        return nil
    }

    /// A page's share of its book, for a book with no reading position of its own: one never opened, or a legacy record.
    /// The reader writes ReadingPosition.percent instead.
    static func progressForPage(_ page: Int, total: Int) -> Int {
        guard total > 0 else { return 0 }
        return max(0, min(100, Int(((Double(page) / Double(total)) * 100.0).rounded())))
    }

    static func sha256Hex(_ text: String) -> String {
        let digest = SHA256.hash(data: Data(text.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    // MARK: - Private Schema & Queries

    private struct RawBookRow {
        let id: String
        let filename: String
        let format: BookFormat
        let title: String
        let author: String
        let pages: Int?
        let size: Int64
        let modified: Int64
        let added: Int64
        let opened: Int64?
        let favorite: Bool
        let progress: Int?
        let shelfIds: Set<Int64>
        let series: String
        let seriesIndex: Int
        let tags: [String]

        func backupKey() -> BackupBookKey {
            BackupBookKey(
                filename: filename,
                format: format,
                size: max(0, size),
                title: title,
                author: author
            )
        }
    }

    private enum Binding {
        case text(String)
        case int64(Int64)
        case blob(Data)
        case null
    }

    private func migrateIfNeeded() throws {
        let current = try queryInt("PRAGMA user_version;")
        try createSyncTablesIfNeeded()
        // A library a newer version has already changed is left as it is, with its own number.
        if current >= Self.schemaVersionNumber { return }
        try transaction {
            if current == 0 {
                try createAllTablesV10()
                for step in SyncBooksKt.BOOK_SHELVES { try execute(step) }
            } else if current < Self.schemaVersionNumber {
                if current < 2 { try createReadingPositionsTable() }
                if current < 3 { try createReaderAttachmentsTable() }
                if current < 4 { try createReadingSessionsTable() }
                if current < 5 { try createReadingCoverageTable() }
                if current < 6 { try createStudyNotebooksTables() }
                if current >= 6 && current < 7, !(try hasColumn(table: "study_entries", column: "sort_order")) {
                    try execute("ALTER TABLE study_entries ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
                    try execute("CREATE INDEX IF NOT EXISTS study_entries_notebook_order ON study_entries (notebook_id, sort_order ASC, created_at DESC)")
                }
                if current < 8 {
                    if !(try hasColumn(table: "books", column: "series")) {
                        try execute("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
                    }
                    if !(try hasColumn(table: "books", column: "series_index")) {
                        try execute("ALTER TABLE books ADD COLUMN series_index INTEGER NOT NULL DEFAULT 0")
                    }
                    if !(try hasColumn(table: "books", column: "tags")) {
                        try execute("ALTER TABLE books ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                    }
                }
                if current < 9 { try createStudyPagesTable() }
                if current < 10 {
                    if !(try hasColumn(table: "study_notebooks", column: "cover")) {
                        try execute("ALTER TABLE study_notebooks ADD COLUMN cover TEXT NOT NULL DEFAULT ''")
                    }
                    if !(try hasColumn(table: "study_notebooks", column: "deleted_at")) {
                        try execute("ALTER TABLE study_notebooks ADD COLUMN deleted_at INTEGER NOT NULL DEFAULT 0")
                    }
                }
                if current < 11 { for step in SyncBooksKt.BOOK_SHELVES { try execute(step) } }
            }
            try execute("PRAGMA user_version = \(Self.schemaVersionNumber);")
        }
    }

    /// When each place was saved, for telling two devices' places apart in a sync, and the tables the
    /// syncs keep (SYNC_TABLES in the data module). They are tables of their own, made where they are
    /// missing, so the library's own tables stay as every version knows them.
    private func createSyncTablesIfNeeded() throws {
        try execute("CREATE TABLE IF NOT EXISTS reading_position_times (book TEXT PRIMARY KEY NOT NULL, saved_at INTEGER NOT NULL)")
        for table in SyncBooksKt.SYNC_TABLES { try execute(table) }
    }

    private func createAllTablesV10() throws {
        try execute("CREATE TABLE IF NOT EXISTS sources (uri TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
        try execute(
            """
            CREATE TABLE IF NOT EXISTS folders (
                source TEXT NOT NULL REFERENCES sources(uri) ON DELETE CASCADE,
                id TEXT NOT NULL,
                parent TEXT,
                name TEXT NOT NULL,
                PRIMARY KEY (source, id)
            )
            """
        )
        try execute("CREATE TABLE IF NOT EXISTS shelves (id INTEGER PRIMARY KEY, name TEXT NOT NULL, name_key TEXT UNIQUE NOT NULL)")
        try execute(
            """
            CREATE TABLE IF NOT EXISTS books (
                id TEXT PRIMARY KEY NOT NULL,
                filename TEXT NOT NULL,
                format TEXT NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                pages INTEGER,
                size INTEGER NOT NULL,
                modified INTEGER NOT NULL,
                added INTEGER NOT NULL,
                opened INTEGER,
                favorite INTEGER NOT NULL DEFAULT 0,
                progress INTEGER,
                hidden INTEGER NOT NULL DEFAULT 0,
                shelf_id INTEGER REFERENCES shelves(id) ON DELETE SET NULL,
                series TEXT NOT NULL DEFAULT '',
                series_index INTEGER NOT NULL DEFAULT 0,
                tags TEXT NOT NULL DEFAULT ''
            )
            """
        )
        try execute(
            """
            CREATE TABLE IF NOT EXISTS locations (
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                source TEXT NOT NULL,
                folder TEXT NOT NULL,
                uri TEXT NOT NULL,
                PRIMARY KEY (book, source, folder),
                FOREIGN KEY (source, folder) REFERENCES folders(source, id) ON DELETE CASCADE
            )
            """
        )
        try execute("CREATE INDEX IF NOT EXISTS locations_by_folder ON locations(source, folder)")
        try execute("CREATE INDEX IF NOT EXISTS books_by_shelf ON books(shelf_id)")
        try execute(
            """
            CREATE TABLE IF NOT EXISTS reading_history (
                id INTEGER PRIMARY KEY,
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                opened INTEGER NOT NULL
            )
            """
        )
        try createReadingPositionsTable()
        try createReaderAttachmentsTable()
        try createReadingSessionsTable()
        try createReadingCoverageTable()
        try createStudyNotebooksTables()
        try createStudyPagesTable()
    }

    private func createReadingPositionsTable() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS reading_positions (
                book TEXT PRIMARY KEY NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                location TEXT NOT NULL
            )
            """
        )
    }

    private func createReaderAttachmentsTable() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS reader_attachments (
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                kind TEXT NOT NULL,
                slot TEXT NOT NULL,
                payload TEXT NOT NULL,
                PRIMARY KEY (book, kind, slot)
            )
            """
        )
    }

    private func createReadingSessionsTable() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS reading_sessions (
                id INTEGER PRIMARY KEY,
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                started INTEGER NOT NULL,
                duration INTEGER NOT NULL CHECK (duration > 0)
            )
            """
        )
    }

    private func createReadingCoverageTable() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS reading_coverage (
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                revision TEXT NOT NULL,
                visited BLOB NOT NULL,
                PRIMARY KEY (book, revision)
            ) WITHOUT ROWID
            """
        )
    }

    private func createStudyNotebooksTables() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS study_notebooks (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                template TEXT NOT NULL DEFAULT 'dot',
                book_id TEXT,
                updated_at INTEGER NOT NULL,
                cover TEXT NOT NULL DEFAULT '',
                deleted_at INTEGER NOT NULL DEFAULT 0
            )
            """
        )
        try execute(
            """
            CREATE TABLE IF NOT EXISTS study_entries (
                id TEXT PRIMARY KEY NOT NULL,
                notebook_id TEXT NOT NULL REFERENCES study_notebooks(id) ON DELETE CASCADE,
                kind TEXT NOT NULL,
                body TEXT NOT NULL DEFAULT '',
                quote TEXT NOT NULL DEFAULT '',
                book_id TEXT,
                book_title TEXT NOT NULL DEFAULT '',
                page INTEGER,
                location TEXT,
                ink_payload TEXT,
                created_at INTEGER NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0
            )
            """
        )
        try execute("CREATE INDEX IF NOT EXISTS study_entries_notebook ON study_entries (notebook_id, created_at DESC)")
        try execute("CREATE INDEX IF NOT EXISTS study_entries_notebook_order ON study_entries (notebook_id, sort_order ASC, created_at DESC)")
    }

    private func createStudyPagesTable() throws {
        try execute(
            """
            CREATE TABLE IF NOT EXISTS study_pages (
                notebook_id TEXT NOT NULL REFERENCES study_notebooks(id) ON DELETE CASCADE,
                page INTEGER NOT NULL,
                payload TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (notebook_id, page)
            )
            """
        )
    }

    private func ensureLocalSource() throws {
        try execute(
            "INSERT OR IGNORE INTO sources (uri, name) VALUES (?, ?)",
            bindings: [.text(Self.localSourceURI), .text(Self.localSourceName)]
        )
        try execute(
            "INSERT OR IGNORE INTO folders (source, id, parent, name) VALUES (?, ?, NULL, ?)",
            bindings: [.text(Self.localSourceURI), .text(Self.localSourceURI), .text(Self.localSourceName)]
        )
    }

    private func readRawBookRowsUnlocked(whereClause: String = "", bindings: [Binding] = []) throws -> [RawBookRow] {
        let shelves = try shelvesByBook()
        return try query(
            """
            SELECT id, filename, format, title, author, pages, size, modified, added, opened,
                   favorite, progress, series, series_index, tags
            FROM books \(whereClause)
            """,
            bindings: bindings
        ) { stmt in
            let filename = columnText(stmt, 1) ?? ""
            let formatName = columnText(stmt, 2) ?? "PDF"
            let format = BookFormat.entries.first { $0.name == formatName } ?? .pdf
            let rawTitle = columnText(stmt, 3) ?? ""
            let rawAuthor = columnText(stmt, 4) ?? ""
            return RawBookRow(
                id: columnText(stmt, 0) ?? "",
                filename: filename,
                format: format,
                title: LibraryModelsKt.resolveBookTitle(title: rawTitle, filename: filename),
                author: LibraryModelsKt.cleanMetadataText(text: rawAuthor),
                pages: columnOptionalInt(stmt, 5),
                size: sqlite3_column_int64(stmt, 6),
                modified: sqlite3_column_int64(stmt, 7),
                added: sqlite3_column_int64(stmt, 8),
                opened: columnOptionalInt64(stmt, 9),
                favorite: sqlite3_column_int(stmt, 10) != 0,
                progress: columnOptionalInt(stmt, 11),
                shelfIds: shelves[columnText(stmt, 0) ?? ""] ?? [],
                series: columnText(stmt, 12) ?? "",
                seriesIndex: Int(sqlite3_column_int(stmt, 13)),
                tags: decodeTags(columnText(stmt, 14) ?? "")
            )
        }
    }

    private func readBooksUnlocked(whereClause: String = "", bindings: [Binding] = []) throws -> [Book] {
        let rows = try readRawBookRowsUnlocked(whereClause: whereClause, bindings: bindings)
        let posRows = try query("SELECT book, location FROM reading_positions") { stmt in
            (columnText(stmt, 0) ?? "", columnText(stmt, 1) ?? "")
        }
        let positions = Dictionary(posRows, uniquingKeysWith: { _, new in new })

        let markRows = try query("SELECT book, slot, payload FROM reader_attachments WHERE kind = 'bookmark'") { stmt in
            (columnText(stmt, 0) ?? "", Int(columnText(stmt, 1) ?? ""), columnText(stmt, 2) ?? "")
        }
        var marksByBook: [String: Set<Int>] = [:]
        var markPlaces: [String: [Int: String]] = [:]
        for (bookId, page, place) in markRows {
            if let page, page > 0 {
                marksByBook[bookId, default: []].insert(page)
                // A page's place says no more than its number, unless the page's first words are kept with it.
                if !place.isEmpty, Self.decodePdfPage(from: place) == nil || !BookmarkWordsKt.wordsOfBookmark(place: place).isEmpty { markPlaces[bookId, default: [:]][page] = place }
            }
        }

        return rows.map { row in
            let totalPages = max(1, row.pages ?? 1)
            let keptPage = Self.decodePdfPage(from: positions[row.id])
            let decodedPage = keptPage ?? 1
            let page = max(1, min(decodedPage, totalPages))
            let openedDate: Date
            if let openedMs = row.opened {
                openedDate = Date(timeIntervalSince1970: Double(openedMs) / 1000.0)
            } else {
                openedDate = Date(timeIntervalSince1970: Double(row.added) / 1000.0)
            }
            return Book(
                id: row.id,
                filename: row.filename,
                format: row.format.name,
                title: row.title,
                author: row.author.isEmpty ? nil : row.author,
                pages: totalPages,
                size: row.size,
                modified: row.modified,
                added: row.added,
                page: page,
                progress: row.progress,
                bookmarks: marksByBook[row.id] ?? [],
                location: keptPage == nil ? positions[row.id].flatMap { $0.isEmpty ? nil : $0 } : nil,
                bookmarkPlaces: markPlaces[row.id] ?? [:],
                lastOpened: openedDate,
                favorite: row.favorite,
                shelfIds: row.shelfIds,
                series: row.series,
                tags: row.tags
            )
        }
    }

    private func encodeTags(_ tags: [String]) -> String {
        guard !tags.isEmpty,
              let data = try? JSONSerialization.data(withJSONObject: tags),
              let string = String(data: data, encoding: .utf8) else {
            return ""
        }
        return string
    }

    private func decodeTags(_ raw: String) -> [String] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        if let data = trimmed.data(using: .utf8),
           let array = try? JSONSerialization.jsonObject(with: data) as? [String] {
            return array.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        }
        return trimmed.split(separator: ",").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
    }

    private func hasColumn(table: String, column: String) throws -> Bool {
        let names = try query("PRAGMA table_info(\(table))") { stmt in
            columnText(stmt, 1) ?? ""
        }
        return names.contains(column)
    }

    private func transaction<T>(_ block: () throws -> T) throws -> T {
        try execute("BEGIN IMMEDIATE TRANSACTION;")
        do {
            let result = try block()
            try execute("COMMIT;")
            return result
        } catch {
            try? execute("ROLLBACK;")
            throw error
        }
    }

    private func execute(_ sql: String, bindings: [Binding] = []) throws {
        guard let db else { throw CatalogDatabaseError.openFailed("Database closed") }
        if bindings.isEmpty {
            var errorMessage: UnsafeMutablePointer<CChar>?
            let rc = sqlite3_exec(db, sql, nil, nil, &errorMessage)
            if rc != SQLITE_OK {
                let text = errorMessage.map { String(cString: $0) } ?? String(cString: sqlite3_errmsg(db))
                sqlite3_free(errorMessage)
                throw CatalogDatabaseError.statementFailed(text)
            }
            return
        }
        let stmt = try prepare(sql, bindings: bindings)
        defer { sqlite3_finalize(stmt) }
        let rc = sqlite3_step(stmt)
        if rc != SQLITE_DONE && rc != SQLITE_ROW {
            throw CatalogDatabaseError.statementFailed(String(cString: sqlite3_errmsg(db)))
        }
    }

    private func queryInt(_ sql: String, bindings: [Binding] = []) throws -> Int {
        try query(sql, bindings: bindings) { stmt in
            Int(sqlite3_column_int64(stmt, 0))
        }.first ?? 0
    }

    private func query<T>(_ sql: String, bindings: [Binding] = [], map: (OpaquePointer) -> T) throws -> [T] {
        guard let db else { throw CatalogDatabaseError.openFailed("Database closed") }
        let stmt = try prepare(sql, bindings: bindings)
        defer { sqlite3_finalize(stmt) }
        var rows: [T] = []
        while true {
            let rc = sqlite3_step(stmt)
            if rc == SQLITE_ROW {
                rows.append(map(stmt))
            } else if rc == SQLITE_DONE {
                break
            } else {
                throw CatalogDatabaseError.statementFailed(String(cString: sqlite3_errmsg(db)))
            }
        }
        return rows
    }

    private func prepare(_ sql: String, bindings: [Binding]) throws -> OpaquePointer {
        guard let db else { throw CatalogDatabaseError.openFailed("Database closed") }
        var stmt: OpaquePointer?
        guard sqlite3_prepare_v2(db, sql, -1, &stmt, nil) == SQLITE_OK, let stmt else {
            throw CatalogDatabaseError.statementFailed(String(cString: sqlite3_errmsg(db)))
        }
        for (index, binding) in bindings.enumerated() {
            let col = Int32(index + 1)
            let rc: Int32
            switch binding {
            case .text(let value):
                rc = sqlite3_bind_text(stmt, col, value, -1, sqliteTransient)
            case .int64(let value):
                rc = sqlite3_bind_int64(stmt, col, value)
            case .blob(let data):
                if data.isEmpty {
                    rc = sqlite3_bind_blob(stmt, col, nil, 0, sqliteTransient)
                } else {
                    rc = data.withUnsafeBytes { ptr in
                        sqlite3_bind_blob(stmt, col, ptr.baseAddress, Int32(data.count), sqliteTransient)
                    }
                }
            case .null:
                rc = sqlite3_bind_null(stmt, col)
            }
            if rc != SQLITE_OK {
                sqlite3_finalize(stmt)
                throw CatalogDatabaseError.statementFailed(String(cString: sqlite3_errmsg(db)))
            }
        }
        return stmt
    }

    private func columnText(_ stmt: OpaquePointer, _ col: Int32) -> String? {
        guard sqlite3_column_type(stmt, col) != SQLITE_NULL,
              let cString = sqlite3_column_text(stmt, col) else {
            return nil
        }
        return String(cString: cString)
    }

    private func columnOptionalInt(_ stmt: OpaquePointer, _ col: Int32) -> Int? {
        sqlite3_column_type(stmt, col) == SQLITE_NULL ? nil : Int(sqlite3_column_int(stmt, col))
    }

    private func columnOptionalInt64(_ stmt: OpaquePointer, _ col: Int32) -> Int64? {
        sqlite3_column_type(stmt, col) == SQLITE_NULL ? nil : sqlite3_column_int64(stmt, col)
    }

    private func columnBlob(_ stmt: OpaquePointer, _ col: Int32) -> Data? {
        guard sqlite3_column_type(stmt, col) != SQLITE_NULL else { return nil }
        let bytes = sqlite3_column_bytes(stmt, col)
        guard bytes > 0, let ptr = sqlite3_column_blob(stmt, col) else { return Data() }
        return Data(bytes: ptr, count: Int(bytes))
    }
}

struct IosCustomPaperTemplate: Codable, Equatable, Sendable {
    let id: String
    let name: String
    let createdAt: Int64
    let forPage: Bool
}

final class IosCustomPaperTemplateStore: @unchecked Sendable {
    enum ImportResult {
        case imported(IosCustomPaperTemplate)
        case needsPdfPageChoice(path: String, displayName: String, pageCount: Int)
        case failed
    }

    static let maxPdfPages = 300
    private static let paperBg = UIColor(red: 250.0 / 255.0, green: 248.0 / 255.0, blue: 244.0 / 255.0, alpha: 1.0)
    private static let templateLongSide: CGFloat = 2000.0
    private static let thumbnailLongSide: CGFloat = 420.0

    let rootDir: URL
    private let lock = NSLock()
    private var indexURL: URL { rootDir.appendingPathComponent("index.json", isDirectory: false) }
    private var pendingPdfURL: URL { rootDir.appendingPathComponent("pending.pdf", isDirectory: false) }

    init(rootDir: URL) {
        self.rootDir = rootDir
        try? FileManager.default.createDirectory(at: rootDir, withIntermediateDirectories: true)
    }

    func list() -> [IosCustomPaperTemplate] {
        lock.lock()
        defer { lock.unlock() }
        return readIndexLocked()
    }

    func imageData(id: String, thumbnail: Bool) -> Data? {
        let key = id.hasPrefix("custom:") ? String(id.dropFirst("custom:".count)) : id
        guard !key.isEmpty, !key.contains("/") else { return nil }
        let primary = rootDir.appendingPathComponent(thumbnail ? "\(key).thumb.png" : "\(key).png", isDirectory: false)
        if let data = try? Data(contentsOf: primary) { return data }
        if thumbnail {
            let fallback = rootDir.appendingPathComponent("\(key).png", isDirectory: false)
            return try? Data(contentsOf: fallback)
        }
        return nil
    }

    func delete(id: String) {
        let key = id.hasPrefix("custom:") ? String(id.dropFirst("custom:".count)) : id
        lock.lock()
        defer { lock.unlock() }
        let updated = readIndexLocked().filter { $0.id != id }
        writeIndexLocked(updated)
        try? FileManager.default.removeItem(at: rootDir.appendingPathComponent("\(key).png"))
        try? FileManager.default.removeItem(at: rootDir.appendingPathComponent("\(key).thumb.png"))
    }

    func inspectOrImport(url: URL) -> ImportResult {
        try? FileManager.default.createDirectory(at: rootDir, withIntermediateDirectories: true)
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }

        let displayName = url.deletingPathExtension().lastPathComponent
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .isEmpty ? String(localized: "Custom template") : url.deletingPathExtension().lastPathComponent

        guard let data = try? Data(contentsOf: url), !data.isEmpty else {
            return .failed
        }

        let isPdf = url.pathExtension.lowercased() == "pdf" || data.starts(with: Data("%PDF-".utf8))
        if isPdf {
            do {
                try data.write(to: pendingPdfURL, options: .atomic)
            } catch {
                return .failed
            }
            guard let doc = PDFDocument(url: pendingPdfURL), doc.pageCount > 0 else {
                return .failed
            }
            if doc.pageCount == 1 {
                if let imported = importPdfPage(path: pendingPdfURL.path, displayName: displayName, pageIndex: 0) {
                    return .imported(imported)
                }
                return .failed
            }
            return .needsPdfPageChoice(path: pendingPdfURL.path, displayName: displayName, pageCount: doc.pageCount)
        }

        guard let image = UIImage(data: data), image.size.width > 0, image.size.height > 0 else {
            return .failed
        }
        let persisted = persistTemplateImage(image, name: displayName, forPage: false)
        return .imported(persisted)
    }

    func renderPdfPageThumbnail(path: String, pageIndex: Int) -> Data? {
        guard let doc = PDFDocument(url: URL(fileURLWithPath: path)),
              let page = doc.page(at: pageIndex) else { return nil }
        let rendered = renderPdfPageImage(page, maxSide: 320.0)
        return rendered.pngData()
    }

    func importPdfPage(path: String, displayName: String, pageIndex: Int) -> IosCustomPaperTemplate? {
        guard let doc = PDFDocument(url: URL(fileURLWithPath: path)),
              let page = doc.page(at: pageIndex) else { return nil }
        let rendered = renderPdfPageImage(page, maxSide: Self.templateLongSide)
        return persistTemplateImage(rendered, name: displayName, forPage: false)
    }

    func importPdfPages(
        path: String,
        displayName: String,
        onProgress: @escaping (Int, Int) -> Void
    ) -> [(template: IosCustomPaperTemplate, sideways: Bool)]? {
        guard let doc = PDFDocument(url: URL(fileURLWithPath: path)), doc.pageCount > 0 else { return nil }
        let total = min(doc.pageCount, Self.maxPdfPages)
        var results: [(template: IosCustomPaperTemplate, sideways: Bool)] = []
        results.reserveCapacity(total)
        for index in 0..<total {
            guard let page = doc.page(at: index) else { continue }
            let box = page.bounds(for: .cropBox)
            let rotated = abs(page.rotation) == 90 || abs(page.rotation) == 270
            let effectiveWidth = rotated ? box.height : box.width
            let effectiveHeight = rotated ? box.width : box.height
            let sideways = effectiveWidth > effectiveHeight
            let rendered = renderPdfPageImage(page, maxSide: Self.templateLongSide)
            let saved = persistTemplateImage(rendered, name: "\(displayName) · \(index + 1)", forPage: true)
            results.append((saved, sideways))
            onProgress(index + 1, total)
        }
        return results.isEmpty ? nil : results
    }

    private func renderPdfPageImage(_ page: PDFPage, maxSide: CGFloat) -> UIImage {
        let box = page.bounds(for: .cropBox)
        let rotated = abs(page.rotation) == 90 || abs(page.rotation) == 270
        let rawW = max(1.0, rotated ? box.height : box.width)
        let rawH = max(1.0, rotated ? box.width : box.height)
        let scale = maxSide / max(rawW, rawH)
        let targetSize = CGSize(width: max(1, (rawW * scale).rounded()), height: max(1, (rawH * scale).rounded()))
        let thumb = page.thumbnail(of: targetSize, for: .cropBox)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        return UIGraphicsImageRenderer(size: targetSize, format: format).image { ctx in
            Self.paperBg.setFill()
            ctx.fill(CGRect(origin: .zero, size: targetSize))
            thumb.draw(in: CGRect(origin: .zero, size: targetSize))
        }
    }

    private func persistTemplateImage(_ image: UIImage, name: String, forPage: Bool) -> IosCustomPaperTemplate {
        try? FileManager.default.createDirectory(at: rootDir, withIntermediateDirectories: true)
        let uuid = UUID().uuidString.lowercased()
        let id = "custom:\(uuid)"
        let full = normalizeImage(image, maxSide: Self.templateLongSide)
        let thumb = normalizeImage(full, maxSide: Self.thumbnailLongSide)
        if let fullData = full.pngData() {
            try? fullData.write(to: rootDir.appendingPathComponent("\(uuid).png"), options: .atomic)
        }
        if let thumbData = thumb.pngData() {
            try? thumbData.write(to: rootDir.appendingPathComponent("\(uuid).thumb.png"), options: .atomic)
        }
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let created = IosCustomPaperTemplate(id: id, name: name, createdAt: nowMs, forPage: forPage)
        lock.lock()
        var current = readIndexLocked()
        current.insert(created, at: 0)
        writeIndexLocked(current)
        lock.unlock()
        return created
    }

    private func normalizeImage(_ image: UIImage, maxSide: CGFloat) -> UIImage {
        let w = max(1.0, image.size.width)
        let h = max(1.0, image.size.height)
        let scale = min(1.0, maxSide / max(w, h))
        let target = CGSize(width: max(1.0, (w * scale).rounded()), height: max(1.0, (h * scale).rounded()))
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        return UIGraphicsImageRenderer(size: target, format: format).image { ctx in
            Self.paperBg.setFill()
            ctx.fill(CGRect(origin: .zero, size: target))
            image.draw(in: CGRect(origin: .zero, size: target))
        }
    }

    private func readIndexLocked() -> [IosCustomPaperTemplate] {
        guard let data = try? Data(contentsOf: indexURL),
              let decoded = try? JSONDecoder().decode([IosCustomPaperTemplate].self, from: data) else {
            return []
        }
        return decoded
    }

    private func writeIndexLocked(_ entries: [IosCustomPaperTemplate]) {
        guard let encoded = try? JSONEncoder().encode(entries) else { return }
        try? encoded.write(to: indexURL, options: .atomic)
    }
}
