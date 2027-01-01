import FumihaKit
import AVFoundation
import JavaScriptCore
import MediaPlayer
import PDFKit
import UIKit
import CryptoKit
import SQLite3
import XCTest
import WebKit
@testable import Fumiha

final class FumihaTests: XCTestCase {
    private var tempRoot: URL!
    private var store: BookStore!

    override func setUpWithError() throws {
        try super.setUpWithError()
        tempRoot = FileManager.default.temporaryDirectory
            .appending(path: "FumihaTests-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: tempRoot, withIntermediateDirectories: true)
        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
    }

    override func tearDownWithError() throws {
        store = nil
        if let tempRoot {
            try? FileManager.default.removeItem(at: tempRoot)
        }
        try super.tearDownWithError()
    }

    /// The old page is kept outside the circle and gone inside it, also where the touch was beside the page.
    @MainActor
    func testPageColourOpensInACircle() {
        let area = CGRect(x: -500, y: -500, width: 1400, height: 1800)
        let hole = PageColourCover.outside(CGPoint(x: 200, y: 850), radius: 100, of: area)
        XCTAssertTrue(hole.contains(CGPoint(x: 200, y: 700), using: .evenOdd))
        XCTAssertFalse(hole.contains(CGPoint(x: 200, y: 790), using: .evenOdd))
        let whole = PageColourCover.outside(CGPoint(x: 200, y: 850), radius: 400, of: area)
        XCTAssertFalse(whole.contains(CGPoint(x: 200, y: 500), using: .evenOdd))
    }

    /// A page that is laid out in another size does not keep the picture of the old one.
    @MainActor
    func testPageColourCoverGoesWhenThePageIsResized() {
        let cover = PageColourCover(picture: UIView(), frame: CGRect(x: 0, y: 0, width: 300, height: 600))
        var gone = 0
        cover.onGone = { gone += 1 }
        cover.layoutIfNeeded()
        XCTAssertEqual(gone, 0)
        cover.frame.size = CGSize(width: 600, height: 300)
        cover.layoutIfNeeded()
        XCTAssertEqual(gone, 1)
    }

    func testImportPDFStoresBookCoverAndMetadata() async throws {
        let source = try makeSamplePDF(
            named: "sample-note.pdf",
            pageCount: 3,
            title: "Kanso Notes",
            author: "Fumiha"
        )

        let imported = try await store.importPDF(from: source)

        XCTAssertEqual(imported.title, "Kanso Notes")
        XCTAssertEqual(imported.author, "Fumiha")
        XCTAssertEqual(imported.pages, 3)
        XCTAssertEqual(imported.page, 1)
        XCTAssertGreaterThan(imported.size, 0)
        XCTAssertTrue(imported.bookmarks.isEmpty)
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.pdf(imported).path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.cover(imported).path))

        let listed = try await store.books()
        XCTAssertEqual(listed, [imported])
    }

    func testFolderImportRecursesSkipsUnreadableFilesAndReusesCopies() async throws {
        let folder = tempRoot.appending(path: "Library")
        let nested = folder.appending(path: "Shelf")
        try FileManager.default.createDirectory(at: nested, withIntermediateDirectories: true)
        let source = try makeSamplePDF(named: "original.pdf", pageCount: 2, title: "Fumiha", author: nil)
        try FileManager.default.copyItem(at: source, to: nested.appending(path: "book.PDF"))
        try FileManager.default.copyItem(at: source, to: folder.appending(path: "same.pdf"))
        try Data("broken".utf8).write(to: folder.appending(path: "broken.pdf"))
        try Data("ignore".utf8).write(to: nested.appending(path: "note.bin"))
        let count = try await store.importFolder(folder)
        XCTAssertEqual(count, 1)
        try FileManager.default.removeItem(at: folder)
        let books = try await store.books()
        XCTAssertEqual(books.count, 1)
        let book = try XCTUnwrap(books.first)
        XCTAssertEqual(PDFDocument(url: store.pdf(book))?.pageCount, 2)
    }

    func testReimportingRenamedPDFPreservesPlaceAndBookmarks() async throws {
        let firstURL = try makeSamplePDF(named: "first-name.pdf", pageCount: 4, title: nil, author: nil)
        var book = try await store.importPDF(from: firstURL)
        XCTAssertEqual(book.title, "first name")

        book.page = 3
        book.bookmarks = [2, 4]
        try store.save(book)

        let renamedURL = tempRoot.appending(path: "renamed-copy.pdf")
        try FileManager.default.copyItem(at: firstURL, to: renamedURL)

        let reimported = try await store.importPDF(from: renamedURL)
        XCTAssertEqual(reimported.id, book.id)
        XCTAssertEqual(reimported.page, 3)
        XCTAssertEqual(reimported.bookmarks, [2, 4])
    }

    func testInvalidAndCorruptFilesAreRejected() async throws {
        let textURL = tempRoot.appending(path: "notes.txt")
        try Data("hello".utf8).write(to: textURL)

        do {
            _ = try await store.importPDF(from: textURL)
            XCTFail("Expected non-PDF to fail")
        } catch let error as BookError {
            XCTAssertEqual(error, .invalidPDF)
        }

        let fakePDFURL = tempRoot.appending(path: "broken.pdf")
        try Data("not really a pdf".utf8).write(to: fakePDFURL)

        do {
            _ = try await store.importPDF(from: fakePDFURL)
            XCTFail("Expected corrupt PDF to fail")
        } catch let error as BookError {
            XCTAssertEqual(error, .invalidPDF)
        }

        let validPDF = try makeSamplePDF(named: "valid.pdf", pageCount: 2, title: "Valid", author: nil)
        let imported = try await store.importPDF(from: validPDF)

        let corruptDir = store.root.appending(path: "corrupt-entry", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: corruptDir, withIntermediateDirectories: true)
        try Data("{bad json".utf8).write(to: corruptDir.appending(path: "book.json"))

        let books = try await store.books()
        XCTAssertEqual(books.map(\.id), [imported.id])
    }

    func testSaveSortOrderAndRemoveBook() async throws {
        let firstURL = try makeSamplePDF(named: "alpha.pdf", pageCount: 2, title: "Alpha", author: nil)
        let secondURL = try makeSamplePDF(named: "beta.pdf", pageCount: 2, title: "Beta", author: nil)

        var first = try await store.importPDF(from: firstURL)
        let second = try await store.importPDF(from: secondURL)

        first.lastOpened = second.lastOpened.addingTimeInterval(60)
        first.page = 2
        try store.save(first)

        let sorted = try await store.books()
        XCTAssertEqual(sorted.map(\.id), [first.id, second.id])

        try store.remove(first)
        let remaining = try await store.books()
        XCTAssertEqual(remaining.map(\.id), [second.id])
    }

    func testCatalogDatabaseSchemaV11AndCascadeDelete() async throws {
        let source = try makeSamplePDF(named: "schema.pdf", pageCount: 3, title: "Schema", author: nil)
        var book = try await store.importPDF(from: source)
        book.page = 2
        book.bookmarks = [1, 3]
        try store.save(book)

        let db = try store.database()
        XCTAssertEqual(try db.schemaVersion(), 11)

        let tables = try db.tableNames()
        let expectedTables: Set<String> = [
            "sources", "folders", "shelves", "books", "locations",
            "reading_history", "reading_positions", "reader_attachments",
            "reading_sessions", "reading_coverage",
            "study_notebooks", "study_entries", "study_pages", "book_shelves",
        ]
        XCTAssertTrue(expectedTables.isSubset(of: tables))

        try db.recordReadingSession(bookId: book.id, started: 1_000, duration: 5_000)
        XCTAssertEqual(try db.readingMillis(bookId: book.id), 5_000)

        try store.remove(book)

        XCTAssertNil(try db.readingPosition(bookId: book.id))
        XCTAssertTrue(try db.readerAttachments(bookId: book.id, kind: "bookmark").isEmpty)
        XCTAssertEqual(try db.readingMillis(bookId: book.id), 0)
    }

    // MARK: - A book on several shelves

    private func shelfNames(of id: String) throws -> [String] {
        let on = try XCTUnwrap(try store.database().book(id: id)).shelfIds
        return try store.shelves().filter { on.contains($0.id) }.map(\.name)
    }

    /// What another device makes of the cloud's file: the shelves the book stands on, or the one an older version names.
    private func rewrite(_ place: Place, shelf: String?, shelves: [String]?, names: [String]) throws {
        let state = try place.read()
        let book = try XCTUnwrap(state.library.books.first)
        try place.write(state.doCopy(
            library: LibraryBackup(shelves: names, books: [
                book.doCopy(id: book.id, key: book.key, shelf: shelf, progress: book.progress, location: book.location, opened: book.opened,
                            attachments: book.attachments, placedAt: book.placedAt, shelves: shelves),
            ], studyNotebooks: state.library.studyNotebooks, studyEntries: state.library.studyEntries, studyPages: state.library.studyPages),
            settings: state.settings, settingsAt: state.settingsAt, generation: state.generation, profile: state.profile, readingLog: state.readingLog
        ))
    }

    func testABookStandsOnSeveralShelvesAndLeavesThemOneByOne() async throws {
        let book = try await store.importPDF(from: makeSamplePDF(named: "a.pdf", pageCount: 2, title: "Alpha", author: "Ada"))
        let other = try await store.importPDF(from: makeSamplePDF(named: "b.pdf", pageCount: 3, title: "Beta", author: "Grace"))
        let sea = try store.createShelf(name: "Deniz")
        let school = try store.createShelf(name: "Okul")
        try store.setOnShelf(bookIds: [book.id], shelfId: sea.id, on: true)
        // Several books go on a shelf and leave none of theirs.
        try store.setOnShelf(bookIds: [book.id, other.id], shelfId: school.id, on: true)
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz", "Okul"])
        XCTAssertEqual(try shelfNames(of: other.id), ["Okul"])
        // Saving how far a book is read, as it was read before its shelves changed, leaves them alone.
        try store.save(book)
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz", "Okul"])
        try store.setOnShelf(bookIds: [book.id], shelfId: sea.id, on: false)
        XCTAssertEqual(try shelfNames(of: book.id), ["Okul"])
        try store.setOnShelf(bookIds: [book.id], shelfId: sea.id, on: true)
        try store.deleteShelf(id: school.id)
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz"])
        let left = try await store.books()
        XCTAssertEqual(left.count, 2)

        // A backup brings back every shelf and takes the book from none it stands on now.
        let backup = try store.database().exportBackupJSON()
        try store.deleteShelf(id: sea.id)
        let summer = try store.createShelf(name: "Yaz")
        try store.setOnShelf(bookIds: [book.id], shelfId: summer.id, on: true)
        _ = try store.restoreBackupJSON(backup)
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz", "Yaz"])
    }

    func testALibraryOfVersionTenKeepsEveryShelf() async throws {
        let on = try await store.importPDF(from: makeSamplePDF(named: "a.pdf", pageCount: 2, title: "Alpha", author: "Ada"))
        let off = try await store.importPDF(from: makeSamplePDF(named: "b.pdf", pageCount: 3, title: "Beta", author: "Grace"))
        let shelf = try store.createShelf(name: "Deniz")
        _ = try store.createShelf(name: "Boş")
        store = nil
        // The library as version ten left it: one shelf in the book's own row, and no pairs.
        var handle: OpaquePointer?
        XCTAssertEqual(sqlite3_open(tempRoot.appending(path: "Books/fumiha.db").path, &handle), SQLITE_OK)
        for step in ["DROP TABLE elsewhere_shelves", "DROP TABLE book_shelves",
                     "UPDATE books SET shelf_id = \(shelf.id) WHERE id = '\(on.id)'", "PRAGMA user_version = 10"] {
            XCTAssertEqual(sqlite3_exec(handle, step, nil, nil, nil), SQLITE_OK, step)
        }
        sqlite3_close(handle)

        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
        XCTAssertEqual(try store.database().schemaVersion(), 11)
        XCTAssertEqual(try shelfNames(of: on.id), ["Deniz"])
        XCTAssertEqual(try shelfNames(of: off.id), [])
        XCTAssertEqual(Set(try store.shelves().map(\.name)), ["Deniz", "Boş"])
        // Taken off, it stays off when the library is opened again.
        try store.setOnShelf(bookIds: [on.id], shelfId: shelf.id, on: false)
        store = nil
        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
        XCTAssertEqual(try shelfNames(of: on.id), [])
    }

    func testShelvesTravelWithASyncAndAnOlderDeviceTakesNoneAway() async throws {
        let book = try await store.importPDF(from: makeSamplePDF(named: "a.pdf", pageCount: 2, title: "Alpha", author: "Ada"))
        try store.save(book)
        for name in ["Deniz", "Okul"] {
            try store.setOnShelf(bookIds: [book.id], shelfId: try store.createShelf(name: name).id, on: true)
        }
        let place = try await Place("drive", in: tempRoot)
        try place.sync(store)
        var written = try XCTUnwrap(try place.read().library.books.first)
        XCTAssertEqual(written.shelf, "Deniz")
        XCTAssertEqual(written.shelves, ["Deniz", "Okul"])

        // An older version writes the book back with its one shelf.
        try rewrite(place, shelf: "Deniz", shelves: nil, names: ["Deniz", "Okul"])
        try place.sync(store)
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz", "Okul"])
        written = try XCTUnwrap(try place.read().library.books.first)
        XCTAssertEqual(written.shelves, ["Deniz", "Okul"])

        // Another device of this version adds one shelf, takes the book from another and removes that.
        try rewrite(place, shelf: "Okul", shelves: ["Okul", "Yaz"], names: ["Okul", "Yaz"])
        try place.sync(store)
        XCTAssertEqual(try shelfNames(of: book.id), ["Okul", "Yaz"])
        XCTAssertEqual(try store.shelves().map(\.name), ["Okul", "Yaz"])

        // A removal here wins over the shelf the older version still names.
        let school = try XCTUnwrap(try store.shelves().first { $0.name == "Okul" })
        try store.setOnShelf(bookIds: [book.id], shelfId: school.id, on: false)
        try rewrite(place, shelf: "Okul", shelves: nil, names: ["Okul", "Yaz"])
        try place.sync(store)
        XCTAssertEqual(try shelfNames(of: book.id), ["Yaz"])
        XCTAssertEqual(try place.read().library.books.first?.shelves, ["Yaz"])
    }

    func testABookOfAnotherDeviceComesWithAllItsShelves() async throws {
        let source = try makeSamplePDF(named: "Wagner.pdf", pageCount: 4, title: "Wagner", author: "Nietzsche")
        let place = try await Place("drive", in: tempRoot)
        let theirs = record(try key(of: source), title: "Wagner Bir", marks: ["a"])
        try place.write(state(books: [theirs]))
        try rewrite(place, shelf: "Deniz", shelves: ["Deniz", "Okul"], names: ["Deniz", "Okul"])
        try place.sync(store)
        // A shelf renamed here before the file comes is renamed for the book too.
        let sea = try XCTUnwrap(try store.shelves().first { $0.name == "Deniz" })
        try store.database().renameShelf(id: sea.id, name: "Mavi")
        let book = try await store.importPDF(from: source)
        XCTAssertEqual(try shelfNames(of: book.id), ["Mavi", "Okul"])
        try place.sync(store)
        XCTAssertEqual(try shelfNames(of: book.id), ["Mavi", "Okul"])
        XCTAssertEqual(try place.read().library.books.first?.shelves, ["Mavi", "Okul"])
        XCTAssertEqual(Set(try place.read().library.shelves), ["Mavi", "Okul"])
    }

    @MainActor
    func testTheListOfShelvesStaysOpenWhileABookIsTicked() async throws {
        let book = try await store.importPDF(from: makeSamplePDF(named: "a.pdf", pageCount: 2, title: "Alpha", author: "Ada"))
        let sea = try store.createShelf(name: "Deniz")
        let school = try store.createShelf(name: "Okul")
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where (controller.currentState().catalog?.shelves.count ?? 0) < 2 { try await Task.sleep(for: .milliseconds(20)) }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.reduceAction(action: "info:\(id)")
        controller.reduceAction(action: "set:sheet:shelfpick")
        controller.dispatch(action: "catalog:onShelf:\(sea.id):\(id)")
        controller.dispatch(action: "catalog:onShelf:\(school.id):\(id)")
        XCTAssertEqual(controller.currentState().s(path: "sheet", default: ""), "shelfpick")
        XCTAssertEqual(controller.currentState().catalog?.shelves.map { $0.ids.count }, [1, 1])
        XCTAssertEqual(try shelfNames(of: book.id), ["Deniz", "Okul"])
        controller.dispatch(action: "catalog:offShelf:\(sea.id):\(id)")
        XCTAssertEqual(try shelfNames(of: book.id), ["Okul"])
        controller.dispatch(action: "catalog:newShelfWith:Yaz")
        XCTAssertEqual(controller.currentState().s(path: "sheet", default: ""), "shelfpick")
        XCTAssertEqual(try shelfNames(of: book.id), ["Okul", "Yaz"])
    }

    func testShelvesFavoritesAndClearingShelfOnDelete() async throws {
        let urlA = try makeSamplePDF(named: "a.pdf", pageCount: 2, title: "Alpha", author: "Ada")
        let urlB = try makeSamplePDF(named: "b.pdf", pageCount: 2, title: "Beta", author: "Grace")
        let bookA = try await store.importPDF(from: urlA)
        let bookB = try await store.importPDF(from: urlB)

        let shelf = try store.createShelf(name: "Philosophy")
        XCTAssertEqual(try store.shelves(), [shelf])

        try store.setOnShelf(bookIds: [bookA.id], shelfId: shelf.id, on: true)
        try store.setFavorite(bookB, favorite: true)

        let listed = try await store.books()
        XCTAssertEqual(listed.first { $0.id == bookA.id }?.shelfIds, [shelf.id])
        XCTAssertEqual(listed.first { $0.id == bookB.id }?.favorite, true)

        try store.deleteShelf(id: shelf.id)
        XCTAssertTrue(try store.shelves().isEmpty)
        let afterDelete = try await store.books()
        XCTAssertEqual(afterDelete.first { $0.id == bookA.id }?.shelfIds, [])
    }

    func testLegacyBookJsonMigratesIntoSQLiteV10() async throws {
        let legacyId = String(repeating: "f", count: 64)
        let folder = store.root.appending(path: legacyId, directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)

        let pdfURL = folder.appending(path: "book.pdf")
        let generated = try makeSamplePDF(named: "legacy-source.pdf", pageCount: 5, title: "Legacy", author: nil)
        try FileManager.default.copyItem(at: generated, to: pdfURL)

        let legacyPayload: [String: Any] = [
            "id": legacyId,
            "title": "Legacy Book",
            "author": "Old Author",
            "pages": 5,
            "page": 4,
            "bookmarks": [2, 5],
            "lastOpened": 1_000_000.0,
        ]
        let jsonData = try JSONSerialization.data(withJSONObject: legacyPayload)
        let legacyJsonURL = folder.appending(path: "book.json")
        try jsonData.write(to: legacyJsonURL)

        let books = try await store.books()
        XCTAssertEqual(books.count, 1)
        XCTAssertEqual(books[0].id, legacyId)
        XCTAssertEqual(books[0].title, "Legacy Book")
        XCTAssertEqual(books[0].author, "Old Author")
        XCTAssertEqual(books[0].page, 4)
        XCTAssertEqual(books[0].bookmarks, [2, 5])
        XCTAssertFalse(FileManager.default.fileExists(atPath: legacyJsonURL.path))
    }

    func testV2BackupExportAndCrossPlatformRestore() async throws {
        let source = try makeSamplePDF(
            named: "kanso-notes.pdf",
            pageCount: 4,
            title: "Kanso Notes",
            author: "Fumiha"
        )
        let imported = try await store.importPDF(from: source)

        // Simulate a v2 backup created on Android with a different internal book ID digest,
        // matched back to the iOS book via BackupBookKey(filename, format, size, title, author).
        let androidDigest = String(repeating: "a", count: 64)
        let key = BackupBookKey(
            filename: imported.filename,
            format: .pdf,
            size: imported.size,
            title: imported.title,
            author: imported.author ?? ""
        )
        let androidBackup = LibraryBackup(
            shelves: ["Philosophy"],
            books: [
                BackupBook(
                    id: androidDigest,
                    key: key,
                    shelf: "Philosophy",
                    progress: 75,
                    location: "pdf2:3:page:fit:100:0:0:0",
                    opened: 1_765_000_000_000,
                    attachments: [
                        BackupAttachment(kind: "bookmark", slot: "2", payload: "pdf2:2:page:fit:100:0:0:0"),
                        BackupAttachment(kind: "annotation", slot: "2:1", payload: "{\"quote\":\"Quiet page\"}"),
                        BackupAttachment(kind: "ink", slot: "3", payload: "[{\"w\":2,\"c\":\"#1E1D1B\"}]"),
                    ],
                    placedAt: nil, shelves: nil
                ),
            ],
            studyNotebooks: [
                BackupStudyNotebook(
                    id: "nb-android",
                    title: "Reading Journal",
                    template: "cornell",
                    bookId: androidDigest,
                    bookKey: key,
                    updatedAt: 1_765_000_000_500,
                    cover: "cover-minimal"
                ),
            ],
            studyEntries: [
                BackupStudyEntry(
                    id: "entry-android",
                    notebookId: "nb-android",
                    kind: "quote",
                    body: "Margin thought",
                    quote: "Quiet page",
                    bookId: androidDigest,
                    bookKey: key,
                    bookTitle: imported.title,
                    page: KotlinInt(value: 2),
                    location: "pdf2:2:page:fit:100:0:0:0",
                    inkPayload: nil,
                    createdAt: 1_765_000_000_600,
                    sortOrder: 0
                ),
            ],
            studyPages: [
                BackupStudyPage(notebookId: "nb-android", page: 0, payload: "{\"items\":[],\"strokes\":[]}"),
            ]
        )

        let restoreResult = try store.restoreBackupJSON(androidBackup.toJson())
        XCTAssertEqual(restoreResult.matched, 1)
        XCTAssertEqual(restoreResult.unmatched, 0)

        let restoredBooks = try await store.books()
        let restoredBook = try XCTUnwrap(restoredBooks.first { $0.id == imported.id })
        let shelves = try store.shelves()
        XCTAssertEqual(shelves.map(\.name), ["Philosophy"])
        XCTAssertEqual(restoredBook.shelfIds, Set(shelves.map(\.id)))
        XCTAssertEqual(restoredBook.page, 3)
        XCTAssertEqual(restoredBook.progress, 75)
        XCTAssertEqual(restoredBook.bookmarks, [2])

        let db = try store.database()
        XCTAssertEqual(try db.readerAttachments(bookId: imported.id, kind: "annotation")["2:1"], "{\"quote\":\"Quiet page\"}")
        XCTAssertEqual(try db.readerAttachments(bookId: imported.id, kind: "ink")["3"], "[{\"w\":2,\"c\":\"#1E1D1B\"}]")

        let notebooks = try db.studyNotebooks()
        XCTAssertEqual(notebooks.count, 1)
        XCTAssertEqual(notebooks[0].bookId, imported.id)
        XCTAssertEqual(notebooks[0].cover, "cover-minimal")

        let entries = try db.studyEntries(notebookId: "nb-android")
        XCTAssertEqual(entries.count, 1)
        XCTAssertEqual(entries[0].bookId, imported.id)
        XCTAssertEqual(entries[0].quote, "Quiet page")

        let pages = try db.studyPages(notebookId: "nb-android")
        XCTAssertEqual(pages.count, 1)

        // Export from iOS and confirm round-trip through shared KMP parser
        let exportedJSON = try store.exportBackupJSON()
        let parsed = try LibraryBackup.companion.fromJson(raw: exportedJSON)
        XCTAssertEqual(parsed.shelves, ["Philosophy"])
        XCTAssertEqual(parsed.books.count, 1)
        XCTAssertEqual(parsed.books[0].id, CatalogDatabase.sha256Hex(imported.id))
        XCTAssertEqual(parsed.books[0].location, "pdf2:3:page:fit:100:0:0:0")
        XCTAssertEqual(parsed.studyNotebooks.count, 1)
        XCTAssertEqual(parsed.studyEntries.count, 1)
        XCTAssertEqual(parsed.studyPages.count, 1)
    }

    func testSyncTakesTheOtherDevicesPlaceMarksAndRemovals() async throws {
        let source = try makeSamplePDF(named: "sync-notes.pdf", pageCount: 4, title: "Sync Notes", author: "Fumiha")
        let imported = try await store.importPDF(from: source)
        let db = try store.database()
        try db.saveStudyNotebook(CatalogStudyNotebook(
            id: "nb-sync", title: "Defter", template: "dot", bookId: nil, updatedAt: 50, cover: "", deletedAt: 0
        ))
        let first = try store.syncState().state.library
        // A book with nothing kept for it is not in the state yet; the other device names it by its key.
        let record = BackupBook(
            id: String(repeating: "b", count: 64),
            key: BackupBookKey(filename: imported.filename, format: .pdf, size: imported.size,
                               title: imported.title, author: imported.author ?? ""),
            shelf: nil, progress: 10, location: nil, opened: 100, attachments: [], placedAt: nil, shelves: nil
        )
        // Two marks and a page, as the last sync left them.
        let base = LibraryBackup(
            shelves: first.shelves,
            books: [record.doCopy(id: record.id, key: record.key, shelf: record.shelf, progress: record.progress,
                                  location: record.location, opened: 100, attachments: [
                                    BackupAttachment(kind: "annotation", slot: "1:a", payload: "{\"v\":1,\"page\":1,\"text\":\"a\"}"),
                                    BackupAttachment(kind: "annotation", slot: "2:b", payload: "{\"v\":1,\"page\":2,\"text\":\"b\"}"),
                                  ], placedAt: nil, shelves: nil)],
            studyNotebooks: first.studyNotebooks,
            studyEntries: [],
            studyPages: [BackupStudyPage(notebookId: "nb-sync", page: 0, payload: "p0"), BackupStudyPage(notebookId: "nb-sync", page: 1, payload: "p1")]
        )
        try db.applySync(local: first, merged: base)
        let local = try store.syncState().state.library
        XCTAssertEqual(local.books[0].attachments.count, 2)
        // The other device read further, changed "b", removed "a" and page 1.
        let theirs = local.books[0]
        let remote = LibraryBackup(
            shelves: local.shelves,
            books: [theirs.doCopy(id: theirs.id, key: theirs.key, shelf: theirs.shelf, progress: 60,
                                  location: "pdf2:3:page:fit:100:0:0:0", opened: 900, attachments: [
                                    BackupAttachment(kind: "annotation", slot: "2:b", payload: "{\"v\":1,\"page\":2,\"text\":\"b2\"}"),
                                  ], placedAt: nil, shelves: nil)],
            studyNotebooks: local.studyNotebooks,
            studyEntries: [],
            studyPages: [BackupStudyPage(notebookId: "nb-sync", page: 0, payload: "p0")]
        )
        let merged = LibrarySyncKt.mergeLibraries(local: local, remote: remote, base: local, held: nil)
        try db.applySync(local: local, merged: merged)
        let after = try store.syncState().state.library
        XCTAssertEqual(after.books[0].progress?.intValue, 60)
        XCTAssertEqual(after.books[0].location, "pdf2:3:page:fit:100:0:0:0")
        XCTAssertEqual(after.books[0].attachments.map(\.payload), ["{\"v\":1,\"page\":2,\"text\":\"b2\"}"])
        XCTAssertEqual(after.studyPages.map(\.payload), ["p0"])

        // What is written here while a sync is away stays; the rest of the sync is taken.
        let before = try store.syncState().state.library
        try db.saveStudyPages(notebookId: "nb-sync", pages: [(0, "p0-pen")], updatedAt: 70)
        let other = before.books[0]
        let later = LibraryBackup(
            shelves: before.shelves,
            books: [other.doCopy(id: other.id, key: other.key, shelf: other.shelf, progress: other.progress,
                                 location: other.location, opened: other.opened, attachments: [
                                    BackupAttachment(kind: "annotation", slot: "2:b", payload: "{\"v\":1,\"page\":2,\"text\":\"b3\"}"),
                                 ], placedAt: nil, shelves: nil)],
            studyNotebooks: before.studyNotebooks,
            studyEntries: [],
            studyPages: [BackupStudyPage(notebookId: "nb-sync", page: 0, payload: "p0-other")]
        )
        try db.applySync(local: before, merged: later)
        let kept = try store.syncState().state.library
        XCTAssertEqual(kept.studyPages.map(\.payload), ["p0-pen"])
        XCTAssertEqual(kept.books[0].attachments.map(\.payload), ["{\"v\":1,\"page\":2,\"text\":\"b3\"}"])
    }

    func testNearbyFramesMatchAndroid() throws {
        let key = SymmetricKey(data: Data((0..<32).map { UInt8($0) }))
        let sealer = NearbyShare.Sealer(key: key)
        let frames = try sealer.seal(Data("Fumiha".utf8)) + sealer.seal(Data())
        // The same bytes as NearbyShareFrameTest.kt on Android.
        XCTAssertEqual(frames.map { String(format: "%02x", $0) }.joined(), "0000001648c9d8b7dd4d642c6bb0db83d4384a75a8dbd61cead300000010367ef8288831557408e102950a16e26a")
        let reader = NearbyShare.Sealer(key: key)
        XCTAssertEqual(String(decoding: try reader.open(frames.subdata(in: 4..<26)), as: UTF8.self), "Fumiha")
    }

    func testABookSealedForMultipeerOpensOnlyUnderTheCodesKey() throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("seal-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: folder) }
        let book = Data((0..<200_000).map { UInt8(truncatingIfNeeded: $0 &* 31 &+ $0 / 7) })
        let source = folder.appendingPathComponent("source.bin")
        try book.write(to: source)
        let header = try JSONSerialization.data(withJSONObject: ["name": "Sealed.epub", "size": book.count])
        let key = SymmetricKey(size: .bits256)
        let sealed = folder.appendingPathComponent("sealed")
        try NearbyShare.sealFile(source, header: header, key: key, to: sealed)
        // Nothing of the book is readable in what goes over the air.
        XCTAssertNil(try Data(contentsOf: sealed).range(of: book.prefix(64)))

        let opened = try NearbyShare.openSealedFile(sealed, key: key)
        defer { try? FileManager.default.removeItem(at: opened.file.deletingLastPathComponent()) }
        XCTAssertEqual(opened.file.lastPathComponent, "Sealed.epub")
        XCTAssertEqual(try Data(contentsOf: opened.file), book)

        // Another key, as of a device that never saw the code, opens nothing; nor does a changed byte.
        XCTAssertThrowsError(try NearbyShare.openSealedFile(sealed, key: SymmetricKey(size: .bits256)))
        var changed = try Data(contentsOf: sealed)
        changed[changed.count / 2] ^= 0x01
        let tampered = folder.appendingPathComponent("tampered")
        try changed.write(to: tampered)
        XCTAssertThrowsError(try NearbyShare.openSealedFile(tampered, key: key))
        // Cut short, it is not the book either.
        let short = folder.appendingPathComponent("short")
        try Data(contentsOf: sealed).prefix(70_000).write(to: short)
        XCTAssertThrowsError(try NearbyShare.openSealedFile(short, key: key))
    }

    func testAZipEntryCannotClaimOneSizeAndUnpackToAnother() throws {
        // One entry of 200 000 letters, deflated to a couple of hundred bytes; the first archive
        // says it is 10 bytes long, the second that it is two gigabytes.
        let lying = Data(base64Encoded: "UEsDBBQAAAAIAP11k13Rauus1AAAAAoAAAAHAAAAYmlnLnR4dO3BMQEAAADCoGzrX8oM/kABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAK8BUEsBAhQDFAAAAAgA/XWTXdFq66zUAAAACgAAAAcAAAAAAAAAAAAAAIABAAAAAGJpZy50eHRQSwUGAAAAAAEAAQA1AAAA+QAAAAAA")!
        let huge = Data(base64Encoded: "UEsDBBQAAAAIAP11k13Rauus1AAAAP///38HAAAAYmlnLnR4dO3BMQEAAADCoGzrX8oM/kABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAK8BUEsBAhQDFAAAAAgA/XWTXdFq66zUAAAA////fwcAAAAAAAAAAAAAAIABAAAAAGJpZy50eHRQSwUGAAAAAAEAAQA1AAAA+QAAAAAA")!
        for data in [lying, huge] {
            let archive = try ZipArchive(data: data)
            XCTAssertThrowsError(try archive.extractData(named: "big.txt")) { error in
                guard case ZipArchive.ZipError.entryTooLarge = error else { return XCTFail("\(error)") }
            }
        }
    }

    private func mark(_ slot: String) -> BackupAttachment {
        BackupAttachment(kind: "annotation", slot: slot, payload: "{\"v\":1,\"page\":1,\"text\":\"\(slot)\"}")
    }

    /// What another device wrote of a book: its own id, and the title as it reads it.
    private func record(_ key: BackupBookKey, title: String, id: String = "b", marks: [String], progress: Int32 = 60, opened: Int64 = 100) -> BackupBook {
        BackupBook(
            id: String(repeating: id, count: 64),
            key: BackupBookKey(filename: key.filename, format: key.format, size: key.size, title: title, author: "Başka"),
            shelf: nil, progress: KotlinInt(value: progress), location: "pdf2:3:page:fit:100:0:0:0",
            opened: KotlinLong(value: opened), attachments: marks.map(mark), placedAt: KotlinLong(value: opened), shelves: nil
        )
    }

    private func key(of url: URL) throws -> BackupBookKey {
        let size = try XCTUnwrap(FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber).int64Value
        return BackupBookKey(filename: url.lastPathComponent, format: .pdf, size: size, title: "", author: "")
    }

    private func state(books: [BackupBook], log: ReadingLog? = nil) -> SyncState {
        SyncState(library: LibraryBackup(shelves: [], books: books, studyNotebooks: [], studyEntries: [], studyPages: []),
                  settings: [:], settingsAt: 0, generation: "g", profile: nil, readingLog: log)
    }

    /// The bridge's sync with one provider, against a file that stands for it.
    private struct Place {
        let name: String
        let file: URL
        let cloud: ICloudSync

        @MainActor init(_ name: String, in root: URL) throws {
            self.name = name
            let folder = root.appending(path: "place-\(name)", directoryHint: .isDirectory)
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            file = folder.appending(path: "fumiha-sync.json")
            let defaults = UserDefaults(suiteName: "place-\(name)-\(UUID().uuidString)")!
            cloud = ICloudSync(remote: file, support: folder.appending(path: "kept", directoryHint: .isDirectory), defaults: defaults)
            cloud.enabled = true
        }

        func write(_ state: SyncState) throws { try state.toJson().write(to: file, atomically: true, encoding: .utf8) }
        func read() throws -> SyncState { try SyncState.companion.read(raw: String(contentsOf: file, encoding: .utf8)) }

        @discardableResult func sync(_ store: BookStore) throws -> Bool {
            let (local, held) = try store.syncState(place: name)
            let pending = try cloud.sync(local: local, held: held)
            try store.applySync(local: local.library, merged: pending.merged.library, log: pending.merged.readingLog, place: name)
            try cloud.accept(pending)
            return pending.brought
        }
    }

    func testABookOfAnotherDeviceWaitsForItsFileAndComesWithEverything() async throws {
        let source = try makeSamplePDF(named: "Wagner Olayı.pdf", pageCount: 4, title: "Wagner Olayı - Bir", author: "Nietzsche")
        let place = try await Place("drive", in: tempRoot)
        let theirs = record(try key(of: source), title: "Wagner Olayı Bir", marks: ["a", "b"])
        try place.write(state(books: [theirs]))
        try place.sync(store)
        let db = try store.database()
        XCTAssertTrue(try db.books().isEmpty)
        let waiting = try XCTUnwrap(db.elsewhereBooks().first)
        XCTAssertEqual(waiting.key.title, "Wagner Olayı Bir")
        XCTAssertEqual(waiting.progress?.intValue, 60)
        XCTAssertTrue(waiting.shown)
        // The reader's own backup file is of this device's books alone.
        XCTAssertTrue(try db.exportBackup().books.isEmpty)

        let imported = try await store.importPDF(from: source)
        XCTAssertEqual(imported.page, 3)
        XCTAssertEqual(imported.progress, 60)
        XCTAssertEqual(try db.readerAttachments(bookId: imported.id, kind: "annotation").count, 2)
        XCTAssertTrue(try db.elsewhereBooks().isEmpty)
        // A mark removed before the next sync is removed from the cloud, and the other stays.
        try db.deleteAnnotations(ids: ["a"], bookId: imported.id)
        try place.sync(store)
        let kept = try place.read().library.books
        XCTAssertEqual(kept.map { $0.attachments.map(\.slot) }, [["b"]])
        XCTAssertEqual(kept[0].key.title, "Wagner Olayı - Bir")
    }

    func testARemovedBookLeavesItsTimeAndTheOthersCopyAndStaysAwayHere() async throws {
        let source = try makeSamplePDF(named: "removed.pdf", pageCount: 4, title: "Removed", author: "")
        let place = try await Place("icloud", in: tempRoot)
        let book = try await store.importPDF(from: source)
        let db = try store.database()
        try db.recordReadingSession(bookId: book.id, started: 1_000, duration: 60_000)
        try db.saveReadingPosition(bookId: book.id, location: "pdf2:2:page:fit:100:0:0:0", progress: 50)
        try place.sync(store)
        // Made after the sync, and to reach the other devices all the same.
        try db.saveReaderAttachment(bookId: book.id, kind: "annotation", slot: "late", payload: mark("late").payload)
        try db.recordReadingSession(bookId: book.id, started: 100_000, duration: 5_000)
        try store.remove(book)
        XCTAssertEqual(try db.readingStatsSnapshot().totalMillis, 65_000)
        XCTAssertFalse(try XCTUnwrap(db.elsewhereBooks().first).shown)
        try place.sync(store)
        XCTAssertEqual(try place.read().library.books.flatMap { $0.attachments.map(\.slot) }, ["late"])
        XCTAssertEqual(try place.read().readingLog?.totalMillis(), 65_000)
        // Read on another device since, it is a book of that device.
        let now = Int64(Date().timeIntervalSince1970 * 1000) + 60_000
        let there = try place.read()
        try place.write(state(books: [record(there.library.books[0].key, title: "Removed", marks: ["late"], progress: 70, opened: now)]))
        try place.sync(store)
        XCTAssertTrue(try XCTUnwrap(db.elsewhereBooks().first).shown)
        // The file an older version wrote had no reading time; this device puts it back.
        XCTAssertEqual(try place.read().readingLog?.totalMillis(), 65_000)
        let again = try await store.importPDF(from: source)
        XCTAssertEqual(again.progress, 70)
        XCTAssertEqual(try db.readingStatsSnapshot().booksMillis, [again.id: 65_000])
        XCTAssertTrue(try db.elsewhereBooks().isEmpty)
    }

    func testBooksThatAreNotHerePassBetweenTheTwoClouds() async throws {
        let icloud = try await Place("icloud", in: tempRoot), drive = try await Place("drive", in: tempRoot)
        func file(_ name: String) -> BackupBookKey { BackupBookKey(filename: name, format: .pdf, size: 10, title: name, author: "") }
        try icloud.write(state(books: [record(file("i.pdf"), title: "I", id: "1", marks: ["i"])]))
        try drive.write(state(books: [record(file("d.pdf"), title: "D", id: "2", marks: ["d", "e"])]))
        try icloud.sync(store)
        XCTAssertTrue(try drive.sync(store))
        try icloud.sync(store)
        XCTAssertFalse(try drive.sync(store))
        for place in [icloud, drive] {
            XCTAssertEqual(Set(try place.read().library.books.flatMap { $0.attachments.map(\.slot) }), ["i", "d", "e"])
        }
        // A mark removed on the tablet goes from both.
        let there = try drive.read()
        try drive.write(there.doCopy(
            library: LibraryBackup(shelves: [], books: there.library.books.map { book in
                book.doCopy(id: book.id, key: book.key, shelf: nil, progress: book.progress, location: book.location, opened: book.opened,
                            attachments: book.attachments.filter { $0.slot != "d" }, placedAt: book.placedAt, shelves: nil)
            }, studyNotebooks: [], studyEntries: [], studyPages: []),
            settings: [:], settingsAt: 0, generation: there.generation, profile: nil, readingLog: nil
        ))
        try icloud.sync(store); try drive.sync(store); try icloud.sync(store)
        for place in [icloud, drive] {
            XCTAssertEqual(Set(try place.read().library.books.flatMap { $0.attachments.map(\.slot) }), ["i", "e"])
        }
    }

    func testTimeReadOnEveryDeviceIsCountedOnce() async throws {
        let source = try makeSamplePDF(named: "time.pdf", pageCount: 2, title: "Time", author: "")
        let book = try await store.importPDF(from: source)
        let db = try store.database()
        let today = Int64(Calendar.current.startOfDay(for: Date()).timeIntervalSince1970 * 1000)
        try db.recordReadingSession(bookId: book.id, started: today + 1_000, duration: 10_000)
        // On the tablet from a little later, and past midnight the night before.
        let tablet = ReadingLog.companion.of(times: [ReadTime(
            device: "tablet", book: try key(of: source).file,
            spans: [ReadSpan(start: today + 6_000, end: today + 21_000), ReadSpan(start: today - 4_000, end: today + 500)]
        )])
        let place = try await Place("drive", in: tempRoot)
        try place.write(state(books: [], log: tablet))
        for _ in 0..<3 { try place.sync(store) }
        let stats = try db.readingStatsSnapshot()
        XCTAssertEqual(stats.totalMillis, 24_500)
        XCTAssertEqual(stats.todayMillis, 20_500)
        XCTAssertEqual(stats.daysMillis[5], 4_000)
        XCTAssertEqual(stats.booksMillis, [book.id: 24_500])
        XCTAssertEqual(try db.readingDays().suffix(2), [4_000, 20_500])
        // The pace here is judged by the time read here, beside the pages seen here.
        XCTAssertEqual(try db.readingMillis(bookId: book.id), 10_000)
        XCTAssertEqual(try place.read().readingLog?.totalMillis(), 24_500)
    }

    func testALibraryFromTheVersionBeforeOpensWithEverythingInIt() async throws {
        let source = try makeSamplePDF(named: "before.pdf", pageCount: 2, title: "Before", author: "")
        let book = try await store.importPDF(from: source)
        var db: CatalogDatabase? = try store.database()
        try db?.recordReadingSession(bookId: book.id, started: 1_000, duration: 10_000)
        try db?.saveReaderAttachment(bookId: book.id, kind: "annotation", slot: "a", payload: mark("a").payload)
        let before = try XCTUnwrap(db?.exportBackup())
        db = nil
        store = nil
        let url = tempRoot.appending(path: "Books/fumiha.db")
        var handle: OpaquePointer?
        XCTAssertEqual(sqlite3_open(url.path, &handle), SQLITE_OK)
        for table in ["elsewhere_shelves", "elsewhere_attachments", "elsewhere_books", "sync_held", "reading_log", "sync_device"] {
            XCTAssertEqual(sqlite3_exec(handle, "DROP TABLE \(table)", nil, nil, nil), SQLITE_OK)
        }
        sqlite3_close(handle)

        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
        let opened = try store.database()
        XCTAssertEqual(try opened.schemaVersion(), 11)
        XCTAssertEqual(try opened.exportBackup(), before)
        let own = try opened.syncLibrary(place: "drive")
        XCTAssertNil(own.held)
        XCTAssertEqual(own.log.totalMillis(), 10_000)
        XCTAssertEqual(try opened.syncLibrary(place: "drive").log, own.log)
    }

    func testICloudSyncLeavesAnUnreadableCopyAndAgreesOnlyOnceTaken() throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("icloud-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: folder) }
        let suite = "icloud-test-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defer { defaults.removePersistentDomain(forName: suite) }
        let remote = folder.appendingPathComponent("fumiha-sync.json")
        let support = folder.appendingPathComponent("kept", isDirectory: true)
        let base = support.appendingPathComponent("icloud-base.json")
        let icloud = ICloudSync(remote: remote, support: support, defaults: defaults)
        icloud.enabled = true
        func state(_ notebooks: [String]) -> SyncState {
            SyncState(library: LibraryBackup(
                shelves: [], books: [],
                studyNotebooks: notebooks.map {
                    BackupStudyNotebook(id: $0, title: $0, template: "dot", bookId: nil, bookKey: nil, updatedAt: 10, cover: "")
                },
                studyEntries: [], studyPages: []
            ), settings: [:], settingsAt: 0, generation: "", profile: nil, readingLog: nil)
        }
        func remoteNotebooks() throws -> [String] {
            try XCTUnwrap(SyncState.companion.fromJson(raw: try String(contentsOf: remote, encoding: .utf8)))
                .library.studyNotebooks.map(\.id).sorted()
        }

        // No copy yet: one is written, but it counts as agreed only once this device has taken it.
        let first = try icloud.sync(local: state(["n"]))
        XCTAssertEqual(try remoteNotebooks(), ["n"])
        XCTAssertFalse(FileManager.default.fileExists(atPath: base.path))
        try icloud.accept(first)
        XCTAssertTrue(FileManager.default.fileExists(atPath: base.path))

        // The other device adds a notebook; this one merges and is stopped before taking it.
        let other = LibrarySyncKt.mergeSync(local: state(["m"]), remote: first.merged, base: nil, held: nil)
        try other.toJson().write(to: remote, atomically: true, encoding: .utf8)
        _ = try icloud.sync(local: state(["n"]))
        let again = try icloud.sync(local: state(["n"]))
        XCTAssertEqual(again.merged.library.studyNotebooks.map(\.id).sorted(), ["m", "n"])
        XCTAssertEqual(try remoteNotebooks(), ["m", "n"])

        // A copy that cannot be read is left exactly as it is.
        let newer = "{\"version\":99,\"settings\":{},\"library\":{}}"
        try newer.write(to: remote, atomically: true, encoding: .utf8)
        XCTAssertThrowsError(try icloud.sync(local: state(["n"])))
        XCTAssertEqual(try String(contentsOf: remote, encoding: .utf8), newer)
    }

    func testAProfilePhotoFromASyncIsWrittenAndTheRevisionBumpedOnce() throws {
        let folder = FileManager.default.temporaryDirectory
            .appending(path: "synced-profile-\(UUID().uuidString)", directoryHint: .isDirectory)
        defer { try? FileManager.default.removeItem(at: folder) }
        let photo = Data((0..<64).map { UInt8($0) })
        func profile(_ photo: Data?) -> SyncedProfile {
            SyncedProfile(
                name: "Ada", bio: "", genres: ["Şiir"], current: "", accent: "sage",
                photoHash: photo.map(profilePhotoHash) ?? "",
                photo: photo?.base64EncodedString() ?? "",
                updatedAt: 70
            )
        }
        // The photo lands as photo.jpg and the screen is told to reload it.
        let first = try XCTUnwrap(applySyncedProfilePhoto(
            profile(photo), currentName: "", currentRev: 0, directory: folder
        ))
        XCTAssertEqual(first.photo, ProfilePhotoStore.fileName)
        XCTAssertEqual(first.rev, 1)
        XCTAssertEqual(try Data(contentsOf: folder.appending(path: ProfilePhotoStore.fileName)), photo)
        // The same photo, unchanged: no second write and no reload.
        let again = try XCTUnwrap(applySyncedProfilePhoto(
            profile(photo), currentName: ProfilePhotoStore.fileName, currentRev: 1, directory: folder
        ))
        XCTAssertEqual(again.photo, ProfilePhotoStore.fileName)
        XCTAssertEqual(again.rev, 1)
        // A newer profile with no photo removes it and clears the revision.
        let removed = try XCTUnwrap(applySyncedProfilePhoto(
            profile(nil), currentName: ProfilePhotoStore.fileName, currentRev: 1, directory: folder
        ))
        XCTAssertEqual(removed.photo, "")
        XCTAssertEqual(removed.rev, 0)
        XCTAssertFalse(FileManager.default.fileExists(
            atPath: folder.appending(path: ProfilePhotoStore.fileName).path
        ))
    }

    func testNearbySessionKeyMatchesAndroid() {
        let key = SymmetricKey(data: Data((0..<32).map { UInt8($0) }))
        let salt = Data((0..<16).map { UInt8(0xa0 + $0) })
        let session = NearbyShare.sessionKey(key, salt: salt).withUnsafeBytes { Data($0) }
        // The same key as NearbyShareFrameTest.kt on Android.
        XCTAssertEqual(session.map { String(format: "%02x", $0) }.joined(), "7f6c9a8b16342577b87b38af01ed54f748698731048b303037d2bf1773287977")
    }

    func testNearbySendAndReceiveOnThisDevice() async throws {
        let source = FileManager.default.temporaryDirectory.appendingPathComponent("nearby-source.epub")
        let body = Data((0..<200_000).map { UInt8($0 % 251) })
        try body.write(to: source)
        let sender = NearbyShare.Sender(fileURL: source, header: ["name": "kitap.epub", "size": body.count, "format": "EPUB"]) {}
        let link: String? = await withCheckedContinuation { continuation in sender.start { continuation.resume(returning: $0) } }
        defer { sender.stop() }
        guard let link, let parsed = NearbyShare.Link(url: URL(string: link)!) else {
            throw XCTSkip("No Wi-Fi address on this machine")
        }
        let received = try await NearbyShare.receive(parsed)
        XCTAssertEqual(received.header["name"] as? String, "kitap.epub")
        XCTAssertEqual(try Data(contentsOf: received.file), body)
    }

    func testNearbyLinkCarriesTheSendersName() throws {
        let key = SymmetricKey(size: .bits256)
        let named = NearbyShare.link(host: "192.168.1.20", port: 4100, key: key, service: "Fumiha-0a0b0c", device: "Deniz’in iPhone’u & co=1")
        let parsed = try XCTUnwrap(NearbyShare.Link(url: try XCTUnwrap(URL(string: named))))
        XCTAssertEqual(parsed.device, "Deniz’in iPhone’u & co=1")
        XCTAssertEqual(parsed.host, "192.168.1.20")
        XCTAssertEqual(parsed.service, "Fumiha-0a0b0c")
        XCTAssertTrue(parsed.multipeer)
        // A link from a build that names no device still reads, with no name.
        let plain = NearbyShare.link(host: "192.168.1.20", port: 4100, key: key, service: "Fumiha-0a0b0c")
        XCTAssertFalse(plain.contains("&d="))
        XCTAssertEqual(try XCTUnwrap(NearbyShare.Link(url: try XCTUnwrap(URL(string: plain)))).device, "")
    }

    func testSpokenSentenceIsWashedBehindItsWords() {
        // A light ground on a light page, and the same amber kept dark where the words are light.
        XCTAssertEqual(SpokenMarkKt.spokenWashHex(night: false), "#FFF1C98C")
        XCTAssertEqual(SpokenMarkKt.spokenWashHex(night: true), "#4A3D1F8C")
    }

    func testNotebookLeavesTheBinAfterItsDays() {
        let day: Int64 = 86_400_000
        let now: Int64 = 1_800_000_000_000
        let days = Int64(LibraryModelsKt.NOTEBOOK_BIN_DAYS)
        XCTAssertFalse(NotebookBin.isOver(deletedAt: 0, now: now))
        XCTAssertFalse(NotebookBin.isOver(deletedAt: now - (days - 1) * day, now: now))
        XCTAssertTrue(NotebookBin.isOver(deletedAt: now - (days + 1) * day, now: now))
        let binned = [days - 1, days + 1].map { age in
            CatalogStudyNotebook(id: "\(age)", title: "", template: "dot", bookId: nil, updatedAt: 0, cover: "", deletedAt: now - age * day)
        }
        XCTAssertEqual(NotebookBin.kept(binned, now: now).map(\.id), ["\(days - 1)"])
    }

    func testSmallPdfTypeIsToldByThePageFittedToTheScreen() {
        func page(lineHeight: Float) -> IosPdfTextLayoutSnapshot {
            IosPdfTextLayoutSnapshot(pageWidth: 600, pageHeight: 800, lines: (0..<12).map { row in
                let top = Float(40 + row * 40)
                return IosPdfTextLineSnapshot(bounds: IosPdfTextBox(left: 60, top: top, right: 540, bottom: top + lineHeight), words: [], text: "")
            })
        }
        let phone = CGSize(width: 390, height: 844)
        XCTAssertTrue(PdfSmallType.isSmall(page(lineHeight: 12), in: phone))
        XCTAssertFalse(PdfSmallType.isSmall(page(lineHeight: 30), in: phone))
        XCTAssertFalse(PdfSmallType.isSmall(page(lineHeight: 12), in: .zero))
    }

    func testMalformedBackupJsonThrowsWithoutCrashing() {
        XCTAssertThrowsError(try store.restoreBackupJSON("{"))
        XCTAssertThrowsError(try store.restoreBackupJSON("{\"version\":99,\"shelves\":[],\"books\":[]}"))
    }

    func testPencilPreferencesMapToPenActions() {
        // The same numbers the Pencil delegate reads from UIPencilInteraction.preferredTapAction.
        let preferences: [(UIPencilPreferredAction, String)] = [
            (.ignore, "ignore"),
            (.switchEraser, "switchEraser"),
            (.switchPrevious, "switchPrevious"),
            (.showColorPalette, "showColorPalette"),
            (.showInkAttributes, "showInkAttributes"),
        ]
        for (preference, expected) in preferences {
            XCTAssertEqual(
                PencilRulesKt.pencilActionForPreference(preference: Int32(preference.rawValue)),
                expected,
                "\(preference) should map to \(expected)"
            )
        }
        if #available(iOS 17.5, *) {
            XCTAssertEqual(
                PencilRulesKt.pencilActionForPreference(preference: Int32(UIPencilPreferredAction.showContextualPalette.rawValue)),
                "showContextualPalette"
            )
            // The system runs this shortcut itself; the app leaves it alone.
            XCTAssertEqual(
                PencilRulesKt.pencilActionForPreference(preference: Int32(UIPencilPreferredAction.runSystemShortcut.rawValue)),
                "ignore"
            )
        }

        XCTAssertEqual(
            PencilRulesKt.pencilToolForAction(action: "switchEraser", currentTool: "calligraphy", previousTool: ""),
            "eraser"
        )
        XCTAssertEqual(
            PencilRulesKt.pencilToolForAction(action: "switchEraser", currentTool: "eraser", previousTool: "calligraphy"),
            "calligraphy"
        )
        XCTAssertEqual(
            PencilRulesKt.pencilToolForAction(action: "switchPrevious", currentTool: "pen", previousTool: "eraser"),
            "eraser"
        )
        XCTAssertNil(
            PencilRulesKt.pencilToolForAction(action: "showColorPalette", currentTool: "pen", previousTool: "eraser")
        )
    }

    func testFumihaKitFormatDetection() {
        XCTAssertEqual(BookFormat.companion.detect(name: "book.pdf", mime: ""), .pdf)
        XCTAssertEqual(BookFormat.companion.detect(name: "book.epub", mime: ""), .epub)
        XCTAssertEqual(BookFormat.companion.detect(name: "comic.cbz", mime: ""), .cbz)
        XCTAssertEqual(BookFormat.companion.detect(name: "comic.cbr", mime: ""), .cbr)
        XCTAssertEqual(BookFormat.companion.detect(name: "plain.txt", mime: ""), .txt)
        XCTAssertEqual(BookFormat.companion.detect(name: "story.fb2", mime: ""), .fb2)
        XCTAssertEqual(BookFormat.companion.detect(name: "story.fb2.zip", mime: ""), .fb2)
        XCTAssertEqual(BookFormat.companion.detect(name: "novel.mobi", mime: ""), .mobi)
        XCTAssertEqual(BookFormat.companion.detect(name: "scan.djvu", mime: ""), .djvu)
    }

    func testFumihaKitTouchZones() {
        let rightHand = TouchZonesKt.touchZonePreset(preset: "classic", leftHand: false, custom: [])
        let leftIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.1, yFraction: 0.5))
        let centerIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.5, yFraction: 0.5))
        let rightIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.9, yFraction: 0.5))

        XCTAssertEqual(rightHand[leftIndex], "prev")
        XCTAssertEqual(rightHand[centerIndex], "menu")
        XCTAssertEqual(rightHand[rightIndex], "next")

        let leftHand = TouchZonesKt.touchZonePreset(preset: "classic", leftHand: true, custom: [])
        XCTAssertEqual(leftHand[leftIndex], "next")
        XCTAssertEqual(leftHand[centerIndex], "menu")
        XCTAssertEqual(leftHand[rightIndex], "prev")
    }

    func testFumihaKitInkSampleRoundTrip() {
        let samples = [
            InkSample(x: 120, y: 240, pressure: KotlinFloat(value: 0.5), tiltX: KotlinInt(value: 10), tiltY: KotlinInt(value: -15), roll: nil),
            InkSample(x: 140, y: 260, pressure: KotlinFloat(value: 0.75), tiltX: nil, tiltY: nil, roll: nil),
        ]

        let encoded = InkSamplesKt.encodeInkSamples(points: samples)
        let decoded = InkSamplesKt.parseInkSamples(encoded: encoded)

        XCTAssertEqual(decoded.count, 2)
        XCTAssertEqual(decoded[0].x, 120, accuracy: 0.5)
        XCTAssertEqual(decoded[0].y, 240, accuracy: 0.5)
        XCTAssertEqual(decoded[0].pressure?.floatValue ?? 0, 0.5, accuracy: 0.01)
        XCTAssertEqual(decoded[0].tiltX?.intValue, 10)
        XCTAssertEqual(decoded[0].tiltY?.intValue, -15)
        XCTAssertEqual(decoded[1].x, 140, accuracy: 0.5)
        XCTAssertNil(decoded[1].tiltX)
    }

    func testFumihaKitLibraryModels() {
        XCTAssertEqual(
            LibraryModelsKt.resolveBookTitle(title: "untitled", filename: "Design_Patterns-Paper.pdf"),
            "Design Patterns Paper"
        )
        XCTAssertEqual(
            LibraryModelsKt.titleFromFilename(filename: "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf"),
            "Her Şey Ne Anlama Geliyor"
        )
        XCTAssertEqual(LibraryModelsKt.cleanMetadataText(text: "Aþkýn Metafiziði"), "Aşkın Metafiziği")

        let sharedBooks = [
            FumihaKit.Book(
                id: "1",
                filename: "kanso.pdf",
                format: .pdf,
                title: "Kanso",
                author: "Suleyman",
                pages: KotlinInt(value: 10),
                size: 1200,
                modified: 1,
                added: 1,
                opened: nil,
                favorite: false,
                progress: nil,
                shelfIds: [],
                locations: [],
                series: "Notes",
                seriesIndex: 1,
                tags: ["e-ink"],
                position: nil
            ),
            FumihaKit.Book(
                id: "2",
                filename: "alpha.epub",
                format: .epub,
                title: "Alpha",
                author: "Ada",
                pages: nil,
                size: 500,
                modified: 2,
                added: 2,
                opened: nil,
                favorite: false,
                progress: nil,
                shelfIds: [],
                locations: [],
                series: "",
                seriesIndex: 0,
                tags: [],
                position: nil
            ),
        ]
        let filtered = LibraryModelsKt.matching(sharedBooks, query: "e-ink", format: .pdf, order: .title)
        XCTAssertEqual(filtered.map(\.id), ["1"])

        let sorted = LibraryModelsKt.matching(sharedBooks, query: "", format: nil, order: .title)
        XCTAssertEqual(sorted.map(\.id), ["2", "1"])
    }

    func testPDFTextReusesEmbeddedTextAndManualOCR() async throws {
        let url = try makeSamplePDF(named: "source.pdf", pageCount: 2, title: nil, author: nil)
        let source = PDFTextSource(url: url)
        let words = try await source.read(2)
        XCTAssertEqual(words.text, "Page 2")
        XCTAssertFalse(words.recognized)
        let result = try await source.scan(2, mode: "AUTO", division: 50, force: false)
        XCTAssertEqual(result, .cached)
        let coverage = try await source.coverage()
        XCTAssertEqual(coverage, [])
    }

    func testScanAndReopenImageOnlyPDF() async throws {
        let bounds = CGRect(x: 0, y: 0, width: 800, height: 480)
        let image = UIGraphicsImageRenderer(bounds: bounds).image { context in
            UIColor.white.setFill()
            context.fill(bounds)
            for (n, word) in ["Library", "Reading"].enumerated() {
                (word as NSString).draw(at: CGPoint(x: 40 + n * 400, y: 100),
                                        withAttributes: [.font: UIFont.systemFont(ofSize: 64)])
            }
        }
        let url = tempRoot.appending(path: "scan.pdf")
        try UIGraphicsPDFRenderer(bounds: bounds).writePDF(to: url) { context in
            context.beginPage()
            image.draw(in: bounds)
        }
        let source = PDFTextSource(url: url)
        let before = try await source.read(1, recognizeIfNeeded: false)
        XCTAssertTrue(before.text.isEmpty)
        let result = try await source.scan(1, mode: "SPREAD", division: 50, force: true)
        XCTAssertEqual(result, .recognized)
        let reopened = PDFTextSource(url: url)
        let words = try await reopened.read(1, recognizeIfNeeded: false)
        XCTAssertTrue(words.recognized)
        XCTAssertTrue(words.text.lowercased().contains("library"))
        XCTAssertTrue(words.text.lowercased().contains("reading"))
        XCTAssertLessThan(try XCTUnwrap(words.lines.first?.box.midX), 0.5)
        XCTAssertGreaterThan(try XCTUnwrap(words.lines.last?.box.midX), 0.5)
        let coverage = try await reopened.coverage()
        XCTAssertEqual(coverage, [1])
    }

    @MainActor
    func testVisionSelectsWordsAndSavesNotesOnScannedPDF() async throws {
        let rect = CGRect(x: 0, y: 0, width: 540, height: 720)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let bitmap = UIGraphicsImageRenderer(bounds: rect, format: format).image { context in
            UIColor.white.setFill()
            context.fill(rect)
            ("Library Reading" as NSString).draw(at: CGPoint(x: 45, y: 130),
                                                 withAttributes: [.font: UIFont.systemFont(ofSize: 55)])
        }
        let file = tempRoot.appending(path: "words.pdf")
        try UIGraphicsPDFRenderer(bounds: rect).writePDF(to: file) { context in
            context.beginPage()
            bitmap.draw(in: rect)
        }
        try await withPDFHost(file: file) { controller, host in
            let pdf = host.pdfView
            let page = try XCTUnwrap(pdf.currentPage)
            XCTAssertTrue((page.string ?? "").isEmpty)
            let scale = host.traitCollection.displayScale
            let at = pdf.convert(CGPoint(x: 330, y: 557), from: page)
            controller.dispatch(action: "reader:select:\(at.x * scale):\(at.y * scale)")
            for _ in 0..<300 where controller.currentState().s(path: "r.tool.mode", default: "") != "selection" {
                try await Task.sleep(for: .milliseconds(50))
            }
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: "").lowercased(), "reading")
            controller.dispatch(action: "saveMark:Vision")
            let mark = try XCTUnwrap(page.annotations.first)
            XCTAssertTrue(mark.bounds.contains(CGPoint(x: 330, y: 557)))
            XCTAssertGreaterThan(mark.bounds.minX, 200)
            let left = pdf.convert(CGPoint(x: 110, y: 557), from: page)
            controller.dispatch(action: "reader:select:\(at.x * scale):\(at.y * scale):\(left.x * scale):\(left.y * scale)")
            for _ in 0..<100 where controller.currentState().s(path: "r.tool.mode", default: "") != "selection" {
                try await Task.sleep(for: .milliseconds(25))
            }
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: "").lowercased(), "library reading")
        }
    }

    func testLegacyOCRLineSelectionUsesRotatedCropBox() throws {
        let file = try makeSamplePDF(named: "legacy.pdf", pageCount: 1, title: nil, author: nil)
        let doc = try XCTUnwrap(PDFDocument(url: file))
        let page = try XCTUnwrap(doc.page(at: 0))
        page.rotation = 90
        page.setBounds(CGRect(x: 10, y: 20, width: 280, height: 380), for: .cropBox)
        let json = #"{"text":"📖\nEski kayıt","recognized":true,"lines":[{"text":"📖","box":[[0.1,0.8],[0.4,0.1]]},{"text":"Eski kayıt","box":[[0.1,0.5],[0.6,0.1]]}]}"#
        let words = try JSONDecoder().decode(PageWords.self, from: Data(json.utf8))
        let center = CGPoint(x: 152, y: 154).applying(page.transform(for: .cropBox).inverted())
        let target = try XCTUnwrap(words.selection(on: page, number: 1, start: center, end: nil))
        XCTAssertEqual(target.text, "Eski kayıt")
        XCTAssertEqual(target.offset, 3)
        XCTAssertEqual(target.bounds.first?.width ?? 0, 28, accuracy: 0.01)
        XCTAssertNil(words.selection(on: page, number: 1, start: .zero, end: nil))
    }

    @MainActor
    func testDeviceVoicePrefersInstalledQualityInTheBooksLanguage() {
        typealias Voice = BookSpeaker.VoiceOption
        let base = Voice(id: "default", language: "tr-TR", quality: .default)
        let other = Voice(id: "english", language: "en-US", quality: .premium)
        let enhanced = Voice(id: "enhanced", language: "tr-TR", quality: .enhanced)
        let premium = Voice(id: "premium", language: "tr-TR", quality: .premium)
        XCTAssertEqual(BookSpeaker.preferredVoice(for: "tr", among: [base, other, enhanced, premium]), "premium")
        XCTAssertEqual(BookSpeaker.preferredVoice(for: "tr-TR", among: [base, other, enhanced]), "enhanced")
        let siriTr = Voice(id: "com.apple.ttsbundle.gryphon-neural_Elif_tr-TR_premium", language: "tr-TR", quality: .enhanced)
        let siriEn = Voice(id: "com.apple.ttsbundle.gryphon-neural_Nora_en-US_premium", language: "en-US", quality: .enhanced)
        XCTAssertEqual(BookSpeaker.preferredVoice(for: "tr", among: [base, enhanced, siriTr]), siriTr.id)
        XCTAssertEqual(BookSpeaker.preferredVoice(for: "en-US", among: [siriEn, base]), siriEn.id)
        XCTAssertNil(BookSpeaker.preferredVoice(for: "tr", among: [base, other]))
        XCTAssertNil(BookSpeaker.preferredVoice(for: "ja-JP", among: []))
    }

    func testPDFSpeechKeepsWrappedLinesInOneSentenceWithOriginalOffsets() {
        let text = "Sabahın ilk vapuru\niskeleden ayrıldı. 📚 Martılar bir\r\nsüre peşinden geldi."
        let ranges = BookSpeaker.sentences(in: text, joinWrappedLines: true)
        XCTAssertEqual(ranges.map { (text as NSString).substring(with: $0) },
                       ["Sabahın ilk vapuru\niskeleden ayrıldı.", "📚 Martılar bir\r\nsüre peşinden geldi."])
    }

    func testBookSpeakerCleansHyphensAndValidatesIntelligenceRewrites() {
        XCTAssertEqual(BookSpeaker.cleanSpokenSentence("Vapur iske-\nleden ayrıldı.\nMartılar geldi.Gökyüzü açıldı."),
                       "Vapur iskeleden ayrıldı. Martılar geldi. Gökyüzü açıldı.")
        XCTAssertTrue(BookSpeaker.isValidSpokenRewrite("Vapur iskeleden ayrıldı.", original: "Vapur iskeleden ayrıldı."))
        XCTAssertFalse(BookSpeaker.isValidSpokenRewrite("", original: "Kısa cümle."))
        XCTAssertFalse(BookSpeaker.isValidSpokenRewrite(String(repeating: "uzun ", count: 40), original: "Kısa cümle."))
    }

    @MainActor
    func testAppleIntelligenceSpeechPreparerTracksExactPageRangesAndFallsBack() async throws {
        let suiteName = "fumiha.test.tts.ai.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let pdfURL = tempRoot.appending(path: "speech-ai.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 550)).writePDF(to: pdfURL) { ctx in
            ctx.beginPage()
            ("Birinci cümle burada. İkinci cümle burada. Üçüncü cümle burada." as NSString)
                .draw(in: CGRect(x: 24, y: 40, width: 272, height: 400),
                      withAttributes: [.font: UIFont.systemFont(ofSize: 15)])
        }
        let source = PDFTextSource(url: pdfURL)

        final class Box: @unchecked Sendable {
            private let lock = NSLock()
            private var items: [String] = []
            func append(_ s: String) { lock.lock(); items.append(s); lock.unlock() }
            func snapshot() -> [String] { lock.lock(); defer { lock.unlock() }; return items }
        }
        let preparedInputs = Box()
        let aiSpeaker = BookSpeaker(defaults: testDefaults) { cleaned, _ in
            preparedInputs.append(cleaned)
            return "\(cleaned) (hazır)"
        }
        var focusedRanges: [NSRange] = []
        aiSpeaker.focus = { _, _, range in
            if let range { focusedRanges.append(range) }
        }
        aiSpeaker.start(source: source, page: 1, pages: 1, title: "Sesli Test")
        for _ in 0..<80 where focusedRanges.isEmpty || preparedInputs.snapshot().isEmpty {
            try await Task.sleep(for: .milliseconds(25))
        }
        XCTAssertFalse(focusedRanges.isEmpty)
        XCTAssertFalse(preparedInputs.snapshot().isEmpty)
        // The first sentence is spoken plain; a reworded one is kept for a sentence further on.
        XCTAssertFalse(try XCTUnwrap(preparedInputs.snapshot().first).contains("Birinci"))
        aiSpeaker.stop()

        // Unavailable / nil Apple Intelligence falls back cleanly to standard sentence-by-sentence mode.
        let fallbackSpeaker = BookSpeaker(defaults: testDefaults) { _, _ in nil }
        var fallbackFocused: [NSRange] = []
        fallbackSpeaker.focus = { _, _, range in
            if let range { fallbackFocused.append(range) }
        }
        fallbackSpeaker.start(source: source, page: 1, pages: 1, title: "Sesli Test")
        for _ in 0..<80 where fallbackFocused.isEmpty {
            try await Task.sleep(for: .milliseconds(25))
        }
        XCTAssertFalse(fallbackFocused.isEmpty)
        fallbackSpeaker.stop()
    }

    func testSpeechSegmentsUsePDFKitOffsets() {
        let text = "Fumiha 📖. Yeni bir sayfa açıldı!\n次のページです。"
        let ranges = BookSpeaker.sentences(in: text)
        XCTAssertEqual(ranges.count, 3)
        XCTAssertEqual(ranges.map { (text as NSString).substring(with: $0) },
                       ["Fumiha 📖.", "Yeni bir sayfa açıldı!", "次のページです。"])
        XCTAssertTrue(BookSpeaker.sentences(in: "   \n").isEmpty)
    }

    @MainActor
    func testReadFromSelectionChoosesRepeatedTextAndContinuesAtNextSentence() async throws {
        let body = "Start reading here. 📚 Then start reading again. Finally, the end."
        let source = StaticBookTextSource { _ in body }
        let offset = (body as NSString).range(of: "reading", options: .backwards).location
        let anchor = BookSpeaker.StartPosition(quote: "reading", offset: offset + 1)
        let speaker = BookSpeaker()
        defer { speaker.stop() }
        var heard: [String] = []
        speaker.focus = { _, words, range in
            if let range { heard.append((words.text as NSString).substring(with: range)) }
        }
        speaker.start(source: source, page: 1, pages: 1, title: "Selected", from: anchor)
        speaker.togglePause()
        for _ in 0..<100 where speaker.waiting { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertTrue(speaker.paused)
        XCTAssertEqual(heard, ["reading again."])
        speaker.skip(1)
        XCTAssertEqual(heard.last, "Finally, the end.")
        XCTAssertNil(BookSpeaker.StartPosition(quote: "unknown", offset: nil).location(in: body))
    }

    @MainActor
    func testReadFromSelectionUsesTheSharedMenuAndClearsFocusWhenStopped() async throws {
        let file = try makeSamplePDF(named: "narrate.pdf", pageCount: 2, title: nil, author: nil)
        try await withPDFHost(file: file) { controller, host in
            let page = try XCTUnwrap(host.pdfView.currentPage)
            let word = try XCTUnwrap(page.selection(for: NSRange(location: 5, length: 1)))
            let box = word.bounds(for: page)
            controller.dispatch(action: "reader:cropRect:0.05:0.04:0.60:0.50")
            let projection = try XCTUnwrap(controller.currentState().value(path: "r.inkProjection") as? InkProjection)
            let x = CGFloat(projection.left) + CGFloat(projection.width) * box.midX / 300
            let y = CGFloat(projection.top) + CGFloat(projection.height) * (1 - box.midY / 420)
            controller.dispatch(action: "reader:select:\(x):\(y)")
            XCTAssertTrue(controller.currentState().b(path: "r.ttsHere", default: false))
            controller.dispatch(action: "ttsHere")
            controller.dispatch(action: "ttsPause")
            for _ in 0..<100 where controller.currentState().b(path: "r.ttsWaiting", default: true) {
                try await Task.sleep(for: .milliseconds(20))
            }
            XCTAssertEqual(controller.currentState().s(path: "r.tool.mode", default: ""), "")
            XCTAssertTrue(controller.currentState().b(path: "r.ttsPaused", default: false))
            let scroll = try XCTUnwrap(host.subviews.compactMap { $0 as? UIScrollView }.first { !$0.isHidden })
            let image = try XCTUnwrap(scroll.subviews.compactMap { $0 as? UIImageView }.first { $0.image != nil })
            let focus = try XCTUnwrap(image.layer.sublayers?.compactMap { $0 as? CAShapeLayer }.first)
            let target = try XCTUnwrap(host.pdfLayout?.placements.first)
            let rect = try XCTUnwrap(focus.path).boundingBoxOfPath
            XCTAssertEqual(rect.midX, box.applying(target.pageToImage).midX, accuracy: 1)
            controller.dispatch(action: "tts")
            XCTAssertNil(focus.superlayer)
            XCTAssertFalse(controller.currentState().b(path: "r.tts", default: true))
            XCTAssertTrue(page.annotations.isEmpty)
        }
    }

    @MainActor
    func testPausedSpeechMovesBetweenPagesAndCancels() async throws {
        let url = try makeSamplePDF(named: "speech.pdf", pageCount: 2, title: nil, author: nil)
        let speaker = BookSpeaker()
        let first = expectation(description: "First sentence")
        let second = expectation(description: "Next page")
        speaker.focus = { page, words, range in
            guard range != nil else { return }
            XCTAssertEqual(words.text, "Page \(page)")
            if page == 1 { first.fulfill() } else { second.fulfill() }
        }
        speaker.start(source: PDFTextSource(url: url), page: 1, pages: 2, title: "Book")
        speaker.togglePause()
        await fulfillment(of: [first], timeout: 10)
        XCTAssertTrue(speaker.paused)
        speaker.skip(1)
        await fulfillment(of: [second], timeout: 10)
        speaker.setSleep(15)
        XCTAssertEqual(speaker.sleepMinutes, 15)
        speaker.stop()
        XCTAssertFalse(speaker.active)
        XCTAssertFalse(speaker.paused)
        XCTAssertEqual(speaker.sleepMinutes, 0)
    }

    @MainActor
    func testBookmarksSyncedWhileTheBookIsOpenStay() async throws {
        let url = try makeSamplePDF(named: "sync-marks.pdf", pageCount: 5, title: nil, author: nil)
        let book = try await store.importPDF(from: url)
        let db = try store.database()
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        controller.dispatch(action: "open:\(try XCTUnwrap(controller.currentState().books.first).id)")
        func shown() -> [Int] { controller.currentState().ints(path: "r.bms").map(\.intValue) }
        func kept() throws -> [String] { try db.readerAttachments(bookId: book.id, kind: "bookmark").keys.sorted() }
        /// What a sync writes, with the reader not told of it yet.
        func bring(_ page: Int, _ here: Bool) throws {
            try db.saveReaderAttachment(bookId: book.id, kind: "bookmark", slot: "\(page)",
                                        payload: here ? "pdf2:\(page):page:fit:100:0:0:0" : nil)
        }
        func refresh(until pages: [Int]) async throws {
            bridge.refreshCatalog()
            for _ in 0..<100 where shown() != pages { try await Task.sleep(for: .milliseconds(20)) }
            XCTAssertEqual(shown(), pages)
        }
        controller.dispatch(action: "bm")
        XCTAssertEqual(try kept(), ["1"])

        // Turning a page before the shelf is read again takes nothing away.
        try bring(4, true)
        controller.dispatch(action: "turn:1")
        XCTAssertEqual(try kept(), ["1", "4"])
        try await refresh(until: [1, 4])
        // One put here since is kept beside it.
        controller.dispatch(action: "bm")
        XCTAssertEqual(try kept(), ["1", "2", "4"])

        // One removed on the other device does not come back either.
        try bring(1, false)
        controller.dispatch(action: "turn:1")
        XCTAssertEqual(try kept(), ["2", "4"])
        try await refresh(until: [2, 4])
        controller.dispatch(action: "bmdel:4")
        XCTAssertEqual(try kept(), ["2"])
        controller.dispatch(action: "removedRestore")
        XCTAssertEqual(try kept(), ["2", "4"])
    }

    @MainActor
    func testReaderKeepsPencilInkAndBookmarksOnTheirPages() async throws {
        let url = try makeSamplePDF(named: "ink.pdf", pageCount: 2, title: nil, author: nil)
        let book = try await store.importPDF(from: url)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        XCTAssertTrue(controller.currentState().b(path: "r.ttsSupported", default: false))
        controller.dispatch(action: "bm")
        controller.dispatch(action: "reader:tap:100:30:5")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
        let points = "23,97,752,21,-5 75,234,932,45,6"
        controller.dispatch(action: "ink:5:#1E1D1B:\(points):pencil:4.0:")
        XCTAssertTrue(controller.currentState().canUndoInk(split: false))
        controller.dispatch(action: "eraseInkBatch:page:0")
        XCTAssertTrue(controller.currentState().ink(split: false).isEmpty)
        controller.dispatch(action: "undo:page")
        controller.dispatch(action: "turn:-1")
        XCTAssertTrue(controller.currentState().ink(split: false).isEmpty)
        controller.dispatch(action: "open:\(id)")
        XCTAssertEqual(controller.currentState().ints(path: "r.bms").map(\.intValue), [1])
        controller.dispatch(action: "turn:1")
        let stroke = try XCTUnwrap(controller.currentState().ink(split: false).first)
        XCTAssertEqual(stroke.pts, points)
        XCTAssertEqual(stroke.kind, "pencil")
        XCTAssertEqual(stroke.w, 5)
        XCTAssertEqual(stroke.pageWidth, 4)
        XCTAssertTrue(try store.exportBackupJSON().contains(points))
        controller.dispatch(action: "clearink:page")
        XCTAssertTrue(try store.database().readerAttachments(bookId: book.id, kind: "ink").isEmpty)
    }

    /// The page of an open PDF with a stroke inside the loop of [keepLasso] and one outside it.
    @MainActor
    private func openPageToLasso(named name: String) async throws -> (FumihaIosBridge, Int32, () throws -> [String]) {
        let book = try await store.importPDF(from: makeSamplePDF(named: name, pageCount: 2, title: nil, author: nil))
        let bridge = FumihaIosBridge(store: store)
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty { try await Task.sleep(for: .milliseconds(20)) }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        controller.dispatch(action: "penTool:pen")
        controller.dispatch(action: "ink:3:#1E1D1B:120,150 280,150:pen:4.0:")
        controller.dispatch(action: "ink:3:#1E1D1B:120,600 280,600:pen:4.0:")
        controller.dispatch(action: "penTool:lasso")
        let store = self.store!
        return (bridge, id, {
            // What the store holds, not what the page shows.
            let kept = try store.database().readerAttachments(bookId: book.id, kind: "ink")
            return kept.values.flatMap { $0.components(separatedBy: "\"pts\"").dropFirst() }.map { String($0.prefix(24)) }
        })
    }

    @MainActor
    private func keepLasso(_ controller: FumihaIosController) {
        controller.dispatch(action: "lassoKeep:100,100 300,100 300,200 100,200")
    }

    @MainActor
    func testACopyOfWhatALassoHoldsIsSavedOnce() async throws {
        let (bridge, id, saved) = try await openPageToLasso(named: "kopya.pdf")
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        keepLasso(controller)
        XCTAssertEqual(controller.currentState().lassoLoop().count, 4)
        let copy = try XCTUnwrap(InkLassoKt.lassoCopyAction(caught: controller.currentState().lassoCaught(textHangs: true)))
        controller.dispatch(action: copy)
        controller.dispatch(action: "lassoDrop")
        XCTAssertNil(controller.currentState().value(path: "r.lasso"))
        XCTAssertEqual(controller.currentState().ink(split: false).count, 3)
        XCTAssertEqual(try saved().count, 3, "the two strokes and one copy are in the store")

        // The page is turned and the book opened again: neither writes it once more.
        controller.dispatch(action: "turn:1")
        controller.dispatch(action: "turn:-1")
        controller.dispatch(action: "open:\(id)")
        XCTAssertEqual(controller.currentState().ink(split: false).map(\.pts).prefix(2), ["120,150 280,150", "120,600 280,600"])
        XCTAssertEqual(controller.currentState().ink(split: false).count, 3)
        XCTAssertEqual(try saved().count, 3)
    }

    @MainActor
    func testADeleteOfWhatALassoHoldsIsUndoneWithEveryStroke() async throws {
        let (bridge, _, saved) = try await openPageToLasso(named: "geri.pdf")
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let before = controller.currentState().ink(split: false).map(\.pts)
        keepLasso(controller)
        for action in InkLassoKt.lassoEraseActions(caught: controller.currentState().lassoCaught(textHangs: true)) {
            controller.dispatch(action: action)
        }
        controller.dispatch(action: "lassoDrop")
        XCTAssertEqual(controller.currentState().ink(split: false).map(\.pts), ["120,600 280,600"])
        XCTAssertEqual(try saved().count, 1)
        controller.dispatch(action: "undo:page")
        XCTAssertEqual(Set(controller.currentState().ink(split: false).map(\.pts)), Set(before))
        XCTAssertEqual(controller.currentState().ink(split: false).count, 2)
        XCTAssertEqual(try saved().count, 2)
    }

    @MainActor
    func testALassoLetGoTouchesNoStroke() async throws {
        let (bridge, _, saved) = try await openPageToLasso(named: "birak.pdf")
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let before = controller.currentState().ink(split: false).map(\.pts)
        for leave in [["lassoCancel"], ["turn:1", "turn:-1"], ["lassoNote", "liveClose"], ["lassoRect:100:100:300:200", "liveClose"]] {
            controller.dispatch(action: "penTool:lasso")
            keepLasso(controller)
            leave.forEach { controller.dispatch(action: $0) }
            if leave.count == 1 || leave[0].hasPrefix("lasso") {
                XCTAssertNil(controller.currentState().value(path: "r.lasso"), "\(leave)")
            }
            XCTAssertEqual(controller.currentState().ink(split: false).map(\.pts), before, "\(leave)")
            XCTAssertEqual(try saved().count, 2, "\(leave)")
        }
    }

    @MainActor
    func testTheFirstMeaningOfAWordNamesItsDictionary() throws {
        let tsv = tempRoot.appending(path: "Sozluk.tsv")
        try "kitap\t1. Ciltli yapraklar. 2. Kutsal metin.\n".write(to: tsv, atomically: true, encoding: .utf8)
        let dictionaries = DictionaryStore(root: store.root)
        let source = try dictionaries.importFiles([tsv])
        let found = try XCTUnwrap(dictionaries.firstMeaning(of: "Kitap", preferredSourceId: nil))
        XCTAssertEqual(found.text, "Ciltli yapraklar.")
        XCTAssertEqual(found.source, source.name)
        XCTAssertNil(dictionaries.firstMeaning(of: "defter", preferredSourceId: source.id))
    }

    @MainActor
    func testAnInflectedJapaneseWordIsFoundByItsDictionaryForm() throws {
        let tsv = tempRoot.appending(path: "Jisho.tsv")
        try "食べる\tto eat\n食\tmeal\n今日\ttoday\nrun\tto go fast\n".write(to: tsv, atomically: true, encoding: .utf8)
        let dictionaries = DictionaryStore(root: store.root)
        let id = try dictionaries.importFiles([tsv]).id
        let letters = PickedLetters(text: "食たべ", picked: "食べ", after: "ました。")
        XCTAssertEqual(dictionaries.firstMeaning(of: "食べました", preferredSourceId: id)?.text, "to eat")
        XCTAssertEqual(dictionaries.firstMeaning(of: "食たべ", letters: letters, preferredSourceId: id)?.text, "to eat")
        XCTAssertEqual(dictionaries.lookup(term: "食べました", preferredSourceId: id).definition, "to eat")
        XCTAssertEqual(dictionaries.lookup(term: "食たべ", letters: letters, preferredSourceId: id).definition, "to eat")
        // The menu names what was picked; only the card falls back on the word it starts with.
        XCTAssertNil(dictionaries.firstMeaning(of: "今日は晴れ", preferredSourceId: id))
        XCTAssertEqual(dictionaries.lookup(term: "今日は晴れ", preferredSourceId: id).definition, "today")
        // Other writing is looked up as it was.
        XCTAssertEqual(DictionaryStore.lookupTerms("running", letters: nil, whole: true), ["running"])
        XCTAssertEqual(dictionaries.lookup(term: "runs", preferredSourceId: id).definition, "to go fast")
    }

    /// A word picked in a book is told without its furigana, with the letters after it in its block.
    @MainActor
    func testAPickInABookTellsTheLettersAfterItWithoutFurigana() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let html = "<p><ruby>食<rt>た</rt></ruby><span id='end'>べ</span>ました。</p><p>次</p>"
        let chapter = FlowChapter(index: 0, title: "A", html: html, plainText: "食べました。", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "ja", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        var picked: PickedLetters?
        view.onSelectionChange = { [weak view] _, _, _ in picked = view?.pickedLetters }
        view.load(book: book, chapterIndex: 0, cacheKey: "letters", style: .default)
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        _ = try await view.webView.evaluateJavaScript("""
            const range = document.createRange();
            range.setStart(document.querySelector('p'), 0);
            range.setEndAfter(document.getElementById('end'));
            window.getSelection().addRange(range);
            """)
        for _ in 0..<100 where picked == nil { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(picked?.picked, "食べ")
        XCTAssertEqual(picked?.after, "ました。")
    }

    @MainActor
    func testSharedReaderProjectsInkOnTheDisplayedPage() async throws {
        let url = try makeSamplePDF(named: "layout.pdf", pageCount: 2, title: "Fumiha", author: nil)
        _ = try await store.importPDF(from: url)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = bridge.makeViewController()
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(30))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        for number in 1...2 {
            if number > 1 { controller.dispatch(action: "turn:1") }
            for _ in 0..<100 where controller.currentState().i(path: "r.inkPage", default: 0) != number {
                try await Task.sleep(for: .milliseconds(50))
            }
            XCTAssertEqual(controller.currentState().i(path: "r.inkPage", default: 0), Int32(number))
            for _ in 0..<100 where controller.drawnBook != id { try await Task.sleep(for: .milliseconds(20)) }
            XCTAssertEqual(controller.drawnBook, id, "a cover waiting over the page is told that it is there")
            let box = try XCTUnwrap(controller.currentState().value(path: "r.inkProjection") as? InkProjection)
            XCTAssertGreaterThan(box.width, 0)
            XCTAssertEqual(box.width / box.height, 300.0 / 420, accuracy: 0.01)
            if number == 1 {
                controller.dispatch(action: "penTool:pen")
                controller.dispatch(action: "ink:4:#1E1D1B:100,180 705,180:pen:4.0:")
                try await Task.sleep(for: .milliseconds(350))
            }
        }
    }

    /// A shortcut of the quick bar is named the same on both systems, and does the same thing on both:
    /// it was carried to this side before and no one answered it, so the whole bar was dead.
    @MainActor
    func testTheQuickBarsShortcutsAnswerHereToo() async throws {
        let url = try makeSamplePDF(named: "quick.pdf", pageCount: 3, title: "Fumiha", author: nil)
        _ = try await store.importPDF(from: url)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(30))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        controller.dispatch(action: "quick:toc")
        XCTAssertTrue(controller.currentState().b(path: "r.menu", default: false))
        XCTAssertEqual(controller.currentState().s(path: "r.panel", default: ""), "toc")
        // The same shortcut, touched again, puts the menu away.
        controller.dispatch(action: "quick:menu")
        XCTAssertFalse(controller.currentState().b(path: "r.menu", default: true))
    }
    @MainActor
    func testAComicSaysWhenItsFirstPageIsThereAndIsGoneOnWithFromItsFirstPage() async throws {
        let png = try XCTUnwrap(UIGraphicsImageRenderer(size: CGSize(width: 40, height: 60)).image { ctx in
            UIColor.systemBlue.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 40, height: 60))
        }.pngData())
        let url = tempRoot.appending(path: "waits.cbz")
        try ZipArchive.createStoredArchive(entries: (1...300).map { (String(format: "%03d.png", $0), png) }).write(to: url)
        _ = try await store.importBook(from: url)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = bridge.makeViewController()
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(30))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        XCTAssertTrue(controller.currentState().recent.isEmpty, "a book never opened is not being read")
        XCTAssertEqual(controller.drawnBook, 0)
        controller.dispatch(action: "open:\(id)")
        for _ in 0..<100 where controller.drawnBook != id { try await Task.sleep(for: .milliseconds(50)) }
        XCTAssertEqual(controller.drawnBook, id)

        // Opened and left on its first page, at no percent yet, it is the book to go on with.
        bridge.refreshCatalog()
        for _ in 0..<100 where controller.currentState().recent.isEmpty { try await Task.sleep(for: .milliseconds(30)) }
        XCTAssertEqual(controller.currentState().recent.map(\.id), [id])
        XCTAssertEqual(controller.currentState().recent.first?.p, 0)

        // Finished, there is nothing left of it to go on with.
        controller.dispatch(action: "finish:\(id)")
        for _ in 0..<100 where !controller.currentState().recent.isEmpty { try await Task.sleep(for: .milliseconds(30)) }
        XCTAssertTrue(controller.currentState().recent.isEmpty)
    }

    @MainActor
    func testLandscapePDFTurnsSpreadsAndDisablesThemForInkAndSelection() async throws {
        let url = try makeSamplePDF(named: "spread.pdf", pageCount: 5, title: nil, author: nil)
        _ = try await store.importPDF(from: url)
        let suite = "Fumiha-spread-\(UUID())"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(25))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        controller.dispatch(action: "set:r.pdf.spread:true")
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState()).spread)
        controller.updateOrientation(landscape: true)
        XCTAssertTrue(PdfRenderOptions(state: controller.currentState()).spread)
        controller.dispatch(action: "zact:next")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 3)
        // The last sheet stands alone even when it is only being previewed from a spread.
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState(), page: 5).spread)
        controller.dispatch(action: "turn:1")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 5)
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState()).spread)
        XCTAssertTrue(PdfRenderOptions(state: controller.currentState(), page: 3).spread)
        controller.dispatch(action: "turn:-1")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 3)
        // A second location is independent even with landscape spreads enabled.
        controller.dispatch(action: "compare:same")
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState()).spread)
        XCTAssertFalse(controller.currentState().b(path: "r.compare.linked", default: true))
        controller.dispatch(action: "compareJump:1")
        controller.dispatch(action: "turn:1")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 4)
        XCTAssertEqual(controller.currentState().i(path: "r.compare.page", default: 0), 1)
        controller.dispatch(action: "compareTurn:1")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 4)
        XCTAssertEqual(controller.currentState().i(path: "r.compare.page", default: 0), 2)
        controller.dispatch(action: "compare:close")
        XCTAssertTrue(PdfRenderOptions(state: controller.currentState()).spread)
        controller.dispatch(action: "jump:5")
        controller.dispatch(action: "compare:same")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 5)
        XCTAssertEqual(controller.currentState().i(path: "r.compare.page", default: 0), 4)
        controller.dispatch(action: "compare:close")
        controller.dispatch(action: "jump:3")
        controller.dispatch(action: "pdfSelect")
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState()).spread)
        controller.dispatch(action: "dismissTool")
        controller.dispatch(action: "set:r.pen.on:true")
        XCTAssertFalse(PdfRenderOptions(state: controller.currentState()).spread)
    }

    func testPDFLayoutUsesFullPageForCroppedInkAndRotatedSpreads() throws {
        let url = try makeSamplePDF(named: "placement.pdf", pageCount: 2, title: nil, author: nil)
        let document = try XCTUnwrap(PDFDocument(url: url))
        let page = try XCTUnwrap(document.page(at: 0))
        let viewport = CGSize(width: 600, height: 840)
        func layout(_ mode: String, region: Int = 0, spread: Bool = false) throws -> PdfPageRenderer.Layout {
            let options = PdfRenderOptions(
                layout: mode, zoom: "fit", manualZoom: 100, spread: spread, direction: "rtl",
                background: "doc", cropMode: "manual", cropOdd: false, cropRect: "0.1,0.2,0.6,0.7",
                cropRectOdd: "", regions: [], contrast: 0, enhance: 0, bleach: 0, sharpen: 0, watermark: 0)
            return try XCTUnwrap(PdfPageRenderer.layout(document: document, pageOneBased: 1, regionIndex: region,
                                                       options: options, viewportSize: viewport))
        }
        let cropped = try layout("crop")
        let placement = try XCTUnwrap(cropped.placements.first)
        XCTAssertEqual(placement.frame.minX, -120, accuracy: 0.01)
        XCTAssertEqual(placement.frame.minY, -336, accuracy: 0.01)
        XCTAssertEqual(placement.frame.width, 1200, accuracy: 0.01)
        XCTAssertEqual(placement.frame.height, 1680, accuracy: 0.01)
        let origin = CGPoint.zero.applying(placement.pageToImage.inverted())
        XCTAssertEqual(origin.x, 30, accuracy: 0.01)
        XCTAssertEqual(origin.y, 336, accuracy: 0.01)
        XCTAssertLessThan(try XCTUnwrap(layout("columns").placements.first).frame.minX, 0)
        XCTAssertEqual(try XCTUnwrap(layout("columns", region: 1).placements.first).frame.minX, 0)
        page.setBounds(CGRect(x: 12, y: 28, width: 270, height: 370), for: .cropBox)
        for rotation in [0, 90, 180, 270] {
            page.rotation = rotation
            let spread = try layout("page", spread: true)
            XCTAssertEqual(spread.placements.map(\.number), [2, 1])
            let right = try XCTUnwrap(spread.placements.last)
            let mapped = page.bounds(for: .cropBox).applying(right.pageToImage)
            XCTAssertEqual(mapped.minX, right.frame.minX, accuracy: 0.01)
            XCTAssertEqual(mapped.minY, right.frame.minY, accuracy: 0.01)
            XCTAssertEqual(mapped.width / mapped.height, rotation % 180 == 0 ? 270.0 / 370 : 370.0 / 270, accuracy: 0.01)
        }
    }

    func testPdfPageRendererAutoCropRegionsAndFilters() throws {
        let url = try makeSamplePDF(named: "crop.pdf", pageCount: 2, title: "Crop Test", author: nil)
        let doc = try XCTUnwrap(PDFDocument(url: url))
        let page = try XCTUnwrap(doc.page(at: 0))
        let crop = PdfPageRenderer.autoCropRect(for: page)
        XCTAssertGreaterThan(crop.width, 0.05)
        XCTAssertGreaterThan(crop.height, 0.05)

        let ltrCols = PdfPageRenderer.regionRects(
            for: page,
            pageNumber: 1,
            options: PdfRenderOptions(
                layout: "columns", zoom: "fit", manualZoom: 100, spread: false, direction: "ltr",
                background: "doc", cropMode: "auto", cropOdd: false, cropRect: "", cropRectOdd: "",
                regions: [], contrast: 0, enhance: 0, bleach: 0, sharpen: 0, watermark: 0
            )
        )
        let rtlCols = PdfPageRenderer.regionRects(
            for: page,
            pageNumber: 1,
            options: PdfRenderOptions(
                layout: "columns", zoom: "fit", manualZoom: 100, spread: false, direction: "rtl",
                background: "doc", cropMode: "auto", cropOdd: false, cropRect: "", cropRectOdd: "",
                regions: [], contrast: 0, enhance: 0, bleach: 0, sharpen: 0, watermark: 0
            )
        )
        XCTAssertEqual(ltrCols.count, 2)
        XCTAssertLessThan(ltrCols[0].minX, ltrCols[1].minX)
        XCTAssertGreaterThan(rtlCols[0].minX, rtlCols[1].minX)

        let filtered = PdfPageRenderer.render(
            document: doc,
            pageOneBased: 1,
            regionIndex: 0,
            options: PdfRenderOptions(
                layout: "crop", zoom: "width", manualZoom: 140, spread: true, direction: "ltr",
                background: "night", cropMode: "auto", cropOdd: false, cropRect: "", cropRectOdd: "",
                regions: [], contrast: 25, enhance: 20, bleach: 15, sharpen: 20, watermark: 10
            ),
            viewportSize: CGSize(width: 400, height: 600),
            scale: 2.0
        )
        XCTAssertNotNil(filtered)
    }

    func testPdfPageRendererHasNoBottomHairlineOnOddHeightAt3xScale() throws {
        func assertWhiteEdges(_ image: UIImage, label: String) throws {
            let cg = try XCTUnwrap(image.cgImage, "\(label) should have cgImage")
            let width = cg.width
            let height = cg.height
            XCTAssertGreaterThan(width, 0)
            XCTAssertGreaterThan(height, 0)
            var bytes = [UInt8](repeating: 0, count: width * height * 4)
            let space = CGColorSpaceCreateDeviceRGB()
            let bitmapInfo = CGImageAlphaInfo.premultipliedLast.rawValue
            let ctx = try XCTUnwrap(CGContext(
                data: &bytes,
                width: width,
                height: height,
                bitsPerComponent: 8,
                bytesPerRow: width * 4,
                space: space,
                bitmapInfo: bitmapInfo
            ))
            ctx.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))

            let bottomRow = height - 1
            for x in 0..<width {
                let idx = (bottomRow * width + x) * 4
                XCTAssertGreaterThanOrEqual(bytes[idx], 250, "\(label) bottom row R at x=\(x)")
                XCTAssertGreaterThanOrEqual(bytes[idx + 1], 250, "\(label) bottom row G at x=\(x)")
                XCTAssertGreaterThanOrEqual(bytes[idx + 2], 250, "\(label) bottom row B at x=\(x)")
            }
            let rightCol = width - 1
            for y in 0..<height {
                let idx = (y * width + rightCol) * 4
                XCTAssertGreaterThanOrEqual(bytes[idx], 250, "\(label) right col R at y=\(y)")
                XCTAssertGreaterThanOrEqual(bytes[idx + 1], 250, "\(label) right col G at y=\(y)")
                XCTAssertGreaterThanOrEqual(bytes[idx + 2], 250, "\(label) right col B at y=\(y)")
            }
        }

        let pdfSize = CGSize(width: 401, height: 455)
        let pdfData = UIGraphicsPDFRenderer(bounds: CGRect(origin: .zero, size: pdfSize)).pdfData { ctx in
            ctx.beginPage()
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: pdfSize))
        }
        let doc = try XCTUnwrap(PDFDocument(data: pdfData))
        let pdfRendered = try XCTUnwrap(PdfPageRenderer.render(
            document: doc,
            pageOneBased: 1,
            regionIndex: 0,
            options: .standard,
            viewportSize: pdfSize,
            scale: 3.0
        ))
        try assertWhiteEdges(pdfRendered, label: "vector PDF odd size at 3x")

        let rasterFormat = UIGraphicsImageRendererFormat()
        rasterFormat.scale = 1.0
        rasterFormat.opaque = true
        let rasterInput = UIGraphicsImageRenderer(size: pdfSize, format: rasterFormat).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: pdfSize))
        }
        let rasterRendered = try XCTUnwrap(PdfPageRenderer.render(
            rasterImage: rasterInput,
            pageOneBased: 1,
            regionIndex: 0,
            options: .standard,
            viewportSize: pdfSize,
            scale: 3.0
        ))
        try assertWhiteEdges(rasterRendered, label: "raster odd size at 3x")
    }

    func testReadingStatsSnapshotAggregatesTodaySevenDaysAndBooks() throws {
        let db = try store.database()
        try db.upsertBook(
            id: "book-stats-1",
            filename: "one.pdf",
            format: .pdf,
            title: "One",
            author: "",
            pages: 10,
            size: 1024,
            modified: 1,
            added: 1,
            opened: 1,
            progress: 10,
            locationURI: "file:///one.pdf"
        )
        try db.upsertBook(
            id: "book-stats-2",
            filename: "two.pdf",
            format: .pdf,
            title: "Two",
            author: "",
            pages: 10,
            size: 1024,
            modified: 1,
            added: 1,
            opened: 1,
            progress: 20,
            locationURI: "file:///two.pdf"
        )
        let now = Date()
        let todayStart = Calendar.current.startOfDay(for: now)
        let todayMs = Int64((todayStart.timeIntervalSince1970 * 1000.0).rounded())
        let yesterdayMs = todayMs - 86_400_000
        let oldMs = todayMs - 10 * 86_400_000

        try db.recordReadingSession(bookId: "book-stats-1", started: todayMs + 60_000, duration: 15_000)
        try db.recordReadingSession(bookId: "book-stats-1", started: yesterdayMs + 60_000, duration: 25_000)
        try db.recordReadingSession(bookId: "book-stats-2", started: oldMs + 60_000, duration: 40_000)

        let stats = try db.readingStatsSnapshot(now: now)
        XCTAssertEqual(stats.todayMillis, 15_000)
        XCTAssertEqual(stats.totalMillis, 80_000)
        XCTAssertEqual(stats.daysMillis.count, 7)
        XCTAssertEqual(stats.daysMillis[6], 15_000)
        XCTAssertEqual(stats.daysMillis[5], 25_000)
        XCTAssertEqual(stats.booksMillis["book-stats-1"], 40_000)
        XCTAssertEqual(stats.booksMillis["book-stats-2"], 40_000)
        XCTAssertEqual(stats.todayBooksMillis, ["book-stats-1": 15_000])
        XCTAssertNil(stats.weekBooksMillis["book-stats-2"])
    }

    func testReadingDaysCountsPerDayOldestFirst() throws {
        let db = try store.database()
        try db.upsertBook(
            id: "book-days-1",
            filename: "days.pdf",
            format: .pdf,
            title: "Days",
            author: "",
            pages: 10,
            size: 1024,
            modified: 1,
            added: 1,
            opened: 1,
            progress: 10,
            locationURI: "file:///days.pdf"
        )
        let calendar = Calendar.current
        let now = Date()
        let todayStart = calendar.startOfDay(for: now)
        // Calendar arithmetic, so a daylight-saving change does not move a day.
        let yesterdayStart = try XCTUnwrap(calendar.date(byAdding: .day, value: -1, to: todayStart))
        let oldStart = try XCTUnwrap(calendar.date(byAdding: .day, value: -10, to: todayStart))
        func ms(_ date: Date) -> Int64 { Int64((date.timeIntervalSince1970 * 1000.0).rounded()) }

        try db.recordReadingSession(bookId: "book-days-1", started: ms(todayStart) + 60_000, duration: 15_000)
        try db.recordReadingSession(bookId: "book-days-1", started: ms(yesterdayStart) + 60_000, duration: 25_000)
        try db.recordReadingSession(bookId: "book-days-1", started: ms(oldStart) + 60_000, duration: 40_000)

        let days = try db.readingDays(now: now, calendar: calendar)
        XCTAssertEqual(days.count, 366)
        XCTAssertEqual(days[365], 15_000)
        XCTAssertEqual(days[364], 25_000)
        XCTAssertEqual(days[355], 40_000)
        XCTAssertEqual(days.reduce(0, +), 80_000)
    }

    func testStatsWeekStartsOnMonday() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        // 2026-12-16 is a Wednesday: Monday and Tuesday come before it, Thursday to Sunday are still ahead.
        let wednesday = Date(timeIntervalSince1970: 1_797_422_400)
        let lastSeven: [Int64] = [1, 2, 3, 4, 5, 6, 7]
        XCTAssertEqual(FumihaIosBridge.mondayWeek(fromLastSevenDays: lastSeven, now: wednesday, calendar: calendar), [5, 6, 7, 0, 0, 0, 0])
    }

    @MainActor
    func testManualCropAndRegionsStayWithTheirBookAfterReopeningAndReset() async throws {
        let suite = "fumiha.regions.\(UUID())"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        for pages in [2, 3] {
            let file = try makeSamplePDF(named: "book-\(pages).pdf", pageCount: pages, title: "Book \(pages)", author: nil)
            _ = try await store.importPDF(from: file)
        }
        let first = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(first) {} }
        for _ in 0..<100 where first.controller.currentState().books.count < 2 {
            try await Task.sleep(for: .milliseconds(20))
        }
        let books = first.controller.currentState().books
        let a = try XCTUnwrap(books.first).id
        let b = try XCTUnwrap(books.last).id
        XCTAssertNotEqual(a, b)
        first.controller.dispatch(action: "open:\(a)")
        first.controller.dispatch(action: "reader:cropRect:0.1:0.15:0.8:0.9")
        first.controller.dispatch(action: "set:r.pdf.odd:true")
        first.controller.dispatch(action: "reader:cropRect:0.2:0.1:0.9:0.7")
        first.controller.dispatch(action: "reader:customRegion:0.2:0.25:0.5:0.8")
        first.controller.dispatch(action: "set:r.pdf.contrast:1")
        first.persistPreferences()
        first.controller.dispatch(action: "open:\(b)")
        let other = PdfRenderOptions(state: first.controller.currentState())
        XCTAssertEqual(other.layout, "page")
        XCTAssertEqual(other.cropRect, "")
        XCTAssertEqual(other.cropRectOdd, "")
        XCTAssertTrue(other.regions.isEmpty)

        let second = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(second) {} }
        for _ in 0..<100 where second.controller.currentState().books.count < 2 {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertEqual(second.controller.currentState().i(path: "r.pdf.contrast", default: 0), 1)
        // Display IDs are reassigned in last-opened order on a cold start.
        let reopened = second.controller.currentState().books
        let reopenedA = try XCTUnwrap(reopened.first { $0.t == books.first?.t }).id
        let reopenedB = try XCTUnwrap(reopened.first { $0.t == books.last?.t }).id
        second.controller.dispatch(action: "open:\(reopenedA)")
        let restored = PdfRenderOptions(state: second.controller.currentState())
        XCTAssertEqual(restored.layout, "custom")
        XCTAssertEqual(restored.cropRect, "0.100,0.150,0.800,0.900")
        XCTAssertTrue(restored.cropOdd)
        XCTAssertEqual(restored.cropRectOdd, "0.200,0.100,0.900,0.700")
        XCTAssertEqual(restored.regions, ["0.200,0.250,0.500,0.800"])
        second.controller.dispatch(action: "resetPdfAppearance")
        second.controller.dispatch(action: "open:\(reopenedB)")
        second.controller.dispatch(action: "open:\(reopenedA)")
        let reset = PdfRenderOptions(state: second.controller.currentState())
        XCTAssertTrue(reset.regions.isEmpty)
        XCTAssertTrue(reset.cropRect.isEmpty)
        XCTAssertTrue(reset.cropRectOdd.isEmpty)
    }

    @MainActor
    func testComparisonCropAndPreferencesPersistAcrossBridgeInstances() async throws {
        let suiteName = "fumiha.test.prefs.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let url = try makeSamplePDF(named: "compare.pdf", pageCount: 3, title: "Compare Book", author: nil)
        _ = try await store.importPDF(from: url)

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let id = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(id)")
        bridge.controller.dispatch(action: "reader:cropRect:0.10:0.15:0.85:0.90")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.pdf.layout", default: ""), "crop")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.pdf.cropRect", default: ""), "0.100,0.150,0.850,0.900")

        bridge.controller.dispatch(action: "compare:same")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.split", default: ""), "doc")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.compare.total", default: 0), 3)
        // The second location is independent until the reader explicitly links the two.
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.compare.linked", default: true))
        bridge.controller.dispatch(action: "compareTurn:1")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 1)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.compare.page", default: 0), 3)
        bridge.controller.dispatch(action: "compareLink")
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.compare.linked", default: false))
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.compare.page", default: 0), 2)
        bridge.controller.dispatch(action: "compareTurn:1")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.compare.page", default: 0), 3)
        // Sent somewhere of its own, the page beside is turned apart from then on.
        bridge.controller.dispatch(action: "compareJump:1")
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.compare.linked", default: true))
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)
        bridge.controller.dispatch(action: "compareTurn:1")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.compare.page", default: 0), 2)
        bridge.controller.dispatch(action: "compareBookmark")
        XCTAssertEqual(bridge.controller.currentState().ints(path: "r.compare.bookmarks").map(\.intValue), [2])
        bridge.controller.dispatch(action: "compare:close")
        XCTAssertTrue(bridge.controller.currentState().s(path: "r.split", default: "").isEmpty)

        bridge.controller.dispatch(action: "set:r.pdf.layout:columns")
        bridge.controller.dispatch(action: "set:r.pdf.contrast:40")
        bridge.persistPreferences()

        let restoredBridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(restoredBridge) {} }
        XCTAssertEqual(restoredBridge.controller.currentState().s(path: "r.pdf.layout", default: ""), "columns")
        XCTAssertEqual(restoredBridge.controller.currentState().i(path: "r.pdf.contrast", default: 0), 40)
    }

    /// Any book stands beside any other as a reader of its own: it turns alone, the menu follows the
    /// book touched last, the first reader keeps how the two pages are laid, and the second book's
    /// place is saved as it is when that book is read alone.
    @MainActor
    func testAnotherBookStandsBesideAsAReaderOfItsOwn() async throws {
        let suiteName = "fumiha.test.beside.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        _ = try await store.importPDF(from: try makeSamplePDF(named: "first.pdf", pageCount: 3, title: "First Book", author: nil))
        _ = try await store.importPDF(from: try makeSamplePDF(named: "second.pdf", pageCount: 5, title: "Second Book", author: nil))

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.count < 2 {
            try await Task.sleep(for: .milliseconds(20))
        }
        let books = bridge.controller.currentState().books
        let first = try XCTUnwrap(books.first { $0.t == "First Book" }).id
        let second = try XCTUnwrap(books.first { $0.t == "Second Book" }).id
        bridge.controller.dispatch(action: "open:\(first)")
        bridge.controller.dispatch(action: "compare:\(second)")

        let beside = try XCTUnwrap(bridge.controller.beside)
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.compare.reader", default: false))
        XCTAssertEqual(beside.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(beside.currentState().i(path: "r.book", default: 0), second)
        XCTAssertEqual(beside.currentState().document.pages, 5)
        XCTAssertFalse(bridge.controller.besideFront)
        XCTAssertEqual(bridge.controller.frontState().i(path: "r.book", default: 0), first)

        // The second book is turned alone, and is the one the menu belongs to from then on.
        beside.dispatch(action: "jump:4")
        XCTAssertEqual(beside.currentState().i(path: "r.page", default: 0), 4)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 1)
        XCTAssertTrue(bridge.controller.besideFront)
        let shown = bridge.controller.frontState()
        XCTAssertEqual(shown.i(path: "r.book", default: 0), second)
        XCTAssertEqual(shown.s(path: "r.split", default: ""), "doc")
        XCTAssertEqual(shown.s(path: "r.compare.title", default: ""), "First Book")

        // How the two pages are laid is the first reader's to keep, whichever book asks.
        beside.dispatch(action: "set:r.splitRatio:40")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.splitRatio", default: ""), "40")
        XCTAssertNotNil(bridge.controller.beside)

        // The pen is one for both books.
        bridge.controller.dispatch(action: "set:r.pen.w:7")
        XCTAssertEqual(beside.currentState().i(path: "r.pen.w", default: 0), 7)

        bridge.controller.dispatch(action: "compare:close")
        XCTAssertNil(bridge.controller.beside)
        XCTAssertTrue(bridge.controller.currentState().s(path: "r.split", default: "").isEmpty)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.book", default: 0), first)
        let saved = try await store.books().first { $0.title == "Second Book" }
        XCTAssertEqual(saved?.page, 4)
    }

    func testStudyNotebookCrudBinRestoreAndBackupRoundTrip() throws {
        let db = try store.database()
        let nb = CatalogStudyNotebook(
            id: "nb-test-1",
            title: "Tarih Notları",
            template: "grid",
            bookId: nil,
            updatedAt: 1000,
            cover: "ochre",
            deletedAt: 0
        )
        try db.saveStudyNotebook(nb)
        try db.renameStudyNotebook(id: "nb-test-1", title: "Modern Tarih", updatedAt: 1050)
        try db.updateStudyNotebookTemplate(id: "nb-test-1", template: "lined", updatedAt: 1060)
        try db.updateStudyNotebookCover(id: "nb-test-1", cover: "sage", updatedAt: 1070)

        let e1 = CatalogStudyEntry(
            id: "e-1", notebookId: "nb-test-1", kind: "text", body: "İlk not",
            quote: "", bookId: nil, bookTitle: "", page: nil, location: nil,
            inkPayload: nil, createdAt: 1100, sortOrder: 0
        )
        let e2 = CatalogStudyEntry(
            id: "e-2", notebookId: "nb-test-1", kind: "sketch", body: "",
            quote: "", bookId: nil, bookTitle: "", page: nil, location: nil,
            inkPayload: "3.0|#1E1D1B|10,20 40,60", createdAt: 1200, sortOrder: 1
        )
        try db.saveStudyEntry(e1)
        try db.saveStudyEntry(e2)
        try db.reorderStudyEntries(notebookId: "nb-test-1", orderedIds: ["e-2", "e-1"])
        try db.saveStudyPage(CatalogStudyPage(notebookId: "nb-test-1", page: 0, payload: "3.0|#1E1D1B|10,20 40,60", updatedAt: 1250))
        // The library's search tells a notebook by how many pages it has.
        XCTAssertEqual(try db.studyPageCounts()["nb-test-1"], 1)

        let entries = try db.studyEntries(notebookId: "nb-test-1")
        XCTAssertEqual(entries.map(\.id), ["e-2", "e-1"])
        let pages = try db.studyPages(notebookId: "nb-test-1")
        XCTAssertEqual(pages.count, 1)

        try db.softDeleteStudyNotebook(id: "nb-test-1", deletedAt: 1300)
        XCTAssertTrue(try db.studyNotebooks(binned: false).isEmpty)
        XCTAssertEqual(try db.studyNotebooks(binned: true).map(\.id), ["nb-test-1"])

        try db.restoreStudyNotebook(id: "nb-test-1", updatedAt: 1400)
        let restored = try XCTUnwrap(try db.studyNotebooks(binned: false).first)
        XCTAssertEqual(restored.title, "Modern Tarih")
        XCTAssertEqual(restored.template, "lined")
        XCTAssertEqual(restored.cover, "sage")

        let backupJson = try db.exportBackupJSON()
        try db.permanentlyDeleteStudyNotebook(id: "nb-test-1")
        XCTAssertTrue(try db.studyNotebooks(binned: false).isEmpty)
        XCTAssertTrue(try db.allStudyEntries().isEmpty)

        _ = try db.restoreBackupJSON(backupJson)
        XCTAssertEqual(try db.studyNotebooks(binned: false).map(\.title), ["Modern Tarih"])
        XCTAssertEqual(try db.allStudyEntries().count, 2)
    }

    @MainActor
    func testBridgeStudyNotebookActionsPersistAndCiteJump() async throws {
        let suiteName = "fumiha.test.nb.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let url = try makeSamplePDF(named: "cite.pdf", pageCount: 3, title: "Alıntı Kitabı", author: nil)
        _ = try await store.importPDF(from: url)

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let bookId = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(bookId)")
        bridge.controller.dispatch(action: "jump:2")
        bridge.controller.dispatch(action: "notebookOpen")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "notes")
        let nbId = try XCTUnwrap(bridge.controller.currentState().studyNotebooks().first).id

        bridge.controller.dispatch(action: "noteRename:\(nbId):Okuma Defteri")
        bridge.controller.dispatch(action: "noteTemplate:cornell")
        bridge.controller.dispatch(action: "noteCover:\(nbId):slate")
        bridge.controller.dispatch(action: "noteAddEntry:text:İkinci paragraf önemli.")
        bridge.controller.dispatch(action: "noteAddSketch:3.0|#1E1D1B|100,100 200,200")
        XCTAssertEqual(bridge.controller.currentState().studyEntries().count, 2)

        let textEntry = try XCTUnwrap(bridge.controller.currentState().studyEntries().first { $0.kind == "text" })
        bridge.controller.dispatch(action: "noteEntryEdit:\(textEntry.id):Güncellenmiş not")
        XCTAssertEqual(bridge.controller.currentState().studyEntries().first { $0.id == textEntry.id }?.body, "Güncellenmiş not")

        bridge.controller.dispatch(action: "noteCiteJump:\(nbId):\(bookId):3:\(textEntry.id)")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 3)
        bridge.controller.dispatch(action: "noteReturn")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "notes")

        let bridge2 = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge2) {} }
        for _ in 0..<100 where bridge2.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let reloaded = try XCTUnwrap(bridge2.controller.currentState().studyNotebooks().first)
        XCTAssertEqual(reloaded.title, "Okuma Defteri")
        XCTAssertEqual(reloaded.template_, "cornell")
        XCTAssertEqual(reloaded.cover, "slate")
        XCTAssertEqual(bridge2.controller.currentState().studyEntries().count, 2)
    }

    func testZipArchiveAndEpubImportParsesMetadataTocAndChapters() async throws {
        let containerXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles>
            <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
          </rootfiles>
        </container>
        """
        let opfXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Kayıp Kütüphane</dc:title>
            <dc:creator>Deneme Yazar</dc:creator>
            <dc:language>tr</dc:language>
          </metadata>
          <manifest>
            <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
            <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
            <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
          </manifest>
          <spine toc="ncx">
            <itemref idref="ch1"/>
            <itemref idref="ch2"/>
          </spine>
        </package>
        """
        let ncxXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
          <navMap>
            <navPoint id="p1" playOrder="1"><navLabel><text>Bölüm 1</text></navLabel><content src="ch1.xhtml"/></navPoint>
            <navPoint id="p2" playOrder="2"><navLabel><text>Bölüm 2</text></navLabel><content src="ch2.xhtml"/></navPoint>
          </navMap>
        </ncx>
        """
        let ch1Html = "<html><body><h1>Birinci Bölüm</h1><p>İstanbul sabahında ilk satır.</p></body></html>"
        let ch2Html = "<html><body><h1>İkinci Bölüm</h1><p>Devam eden paragraf burada.</p></body></html>"

        let archiveData = ZipArchive.createStoredArchive(entries: [
            ("mimetype", Data("application/epub+zip".utf8)),
            ("META-INF/container.xml", Data(containerXml.utf8)),
            ("OEBPS/content.opf", Data(opfXml.utf8)),
            ("OEBPS/toc.ncx", Data(ncxXml.utf8)),
            ("OEBPS/ch1.xhtml", Data(ch1Html.utf8)),
            ("OEBPS/ch2.xhtml", Data(ch2Html.utf8)),
        ])
        let epubURL = tempRoot.appending(path: "sample.epub")
        try archiveData.write(to: epubURL)

        let imported = try await store.importBook(from: epubURL)
        XCTAssertEqual(imported.format, "EPUB")
        XCTAssertEqual(imported.title, "Kayıp Kütüphane")
        XCTAssertEqual(imported.author, "Deneme Yazar")
        XCTAssertEqual(imported.pages, 2)

        let opened = try BookDocumentLoader.open(url: store.bookFile(imported), format: .epub)
        XCTAssertFalse(opened.isFixedLayout)
        XCTAssertEqual(opened.pageCount, 2)
        XCTAssertEqual(opened.chapters().map(\.title), ["Bölüm 1", "Bölüm 2"])
        XCTAssertEqual(opened.chapters().map(\.page), [1, 2])
        XCTAssertTrue(opened.pageText(at: 0).contains("İstanbul sabahında"))
    }

    func testPlainTextSkipsTheHead() {
        let html = "<html><head><title>Bölüm 1</title><style>p{}</style></head><body><h2>Bölüm 1</h2><p>Bir cümle.</p></body></html>"
        XCTAssertEqual(HtmlTextExtractor.extractPlainText(from: html), "Bölüm 1\nBir cümle.")
        XCTAssertEqual(HtmlTextExtractor.extractPlainText(from: "<p>Yalnız metin.</p>"), "Yalnız metin.")
    }

    func testImportTxtFb2AndCbzBooksAndRenderFixedPages() async throws {
        // TXT
        let txtURL = tempRoot.appending(path: "notes.txt")
        try "Birinci paragraf Türkçe şğüöçı.\n\nİkinci paragraf burada.".write(to: txtURL, atomically: true, encoding: .utf8)
        let txtBook = try await store.importBook(from: txtURL)
        XCTAssertEqual(txtBook.format, "TXT")
        let openedTxt = try BookDocumentLoader.open(url: store.bookFile(txtBook), format: .txt)
        XCTAssertFalse(openedTxt.isFixedLayout)
        XCTAssertTrue(openedTxt.pageText(at: 0).contains("Türkçe"))

        // FB2
        let fb2Xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
          <description><title-info>
            <author><first-name>Ahmet</first-name><last-name>Yılmaz</last-name></author>
            <book-title>FB2 Denemesi</book-title>
          </title-info></description>
          <body>
            <section><title><p>Giriş</p></title><p>İlk bölüm metni.</p></section>
          </body>
        </FictionBook>
        """
        let fb2URL = tempRoot.appending(path: "story.fb2")
        try fb2Xml.write(to: fb2URL, atomically: true, encoding: .utf8)
        let fb2Book = try await store.importBook(from: fb2URL)
        XCTAssertEqual(fb2Book.format, "FB2")
        XCTAssertEqual(fb2Book.title, "FB2 Denemesi")
        XCTAssertEqual(fb2Book.author, "Ahmet Yılmaz")

        // CBZ
        let img = UIGraphicsImageRenderer(size: CGSize(width: 40, height: 60)).image { ctx in
            UIColor.systemBlue.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 40, height: 60))
        }
        let pngData = try XCTUnwrap(img.pngData())
        let cbzData = ZipArchive.createStoredArchive(entries: [
            ("001.png", pngData),
            ("002.png", pngData),
        ])
        let cbzURL = tempRoot.appending(path: "comic.cbz")
        try cbzData.write(to: cbzURL)
        let cbzBook = try await store.importBook(from: cbzURL)
        XCTAssertEqual(cbzBook.format, "CBZ")
        XCTAssertEqual(cbzBook.pages, 2)
        let openedCbz = try BookDocumentLoader.open(url: store.bookFile(cbzBook), format: .cbz)
        XCTAssertTrue(openedCbz.isFixedLayout)
        if case let .cbz(parsedCbz) = openedCbz {
            XCTAssertNotNil(parsedCbz.image(at: 0))
            let rendered = PdfPageRenderer.render(
                rasterImage: try XCTUnwrap(parsedCbz.image(at: 0)),
                pageOneBased: 1,
                regionIndex: 0,
                options: .standard,
                viewportSize: CGSize(width: 200, height: 300),
                scale: 1.0
            )
            XCTAssertNotNil(rendered)
        } else {
            XCTFail("Expected CBZ opened book")
        }
    }

    func testSharedKotlinDjvuDecoderValidatesHeaderOnIos() {
        let bogus = Data("NOT_A_DJVU_FILE".utf8).toKotlinByteArray()
        XCTAssertThrowsError(try FumihaIosRootKt.openDjvuFromBytes(bytes: bogus))
    }

    @MainActor
    func testAnnotationPersistenceAndBatchDeleteInCatalog() async throws {
        let suiteName = "fumiha.test.ann.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let url = try makeSamplePDF(named: "annot.pdf", pageCount: 3, title: "Notlu Kitap", author: nil)
        _ = try await store.importPDF(from: url)

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let bookId = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(bookId)")
        bridge.controller.dispatch(action: "jump:2")

        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Önemli alıntı cümlesi"]
        ))
        bridge.controller.dispatch(action: "noteTool")
        bridge.controller.dispatch(action: "noteInk:3:#1E1D1B:11,22 33,44:1.4")
        bridge.controller.dispatch(action: "saveMark:Kenar notu")

        let annotations = bridge.controller.currentState().list(path: "r.annotations").compactMap { $0 as? ReaderResult }
        XCTAssertEqual(annotations.count, 1)
        let saved = try XCTUnwrap(annotations.first)
        XCTAssertEqual(saved.page, 2)
        XCTAssertEqual(saved.quote, "Önemli alıntı cümlesi")
        XCTAssertEqual(saved.note, "Kenar notu")

        bridge.controller.dispatch(action: "annotationInspect:\(saved.id)")
        bridge.controller.dispatch(action: "noteTool")
        XCTAssertEqual(bridge.controller.currentState().noteCardInk().first?.pts, "11,22 33,44")
        bridge.controller.dispatch(action: "annotationEdit:Güncellenmiş kenar notu")
        let edited = bridge.controller.currentState().list(path: "r.annotations").compactMap { $0 as? ReaderResult }
        XCTAssertEqual(edited.first?.note, "Güncellenmiş kenar notu")

        // Back keeps what was typed as Done does, and so does the app going away, which leaves the note open.
        func note() -> String? {
            bridge.controller.currentState().list(path: "r.annotations").compactMap { $0 as? ReaderResult }.first?.note
        }
        bridge.controller.dispatch(action: "annotationInspect:\(saved.id)")
        bridge.controller.dispatch(action: "noteTool")
        bridge.controller.dispatch(action: "noteText:Geri: kaldı")
        bridge.controller.dispatch(action: "back")
        XCTAssertEqual(note(), "Geri: kaldı")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "")
        bridge.controller.dispatch(action: "annotationInspect:\(saved.id)")
        bridge.controller.dispatch(action: "noteTool")
        bridge.controller.dispatch(action: "noteText:Güncellenmiş kenar notu")
        XCTAssertTrue(bridge.controller.keepOpenNote(tell: false))
        XCTAssertEqual(note(), "Güncellenmiş kenar notu")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "annotationNote")
        bridge.controller.dispatch(action: "back")
        XCTAssertEqual(note(), "Güncellenmiş kenar notu")

        let db = try store.database()
        let bookKey = try XCTUnwrap(db.books().first?.id)
        let fields = try db.readerAttachments(bookId: bookKey, kind: "annotation")
        let savedData = Data(try XCTUnwrap(fields[saved.id]).utf8)
        let android = try XCTUnwrap(JSONSerialization.jsonObject(with: savedData) as? [String: Any])
        XCTAssertEqual(android["text"] as? String, saved.quote)
        XCTAssertEqual((android["ink"] as? [[String: Any]])?.first?["pts"] as? String, "11,22 33,44")
        try db.saveReaderAttachment(bookId: bookKey, kind: "annotation", slot: "android-id",
            payload: #"{"page":3,"text":"Diğer not","style":"underline","boxes":[[1,2,10,15]]}"#)

        let bridge2 = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge2) {} }
        for _ in 0..<100 where bridge2.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        bridge2.controller.dispatch(action: "open:\(bookId)")
        let reloaded = bridge2.controller.currentState().list(path: "r.annotations").compactMap { $0 as? ReaderResult }
        XCTAssertEqual(reloaded.count, 2)
        XCTAssertEqual(reloaded.first?.note, "Güncellenmiş kenar notu")
        XCTAssertEqual(reloaded.last?.quote, "Diğer not")
        bridge2.controller.dispatch(action: "annotationInspect:\(saved.id)")
        XCTAssertEqual(bridge2.controller.currentState().noteCardInk().first?.pts, "11,22 33,44")
        bridge2.controller.dispatch(action: "dismissTool")

        bridge2.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge2.controller.currentState(),
            updates: ["r.notes.selected": [saved.id, "android-id"], "r.notes.type": "highlight"]
        ))
        bridge2.controller.dispatch(action: "annotationDeleteBatch")
        let afterDelete = bridge2.controller.currentState().list(path: "r.annotations").compactMap { $0 as? ReaderResult }
        XCTAssertEqual(afterDelete.map(\.id), ["android-id"])
        XCTAssertEqual(try db.annotations(bookId: bookKey).first?.boxes, [[1, 2, 10, 15]])
    }

    @MainActor
    private func withPDFHost(file: URL, _ check: @MainActor (FumihaIosController, ReaderPageHostView) async throws -> Void) async throws {
        _ = try await store.importPDF(from: file)
        let suite = "Fumiha-host-\(UUID())"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = bridge.makeViewController()
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(30))
        }
        let book = try XCTUnwrap(controller.currentState().books.first)
        controller.dispatch(action: "open:\(book.id)")
        func findHost(in view: UIView) -> ReaderPageHostView? {
            if let host = view as? ReaderPageHostView { return host }
            for child in view.subviews {
                if let host = findHost(in: child) { return host }
            }
            return nil
        }
        for _ in 0..<140 where controller.currentState().i(path: "r.inkPage", default: 0) != 1 {
            try await Task.sleep(for: .milliseconds(50))
        }
        try await check(controller, XCTUnwrap(findHost(in: window)))
    }

    @MainActor
    /// Compose puts the page into a view of its own and lets that one go. A page left inside it sent
    /// VoiceOver, asking where the page stands, into a view that was half gone, and the app closed.
    func testAPageThatIsLeftStandsInNoViewThatIsGoing() async throws {
        let url = tempRoot.appending(path: "left.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 550)).writePDF(to: url) { $0.beginPage() }
        try await withPDFHost(file: url) { controller, host in
            @MainActor func above() -> [String] {
                sequence(first: host as UIView, next: { $0.superview }).map { String(describing: type(of: $0)) }
            }
            XCTAssertTrue(above().contains { $0.contains("InteropWrappingView") })
            controller.dispatch(action: "libDirect")
            for _ in 0..<80 where host.window != nil { try await Task.sleep(for: .milliseconds(100)) }
            XCTAssertNil(host.window)
            XCTAssertFalse(above().contains { $0.contains("InteropWrappingView") }, "\(above())")
        }
    }

    @MainActor
    func testReaderControlsOnDevice() async throws {
        let url = tempRoot.appending(path: "demo.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 550)).writePDF(to: url) { ctx in
            ctx.beginPage()
            ("Ada yolunda" as NSString).draw(at: CGPoint(x: 24, y: 56),
                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 24)])
            ("Sabahın ilk vapuru iskeleden ayrıldı.\nMartılar bir süre peşinden geldi.\nKıyıdaki evler küçüldükçe gökyüzü\nbiraz daha genişledi." as NSString)
                .draw(in: CGRect(x: 24, y: 115, width: 272, height: 250),
                      withAttributes: [.font: UIFont.systemFont(ofSize: 15)])
        }
        try await withPDFHost(file: url) { controller, host in
            let window = try XCTUnwrap(host.window)
            @MainActor func capture(_ name: String) async throws {
                try await Task.sleep(for: .milliseconds(650))
                let format = UIGraphicsImageRendererFormat()
                format.scale = 2
                let image = UIGraphicsImageRenderer(bounds: window.bounds, format: format).image { _ in
                    window.drawHierarchy(in: window.bounds, afterScreenUpdates: true)
                }
                let shot = XCTAttachment(image: image, quality: .original)
                shot.name = name
                shot.lifetime = .keepAlways
                self.add(shot)
            }
            try await capture("Reader")
            let pdf = host.pdfView
            let page = try XCTUnwrap(pdf.currentPage)
            let word = try XCTUnwrap(page.selection(for: NSRange(location: 0, length: 3)))
            let box = word.bounds(for: page)
            let point = pdf.convert(CGPoint(x: box.midX, y: box.midY), from: page)
            let scale = host.traitCollection.displayScale
            controller.dispatch(action: "reader:select:\(point.x * scale):\(point.y * scale)")
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: ""), "Ada")
            let pageFrame = pdf.convert(page.bounds(for: .cropBox), from: page)
            try await capture("Selection")
            let highlight = try XCTUnwrap(host.layer.sublayers?.compactMap { $0 as? CAShapeLayer }
                .first { $0.path?.contains(point) == true })
            XCTAssertEqual(pdf.convert(page.bounds(for: .cropBox), from: page), pageFrame)
            @MainActor func adjust(_ side: String, _ index: Int) {
                let rect = page.characterBounds(at: index)
                let hit = pdf.convert(CGPoint(x: rect.midX, y: rect.midY), from: page)
                controller.dispatch(action: "reader:adjust:\(side):\(hit.x * scale):\(hit.y * scale)")
            }
            adjust("end", 10)
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: ""), "Ada yolunda")
            adjust("start", 4)
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: ""), "yolunda")
            controller.dispatch(action: "noteTool")
            XCTAssertEqual(controller.currentState().s(path: "r.tool.mode", default: ""), "selectionNote")
            try await capture("Note")
            XCTAssertEqual(pdf.convert(page.bounds(for: .cropBox), from: page), pageFrame)
            controller.dispatch(action: "dismissTool")
            XCTAssertNil(highlight.superlayer)
            controller.dispatch(action: "zact:menu")
            XCTAssertTrue(controller.currentState().b(path: "r.menu", default: false))
            try await capture("Menu")
        }
    }

    @MainActor
    func testDrawingACropAfterZoomAndPanUsesPageCoordinates() async throws {
        let file = try makeSamplePDF(named: "draw.pdf", pageCount: 2, title: nil, author: nil)
        try await withPDFHost(file: file) { controller, host in
            controller.dispatch(action: "set:r.pdf.manual:160")
            controller.dispatch(action: "set:r.pdf.zoom:manual")
            for _ in 0..<100 where !host.pdfView.isHidden { try await Task.sleep(for: .milliseconds(25)) }
            let scale = host.traitCollection.displayScale
            func frame() throws -> CGRect {
                let projection = try XCTUnwrap(controller.currentState().value(path: "r.inkProjection") as? InkProjection)
                return CGRect(x: CGFloat(projection.left) / scale, y: CGFloat(projection.top) / scale,
                              width: CGFloat(projection.width) / scale, height: CGFloat(projection.height) / scale)
            }
            let initial = try frame()
            XCTAssertGreaterThan(initial.height, host.bounds.height)
            controller.dispatch(action: "reader:pan:-84:-126")
            let moved = try frame()
            XCTAssertLessThan(moved.minY, initial.minY)
            let expected = CGRect(x: moved.minX + moved.width * 0.2, y: moved.minY + moved.height * 0.2,
                                  width: moved.width * 0.3, height: moved.height * 0.3)
            let rect = expected.applying(CGAffineTransform(scaleX: 1 / host.bounds.width, y: 1 / host.bounds.height))
            XCTAssertTrue(CGRect(x: 0, y: 0, width: 1, height: 1).contains(rect))
            controller.dispatch(action: "pdfCropSelect")
            controller.dispatch(action: "reader:cropRect:\(rect.minX):\(rect.minY):\(rect.maxX):\(rect.maxY)")
            XCTAssertEqual(controller.currentState().s(path: "r.pdf.cropRect", default: ""), "0.200,0.200,0.500,0.500")
            XCTAssertFalse(controller.currentState().b(path: "r.pdf.cropSelect", default: true))
            controller.dispatch(action: "pdfRegionSelect")
            controller.dispatch(action: "reader:customRegion:0:0:1:1")
            let spec = try XCTUnwrap(controller.currentState().strings(path: "r.pdf.regions").first)
            let subregion = try XCTUnwrap(PdfPageRenderer.parseNormalizedRect(spec))
            XCTAssertGreaterThanOrEqual(subregion.minX, 0.199)
            XCTAssertLessThanOrEqual(subregion.maxY, 0.501)
        }
    }

    @MainActor
    func testFilteredCropSelectionAndSavedHighlightStayOnThePage() async throws {
        let file = try makeSamplePDF(named: "filtered.pdf", pageCount: 2, title: nil, author: nil)
        try await withPDFHost(file: file) { controller, host in
            let first = try XCTUnwrap(host.pdfView.currentPage)
            let word = try XCTUnwrap(first.selection(for: NSRange(location: 0, length: 4)))
            let box = word.bounds(for: first)
            controller.dispatch(action: "set:r.pdf.contrast:20")
            controller.dispatch(action: "reader:cropRect:0.05:0.04:0.60:0.50")
            XCTAssertTrue(host.pdfView.isHidden)
            let projection = try XCTUnwrap(controller.currentState().value(path: "r.inkProjection") as? InkProjection)
            let x = CGFloat(projection.left) + CGFloat(projection.width) * box.midX / 300
            let y = CGFloat(projection.top) + CGFloat(projection.height) * (1 - box.midY / 420)
            let scale = host.traitCollection.displayScale
            let hit = try XCTUnwrap(host.pdfPoints(from: CGPoint(x: x / scale, y: y / scale), to: nil))
            XCTAssertEqual(hit.start.x, box.midX, accuracy: 0.25)
            XCTAssertEqual(hit.start.y, box.midY, accuracy: 0.25)
            let scroll = try XCTUnwrap(host.subviews.compactMap { $0 as? UIScrollView }.first { !$0.isHidden })
            let image = try XCTUnwrap(scroll.subviews.compactMap { $0 as? UIImageView }.first { $0.image != nil })
            let before = try XCTUnwrap(image.image)
            controller.dispatch(action: "pdfSelect")
            controller.dispatch(action: "reader:select:\(x):\(y)")
            XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: ""), "Page")
            controller.dispatch(action: "markSelection:highlight")
            for _ in 0..<100 where image.image === before { try await Task.sleep(for: .milliseconds(20)) }
            XCTAssertFalse(image.image === before)
            XCTAssertEqual(first.annotations.count, 1)
            XCTAssertEqual(try XCTUnwrap(first.annotations.first).bounds.midY, box.midY, accuracy: 1)
            controller.dispatch(action: "resetPdfAppearance")
            XCTAssertFalse(host.pdfView.isHidden)
            XCTAssertEqual(first.annotations.count, 1)
        }
    }

    @MainActor
    func testPDFSelectionRestoresMarkedLineAfterPageTurn() async throws {
        let file = try makeSamplePDF(named: "selected.pdf", pageCount: 2, title: nil, author: nil)
        _ = try await store.importPDF(from: file)
        let suite = "Fumiha-selection-\(UUID())"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = bridge.makeViewController()
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(30))
        }
        let book = try XCTUnwrap(controller.currentState().books.first)
        controller.dispatch(action: "open:\(book.id)")

        func awaitPage(_ page: Int32) async throws {
            for _ in 0..<140 where controller.currentState().i(path: "r.inkPage", default: 0) != page {
                try await Task.sleep(for: .milliseconds(50))
            }
            XCTAssertEqual(controller.currentState().i(path: "r.inkPage", default: 0), page)
        }
        func pdfView(in view: UIView) -> PDFView? {
            if let pdf = view as? PDFView { return pdf }
            for child in view.subviews {
                if let pdf = pdfView(in: child) { return pdf }
            }
            return nil
        }
        try await awaitPage(1)
        let pdf = try XCTUnwrap(pdfView(in: window))
        let first = try XCTUnwrap(pdf.currentPage)
        let word = try XCTUnwrap(first.selection(for: NSRange(location: 0, length: 4)))
        let box = word.bounds(for: first)
        let center = pdf.convert(CGPoint(x: box.midX, y: box.midY), from: first)
        let scale = pdf.traitCollection.displayScale
        controller.dispatch(action: "pdfSelect")
        controller.dispatch(action: "reader:select:\(center.x * scale):\(center.y * scale)")
        for _ in 0..<100 where controller.currentState().s(path: "r.tool.mode", default: "") != "selection" {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertEqual(controller.currentState().s(path: "r.tool.text", default: ""), "Page")
        controller.dispatch(action: "markSelection:underline")
        XCTAssertEqual(first.annotations.count, 1)
        controller.dispatch(action: "turn:1")
        try await awaitPage(2)
        XCTAssertTrue(try XCTUnwrap(pdf.currentPage).annotations.isEmpty)
        controller.dispatch(action: "turn:-1")
        try await awaitPage(1)
        XCTAssertEqual(first.annotations.count, 1)
        XCTAssertEqual(try XCTUnwrap(first.annotations.first).bounds.midY, box.midY, accuracy: 1)

        let row = try XCTUnwrap(controller.currentState().list(path: "r.annotations").first as? ReaderResult)
        controller.dispatch(action: "annotationInspect:\(row.id)")
        controller.dispatch(action: "markSelection:wavy")
        XCTAssertEqual(first.annotations.count, 1)
        let wave = try XCTUnwrap(first.annotations.first?.paths?.first)
        XCTAssertEqual(wave.bounds.width, box.width, accuracy: 1)
        XCTAssertGreaterThan(wave.bounds.height, 0)
        controller.dispatch(action: "annotationDelete:\(row.id)")
        XCTAssertTrue(first.annotations.isEmpty)
    }

    @MainActor
    func testFlowSpeechFollowsTextWithoutChangingSavedHighlights() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 460))
        let html = "<p>Listen.</p><p style='margin-top:1200px'><b>Listen.</b> Read on.</p>"
        let chapter = FlowChapter(index: 0, title: "A", html: html, plainText: "Listen.\n\nListen. Read on.",
                                  baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "Demo", author: "", language: "en", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "speech", style: .default)
        view.setMarks([.init(CatalogAnnotationRecord(id: "note", fields: ["text": "Read on.", "style": "underline"]))])
        view.setSpeech(.init(spokenText: "Listen.", offset: 9))
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        let result = try await view.webView.callAsyncJavaScript("""
            const range = Array.from(CSS.highlights.get('fumiha-speech'))[0];
            return range.startContainer.parentElement.tagName + ':' + range.toString();
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(result as? String, "B:Listen.")
        view.setSpeech(nil)
        let saved = try await view.webView.callAsyncJavaScript("""
            return !CSS.highlights.has('fumiha-speech') &&
                Array.from(CSS.highlights.get('fumiha-underline'))[0].toString() === 'Read on.';
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(saved as? Bool, true)
    }

    @MainActor
    func testFlowLinePassesToTheNextSentenceAndEndsUnderIt() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 460))
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>Listen now. Read on.</p>", plainText: "Listen now. Read on.",
                                  baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "Demo", author: "", language: "en", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "line", style: .default)
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        view.setSpeech(.init(spokenText: "Listen now.", offset: 0), flows: true)
        view.setSpeech(.init(spokenText: "Read on.", offset: 12), flows: true)
        view.finishSweeps()
        let line = try await view.webView.callAsyncJavaScript(
            "return Array.from(CSS.highlights.get('fumiha-speech')).map(r => r.toString()).join('|');",
            arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(line as? String, "Read on.")
    }

    @MainActor
    func testANewMarkIsWholeOnceItsDrawingIsEnded() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 460))
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>Listen now. Read on.</p>", plainText: "Listen now. Read on.",
                                  baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "Demo", author: "", language: "en", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "sweep", style: .default)
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        view.setMarks([.init(CatalogAnnotationRecord(id: "new", fields: ["text": "Read on.", "style": "underline"]))], made: "new")
        view.finishSweeps()
        let mark = try await view.webView.callAsyncJavaScript(
            "return Array.from(CSS.highlights.get('fumiha-underline')).map(r => r.toString()).join('|');",
            arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(mark as? String, "Read on.")
    }

    func testAMarkOnAPdfGoesFromLineToLine() {
        let lines = [CGRect(x: 10, y: 0, width: 40, height: 10), CGRect(x: 0, y: 12, width: 100, height: 10)]
        XCTAssertEqual(SweepClock.pieces(of: lines, from: 0, to: 0.5),
                       [lines[0], CGRect(x: 0, y: 12, width: 30, height: 10)])
        XCTAssertEqual(SweepClock.pieces(of: lines, from: 0.5, to: 1), [CGRect(x: 30, y: 12, width: 70, height: 10)])
        XCTAssertEqual(SweepClock.pieces(of: lines, from: 0, to: 1), lines)
        XCTAssertTrue(SweepClock.pieces(of: lines, from: 1, to: 1).isEmpty)
        XCTAssertTrue(SweepClock.comesAfter([lines[0]], now: [lines[1]]))
        XCTAssertFalse(SweepClock.comesAfter([lines[1]], now: [lines[0]]))
    }

    @MainActor
    func testFlowChapterFromFilePaginatesAcrossScreens() async throws {
        let dir = tempRoot.appending(path: "flow-file")
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let file = dir.appending(path: "ch1.xhtml")
        let paragraphs = (0..<40)
            .map { _ in "<p>The morning ferry left the pier while the gulls followed it across the water.</p>" }
            .joined()
        try ("""
            <?xml version="1.0" encoding="utf-8"?>
            <!DOCTYPE html>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter 1</title></head>
            <body><h2>Chapter 1</h2>\(paragraphs)</body></html>
            """)
            .write(to: file, atomically: true, encoding: .utf8)
        let chapter = FlowChapter(index: 0, title: "A", html: "", plainText: "",
                                  baseURL: dir, fileURL: file)
        let book = FlowBook(title: "Demo", author: "", language: "en", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: dir)
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 393, height: 700))
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "file", style: .default)
        for _ in 0..<200 where view.pageCount <= 1 { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertGreaterThan(view.pageCount, 1)
    }

    /// A selection reports how far down the page it reaches, so the tools can stay off its end handle.
    @MainActor
    func testFlowSelectionReportsItsBottom() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>kitap bir satır</p>",
                                  plainText: "kitap bir satır", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "tr", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        var selection: (String, Int32, CGFloat)?
        view.onSelectionChange = { text, offset, bottom in selection = (text, offset, bottom) }
        view.load(book: book, chapterIndex: 0, cacheKey: "bottom", style: .default)
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        _ = try await view.webView.evaluateJavaScript("""
            const range = document.createRange();
            range.selectNodeContents(document.querySelector('p'));
            window.getSelection().addRange(range);
            """)
        for _ in 0..<100 where selection == nil { try await Task.sleep(for: .milliseconds(10)) }
        let (text, _, bottom) = try XCTUnwrap(selection)
        XCTAssertEqual(text, "kitap bir satır")
        let lineBottom = try await view.webView.evaluateJavaScript("""
            const probe = document.createRange();
            probe.selectNodeContents(document.querySelector('p'));
            probe.getBoundingClientRect().bottom;
            """) as? Double
        XCTAssertEqual(Double(bottom), try XCTUnwrap(lineBottom), accuracy: 2)
    }

    /// A selection dragged past the screen edge scrolls freely; the page only settles afterwards.
    @MainActor
    func testFlowPageSettlesAfterAScrollDragEndsNotDuringIt() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 500))
        let paragraphs = (0..<40)
            .map { _ in "<p>The morning ferry left the pier while the gulls followed it across the water.</p>" }
            .joined()
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>Start.</p>\(paragraphs)",
                                  plainText: "", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "en", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "settle", style: .default)
        for _ in 0..<200 where view.pageCount <= 1 { try await Task.sleep(for: .milliseconds(25)) }
        // The 400 ms fallback layout is the last thing that moves the page on its own.
        try await Task.sleep(for: .milliseconds(900))
        let start = try await view.webView.evaluateJavaScript("window.scrollX") as? Double
        XCTAssertEqual(try XCTUnwrap(start), 0, accuracy: 1)

        // Half a screen along, as a handle drag near the edge leaves it: it must not snap back
        // while the finger is still down.
        _ = try await view.webView.evaluateJavaScript("window.scrollTo(window.innerWidth / 2, 0)")
        try await Task.sleep(for: .milliseconds(60))
        let during = try await view.webView.evaluateJavaScript("window.scrollX") as? Double
        XCTAssertEqual(try XCTUnwrap(during), 180, accuracy: 2)

        // Left alone, it settles on the nearer screen.
        for _ in 0..<100 where view.pageIndex != 1 { try await Task.sleep(for: .milliseconds(10)) }
        let after = try await view.webView.evaluateJavaScript("window.scrollX") as? Double
        XCTAssertEqual(try XCTUnwrap(after), 360, accuracy: 2)
        XCTAssertEqual(view.pageIndex, 1)

        // A page turn still works with nothing being dragged.
        switch view.turn(by: -1) {
        case .turned: break
        default: XCTFail("the chapter has no previous screen")
        }
        let turned = try await view.webView.evaluateJavaScript("window.scrollX") as? Double
        XCTAssertEqual(try XCTUnwrap(turned), 0, accuracy: 1)
    }

    /// A tap that closes a selection closes the tools with it; with nothing selected it turns the page.
    @MainActor
    func testFlowTapClosesSelectionInsteadOfTurningThePage() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>kitap bir satır</p>",
                                  plainText: "kitap bir satır", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "tr", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        var taps = 0
        var cleared = 0
        view.onTap = { _, _ in taps += 1 }
        view.onSelectionChange = { text, _, _ in if text.isEmpty { cleared += 1 } }
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "tap", style: .default)
        for _ in 0..<200 where view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        _ = try await view.webView.evaluateJavaScript("""
            const range = document.createRange();
            range.selectNodeContents(document.querySelector('p'));
            window.getSelection().addRange(range);
            """)
        try await Task.sleep(for: .milliseconds(100))

        _ = try await view.webView.evaluateJavaScript("document.body.click()")
        for _ in 0..<100 where cleared == 0 { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertGreaterThan(cleared, 0)
        XCTAssertEqual(taps, 0, "a tap that closed a selection must not turn the page")

        // With nothing selected the same tap is a page turn again.
        _ = try await view.webView.evaluateJavaScript("""
            window.getSelection().removeAllRanges();
            document.body.click();
            """)
        for _ in 0..<100 where taps == 0 { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(taps, 1)
    }

    /// The lock screen card carries the book's cover when there is one.
    func testNowPlayingInfoCarriesArtworkOnlyWhenThereIsOne() {
        let artwork = MPMediaItemArtwork(boundsSize: CGSize(width: 10, height: 10)) { _ in UIImage() }
        let withCover = BookSpeaker.nowPlayingInfo(title: "A", page: 1, pages: 2, rate: 1, artwork: artwork)
        XCTAssertNotNil(withCover[MPMediaItemPropertyArtwork] as? MPMediaItemArtwork)
        let without = BookSpeaker.nowPlayingInfo(title: "A", page: 1, pages: 2, rate: 1, artwork: nil)
        XCTAssertNil(without[MPMediaItemPropertyArtwork])
    }

    /// Reading a book with a cover puts that cover on the now playing card.
    func testAWordWithoutABoxKeepsItsPlaceInTheLine() {
        func word(_ at: Int, _ length: Int, _ x: Double, _ width: Double) -> PageWords.Word {
            .init(range: NSRange(location: at, length: length), box: CGRect(x: x, y: 0.5, width: width, height: 0.02))
        }
        // "them company. So Mara did": Vision gave no box for "So" and none for "did".
        let line = PageWords.Line(text: "them company. So Mara did", box: CGRect(x: 0.1, y: 0.5, width: 0.5, height: 0.02),
                                  words: [word(0, 4, 0.1, 0.05), word(5, 8, 0.16, 0.1), word(17, 4, 0.31, 0.05)])
        let words = line.wordsWithGapsFilled
        XCTAssertEqual(words.map { (line.text as NSString).substring(with: $0.range) }, ["them", "company.", "So", "Mara", "did"])
        XCTAssertEqual(words[2].box.minX, 0.26, accuracy: 0.001)
        XCTAssertEqual(words[2].box.maxX, 0.31, accuracy: 0.001)
        XCTAssertEqual(words[4].box.maxX, 0.6, accuracy: 0.001)
        // A line with every box is left as it is.
        let whole = PageWords.Line(text: "So it", box: line.box, words: [word(0, 2, 0.1, 0.02), word(3, 2, 0.13, 0.02)])
        XCTAssertEqual(whole.wordsWithGapsFilled.count, 2)
    }

    func testAMarkOnAJustifiedLineIsOnePiece() {
        let words = [CGRect(x: 10, y: 100, width: 20, height: 12), CGRect(x: 36, y: 100, width: 30, height: 12),
                     CGRect(x: 71, y: 101, width: 25, height: 11), CGRect(x: 10, y: 84, width: 40, height: 12)]
        XCTAssertEqual(PDFTextTarget.joinedByLine(words),
                       [CGRect(x: 10, y: 100, width: 86, height: 12), CGRect(x: 10, y: 84, width: 40, height: 12)])
        // The same height in the next column is another line.
        let columns = [CGRect(x: 10, y: 100, width: 100, height: 12), CGRect(x: 150, y: 100, width: 100, height: 12)]
        XCTAssertEqual(PDFTextTarget.joinedByLine(columns), columns)
        // Lines that run downwards stay as they are.
        let upright = [CGRect(x: 100, y: 50, width: 12, height: 200), CGRect(x: 60, y: 50, width: 12, height: 200)]
        XCTAssertEqual(PDFTextTarget.joinedByLine(upright), upright)
    }

    @MainActor
    func testReadingPublishesTheCoverToNowPlaying() async throws {
        let suiteName = "fumiha.test.artwork.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { defaults.removePersistentDomain(forName: suiteName) }
        let cover = UIGraphicsImageRenderer(size: CGSize(width: 300, height: 420)).image { context in
            UIColor.systemBlue.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 300, height: 420))
        }
        let data = try XCTUnwrap(cover.jpegData(compressionQuality: 0.9))
        let speaker = BookSpeaker(defaults: defaults)
        let source = StaticBookTextSource { _ in "One sentence to read aloud." }
        speaker.start(source: source, page: 1, pages: 1, title: "Covered",
                      artwork: .init(key: "artwork-test") { data })
        var found: MPMediaItemArtwork?
        for _ in 0..<120 {
            if let info = MPNowPlayingInfoCenter.default().nowPlayingInfo,
               let artwork = info[MPMediaItemPropertyArtwork] as? MPMediaItemArtwork {
                found = artwork
                break
            }
            try await Task.sleep(for: .milliseconds(25))
        }
        // The system asks for the picture on a queue of its own, never on the main one.
        nonisolated(unsafe) let artwork = try XCTUnwrap(found)
        let drawn = await Task.detached {
            artwork.image(at: CGSize(width: 100, height: 140)) != nil
        }.value
        XCTAssertTrue(drawn)
        speaker.stop()
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }

    @MainActor
    func testFlowSelectionHighlightsTheCorrectOccurrenceAcrossTextNodes() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let chapter = FlowChapter(index: 0, title: "A", html: "<p>kitap 📚 <em>ki</em>tap</p>",
                                  plainText: "kitap 📚 kitap", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "tr", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        var selection: (String, Int32)?
        view.onSelectionChange = { text, offset, _ in selection = (text, offset) }
        view.load(book: book, chapterIndex: 0, cacheKey: "flow", style: .default)
        for _ in 0..<200 where view.webView.isLoading {
            try await Task.sleep(for: .milliseconds(25))
        }
        _ = try await view.webView.evaluateJavaScript("""
            const range = document.createRange();
            range.setStart(document.querySelector('em').firstChild, 0);
            range.setEnd(document.querySelector('p').lastChild, 3);
            window.getSelection().addRange(range);
            """)
        for _ in 0..<100 where selection == nil { try await Task.sleep(for: .milliseconds(10)) }
        let (quote, offset) = try XCTUnwrap(selection)
        XCTAssertEqual(quote, "kitap")
        XCTAssertEqual(Int(offset), "kitap 📚 ".utf16.count)
        view.clearSelection()
        let record = CatalogAnnotationRecord(id: "test", fields: ["text": quote, "flowOffset": offset, "hlc": 2])
        view.setMarks([FlowWebReaderView.Mark(record)])
        let result = try await view.webView.callAsyncJavaScript("""
            const mark = Array.from(CSS.highlights.get('fumiha-2'))[0];
            return mark.startContainer.parentElement.tagName + ':' + mark.toString();
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(result as? String, "EM:kitap")
        view.setMarks([])
        let cleared = try await view.webView.callAsyncJavaScript("return !CSS.highlights.has('fumiha-2')",
                                                                arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(cleared as? Bool, true)
    }

    @MainActor
    func testFlowChapterIsLaidOutInPagesAndTurnedInside() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let body = (1...60).map { "<p>Paragraph \($0) of a chapter long enough to need several pages on a phone.</p>" }.joined()
        let chapter = FlowChapter(index: 0, title: "A", html: "<html><head></head><body>\(body)</body></html>",
                                  plainText: "", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "en", chapters: [chapter, chapter],
                            toc: [], coverData: nil, ownVertical: false, cacheDir: nil)
        var pages: (index: Int, count: Int)?
        view.onPages = { pages = ($0, $1) }
        view.layoutIfNeeded()
        XCTAssertEqual(view.turn(by: 1), .waiting)
        view.load(book: book, chapterIndex: 0, cacheKey: "pages", style: .default)
        for _ in 0..<200 where pages == nil || view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        let count = try XCTUnwrap(pages).count
        XCTAssertGreaterThan(count, 2)
        XCTAssertEqual(pages?.index, 0)

        // The page is as wide as the view, so a tap lands where the finger did.
        let width = try await view.webView.evaluateJavaScript("window.innerWidth") as? Double
        XCTAssertEqual(width, 360)
        var tap: CGPoint?
        view.onTap = { point, _ in tap = point }
        _ = try await view.webView.evaluateJavaScript("""
            document.body.dispatchEvent(new MouseEvent('click', {bubbles: true, clientX: innerWidth / 2, clientY: innerHeight / 4})); 0
            """)
        for _ in 0..<100 where tap == nil { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(try XCTUnwrap(tap).x, 180, accuracy: 1)
        XCTAssertEqual(try XCTUnwrap(tap).y, 160, accuracy: 1)

        XCTAssertEqual(view.turn(by: -1), .edge)
        XCTAssertEqual(view.turn(by: 1), .turned)
        let whole = try await view.webView.callAsyncJavaScript("""
            const lines = Array.from(document.querySelectorAll('p')).flatMap(p => Array.from(p.getClientRects()));
            return scrollX === innerWidth && lines.every(r => r.top >= 0 && r.bottom <= innerHeight);
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(whole as? Bool, true)
        for _ in 2..<count { XCTAssertEqual(view.turn(by: 1), .turned) }
        XCTAssertEqual(view.turn(by: 1), .edge)
        XCTAssertEqual(pages?.index, count - 1)
        let last = try await view.webView.evaluateJavaScript("scrollX / innerWidth") as? Double
        XCTAssertEqual(last, Double(count - 1))

        // Turning back into a chapter shows its last page.
        pages = nil
        view.opensNextChapterAtEnd = true
        view.load(book: book, chapterIndex: 1, cacheKey: "pages", style: .default)
        for _ in 0..<200 where pages == nil || view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertEqual(pages?.index, count - 1)
        XCTAssertEqual(view.turn(by: -1), .turned)
    }

    @MainActor
    func testFlowChapterInVerticalLinesTurnsDownwards() async throws {
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        let body = (1...60).map { "<p>縦書きの段落 \($0) は、何ページにもわたる長さの章をつくります。</p>" }.joined()
        let chapter = FlowChapter(index: 0, title: "A", html: "<html><head></head><body>\(body)</body></html>",
                                  plainText: "", baseURL: nil, fileURL: nil)
        let book = FlowBook(title: "A", author: "", language: "ja", chapters: [chapter],
                            toc: [], coverData: nil, ownVertical: true, cacheDir: nil)
        let style = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24, align: "left",
            hyphenate: false, indent: 0, paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false,
            background: "paper", night: false, verticalRTL: true)
        var pages: (index: Int, count: Int)?
        view.onPages = { pages = ($0, $1) }
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: 0, cacheKey: "vertical", style: style)
        for _ in 0..<200 where pages == nil || view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertGreaterThan(try XCTUnwrap(pages).count, 1)
        XCTAssertEqual(view.turn(by: 1), .turned)
        let whole = try await view.webView.callAsyncJavaScript("""
            const lines = Array.from(document.querySelectorAll('p')).flatMap(p => Array.from(p.getClientRects()));
            return scrollY === innerHeight && scrollX === 0 && lines.every(r => r.left >= 0 && r.right <= innerWidth);
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(whole as? Bool, true)
    }

    @MainActor
    func testSettingsFromTheLibraryStaysOutOfTheLastBook() async throws {
        let url = try makeSamplePDF(named: "last.pdf", pageCount: 3, title: nil, author: nil)
        _ = try await store.importPDF(from: url)
        let suite = "fumiha.test.settings.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let id = try XCTUnwrap(controller.currentState().books.first).id
        controller.dispatch(action: "open:\(id)")
        XCTAssertEqual(controller.currentState().s(path: "screen", default: ""), "reader")
        controller.dispatch(action: "libDirect")
        XCTAssertEqual(controller.currentState().s(path: "screen", default: ""), "library")
        controller.dispatch(action: "go:settings")
        XCTAssertEqual(controller.currentState().s(path: "screen", default: ""), "settings")
        controller.dispatch(action: "back")
        XCTAssertEqual(controller.currentState().s(path: "screen", default: ""), "library")

        // A tap that turns the page is told from one spent on the menu, on the book's last page too.
        controller.dispatch(action: "open:\(id)")
        controller.dispatch(action: "jump:3")
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zact:next"), 1)
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zact:prev"), -1)
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zact:menu"), 0)
        controller.dispatch(action: "zact:menu")
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zone:5"), 0)
    }

    @MainActor
    func testDictionaryStoreTsvAndStarDictLookupAndRemoval() throws {
        let dictStore = DictionaryStore(root: tempRoot)

        // TSV import + lookup
        let tsvURL = tempRoot.appending(path: "sample.tsv")
        try "uyku\tDış uyaranlara karşı bilincin kapandığı dinlenme durumu.\nkitap\tCiltli veya ciltsiz basılı yapraklar bütünü.".write(
            to: tsvURL,
            atomically: true,
            encoding: .utf8
        )
        let tsvSource = try dictStore.importFiles([tsvURL])
        let hit = dictStore.lookup(term: "Uyku!", preferredSourceId: tsvSource.id)
        XCTAssertTrue(hit.definition.contains("dinlenme durumu"))
        XCTAssertEqual(hit.sources.count, 1)

        // StarDict ZIP import + binary idx lookup
        let dictPayload = Data("Bir kimsenin kendini geliştirmesi.".utf8)
        var idx = Data("erudition".utf8)
        idx.append(0)
        var offBE = UInt32(0).bigEndian
        var lenBE = UInt32(dictPayload.count).bigEndian
        idx.append(Data(bytes: &offBE, count: 4))
        idx.append(Data(bytes: &lenBE, count: 4))
        let ifo = Data("StarDict's dict ifo file\nversion=2.4.2\nbookname=Mini StarDict\nwordcount=1\nidxfilesize=\(idx.count)\n".utf8)
        let zipData = ZipArchive.createStoredArchive(entries: [
            ("mini.ifo", ifo),
            ("mini.idx", idx),
            ("mini.dict", dictPayload),
        ])
        let zipURL = tempRoot.appending(path: "mini-stardict.zip")
        try zipData.write(to: zipURL)
        let starSource = try dictStore.importFiles([zipURL])
        XCTAssertEqual(starSource.name, "Mini StarDict")

        let starHit = dictStore.lookup(term: "erudition", preferredSourceId: starSource.id)
        XCTAssertEqual(starHit.definition, "Bir kimsenin kendini geliştirmesi.")
        XCTAssertEqual(dictStore.sources().count, 2)

        let reopened = DictionaryStore(root: tempRoot)
        XCTAssertEqual(reopened.lookup(term: "erudition", preferredSourceId: starSource.id).definition, starHit.definition)
        try reopened.remove(id: tsvSource.id)
        XCTAssertEqual(dictStore.sources().map(\.id), [starSource.id])

        let manifest = tempRoot.appending(path: "dictionaries/manifest.json")
        let unreadable = Data("truncated".utf8)
        try unreadable.write(to: manifest)
        XCTAssertThrowsError(try reopened.importFiles([tsvURL]))
        XCTAssertEqual(try Data(contentsOf: manifest), unreadable)
    }

    func testDictionaryRejectsOutOfRangeIndex() throws {
        let data = ZipArchive.createStoredArchive(entries: [
            ("book.ifo", Data("bookname=Broken\nidxoffsetbits=64\n".utf8)),
            ("book.idx", Data([65, 0] + Array(repeating: 255, count: 8) + [0, 0, 0, 1])),
            ("book.dict", Data("X".utf8)),
        ])
        let url = tempRoot.appending(path: "out-of-range.zip")
        try data.write(to: url)
        let dictionaries = DictionaryStore(root: tempRoot)
        XCTAssertThrowsError(try dictionaries.importFiles([url]))
        XCTAssertTrue(dictionaries.sources().isEmpty)
    }

    /// A page has its place before its picture; only the picture lets a waiting cover go.
    @MainActor
    func testAPdfPageIsDrawnOnlyOnceItsPictureCoversIt() async throws {
        let document = try XCTUnwrap(PDFDocument(url: makeSamplePDF(named: "drawn.pdf", pageCount: 2, title: nil, author: nil)))
        let page = try XCTUnwrap(document.page(at: 0))
        let view = PDFView(frame: CGRect(x: 0, y: 0, width: 390, height: 600))
        XCTAssertFalse(view.hasDrawn(page))
        view.displayMode = .singlePage
        view.usePageViewController(true)
        view.autoScales = true
        view.document = document
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        let root = UIViewController()
        root.view.addSubview(view)
        window.rootViewController = root
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        for _ in 0..<100 where !view.hasDrawn(page) { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertTrue(view.hasDrawn(page))
    }

    func testADictionaryImportTellsEachPercentOnceAndForwards() throws {
        let tsv = tempRoot.appending(path: "big.tsv")
        try (0..<5_000).map { "word\($0)\tmeaning \($0)" }.joined(separator: "\n").write(to: tsv, atomically: true, encoding: .utf8)
        var told: [Int] = []
        _ = try DictionaryStore(root: tempRoot).importFiles([tsv]) { told.append($0) }
        XCTAssertEqual(told, Array(1...95))

        var index = Data()
        for number in 0..<2_000 {
            index.append(Data("w\(number)".utf8))
            index.append(contentsOf: [0, 0, 0, 0, 0, 0, 0, 0, 1])
        }
        let zip = tempRoot.appending(path: "big.zip")
        try ZipArchive.createStoredArchive(entries: [
            ("book.ifo", Data("StarDict's dict ifo file\nbookname=Big\n".utf8)), ("book.idx", index), ("book.dict", Data("X".utf8)),
        ]).write(to: zip)
        told = []
        _ = try DictionaryStore(root: tempRoot).importFiles([zip]) { told.append($0) }
        XCTAssertEqual(told, told.sorted())
        XCTAssertEqual(Set(told).count, told.count)
        XCTAssertEqual(told.first, 5)
        XCTAssertEqual(told.last, 95)

        let turkish = try XCTUnwrap(Bundle.main.path(forResource: "tr", ofType: "lproj").flatMap(Bundle.init(path:)))
        XCTAssertEqual(String(localized: "Importing dictionary (\(34)%)…", bundle: turkish), "Sözlük içe aktarılıyor (%34)…")
    }

    @MainActor
    func testCalibreAndDictionaryActionsUseSharedDialogState() throws {
        let tsv = tempRoot.appending(path: "local.tsv")
        try "kitap\tbook".write(to: tsv, atomically: true, encoding: .utf8)
        let dictionaries = DictionaryStore(root: store.root)
        let added = try dictionaries.importFiles([tsv])
        let suite = "fumiha.dialogs.\(UUID())"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        controller.dispatch(action: "openCalibre")
        XCTAssertTrue(controller.calibreState.visible)
        controller.updateCalibreState(next: CalibreDialogState(
            visible: true, address: "bad address", username: "user", password: "temporary", feed: nil,
            busy: false, canGoBack: false, status: .none, detailMessage: ""))
        controller.dispatch(action: "calibreConnect")
        XCTAssertEqual(controller.calibreState.status, .invalidAddress)
        controller.dispatch(action: "calibreClose")
        XCTAssertFalse(controller.calibreState.visible)
        XCTAssertTrue(controller.calibreState.password.isEmpty)

        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.tool.mode": "selection", "r.tool.text": "kitap"]))
        controller.dispatch(action: "dictionarySource:\(added.id)")
        XCTAssertEqual(controller.currentState().s(path: "r.tool.definition", default: ""), "book")
        controller.dispatch(action: "dismissTool")
        controller.dispatch(action: "dictionaryRemoveRequest:\(added.id)")
        controller.dispatch(action: "dictionaryRemoveCancel")
        XCTAssertEqual(dictionaries.sources().count, 1)
        controller.dispatch(action: "dictionaryRemoveRequest:\(added.id)")
        controller.dispatch(action: "dictionaryRemoveConfirm")
        XCTAssertTrue(dictionaries.sources().isEmpty)
        XCTAssertTrue(controller.currentState().list(path: "dictionarySources").isEmpty)
    }

    func testCalibreClientParsesOpdsAtomFeedOffline() throws {
        let atomXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <title>Ev Kütüphanesi</title>
          <link rel="search" type="application/atom+xml" href="/opds/search/{searchTerms}"/>
          <link rel="next" type="application/atom+xml" href="/opds/books?offset=20"/>
          <entry>
            <title>Yazarlara Göre</title>
            <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/opds/authors"/>
          </entry>
          <entry>
            <title>Deneme Romanı</title>
            <author><name>Örnek Yazar</name></author>
            <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/get/epub/42"/>
            <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/get/pdf/42"/>
          </entry>
        </feed>
        """
        let root = try CalibreClient.validateRootAddress("http://192.168.1.10:8080")
        let feed = try CalibreClient.parseAtomFeed(data: Data(atomXml.utf8), feedURL: root, rootURL: root)
        XCTAssertEqual(feed.title, "Ev Kütüphanesi")
        XCTAssertEqual(feed.nextUrl, "http://192.168.1.10:8080/opds/books?offset=20")
        XCTAssertEqual(feed.searchTemplate, "http://192.168.1.10:8080/opds/search/{searchTerms}")
        XCTAssertEqual(
            CalibreClient.searchURL(for: feed, query: "roman deneme", rootURL: root)?.absoluteString,
            "http://192.168.1.10:8080/opds/search/roman%20deneme"
        )
        XCTAssertEqual(feed.entries.count, 2)
        XCTAssertEqual(feed.entries[0].catalogUrl, "http://192.168.1.10:8080/opds/authors")
        XCTAssertEqual(feed.entries[1].author, "Örnek Yazar")
        XCTAssertEqual(feed.entries[1].downloads.map(\.format), [.epub, .pdf])
    }

    func testCalibreAuthenticationStaysOnServerAndRequiresTLSForBasic() throws {
        let https = try CalibreClient.validateRootAddress("https://books.example.org")
        let http = try CalibreClient.validateRootAddress("http://books.example.org:8080")
        func challenge(_ server: URL, _ method: String) -> URLProtectionSpace {
            URLProtectionSpace(host: server.host!, port: server.port ?? 443, protocol: server.scheme,
                               realm: "books", authenticationMethod: method)
        }
        XCTAssertTrue(CalibreClient.acceptsChallenge(challenge(https, NSURLAuthenticationMethodHTTPBasic), server: https))
        XCTAssertFalse(CalibreClient.acceptsChallenge(challenge(http, NSURLAuthenticationMethodHTTPBasic), server: http))
        XCTAssertTrue(CalibreClient.acceptsChallenge(challenge(http, NSURLAuthenticationMethodHTTPDigest), server: http))
        let other = try CalibreClient.validateRootAddress("https://other.example.org")
        XCTAssertFalse(CalibreClient.acceptsChallenge(challenge(other, NSURLAuthenticationMethodHTTPBasic), server: https))
        XCTAssertFalse(CalibreClient.sameOrigin(try XCTUnwrap(URL(string: "https://user@books.example.org/")), https))
        XCTAssertTrue(CalibreClient.sameOrigin(try XCTUnwrap(URL(string: "https://books.example.org:443/")), https))
    }

    func testCalibreKeepsLinksAndSearchOnConfiguredServer() throws {
        let root = try CalibreClient.validateRootAddress("https://books.example.org/opds/")
        XCTAssertEqual(root.path, "/opds")
        XCTAssertThrowsError(try CalibreClient.validateRootAddress("http://reader@books.example.org"))
        let xml = """
        <feed><title>Local</title>
          <link rel="next" href="https://other.example.org/page"/>
          <link rel="previous" href="http://books.example.org/opds/previous"/>
          <link rel="search" href="/opds/search/{searchTerms}"/>
          <entry><title>A | B</title>
            <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/books/1.pdf"/>
            <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="https://other.example.org/2.pdf"/>
          </entry>
        </feed>
        """
        let feed = try CalibreClient.parseAtomFeed(data: Data(xml.utf8), feedURL: root, rootURL: root)
        XCTAssertNil(feed.nextUrl)
        XCTAssertNil(feed.previousUrl)
        XCTAssertEqual(feed.entries.first?.downloads.count, 1)
        XCTAssertEqual(CalibreClient.searchURL(for: feed, query: "A/B & C", rootURL: root)?.absoluteString,
                       "https://books.example.org/opds/search/A%2FB%20%26%20C")
    }

    @MainActor
    func testTranslationIgnoresStaleResultsAndCancelsPendingRequest() async throws {
        let translator = IosTranslator()
        func request(_ text: String) -> IosTranslator.Request {
            .init(text: text, source: Locale.Language(identifier: "en"),
                  target: Locale.Language(identifier: "tr"), prepareModel: false)
        }
        func start(_ next: IosTranslator.Request) async throws -> Task<IosTranslationResult, Never> {
            let task = Task { await translator.submit(next) }
            for _ in 0..<100 where translator.request?.id != next.id {
                try await Task.sleep(for: .milliseconds(5))
            }
            XCTAssertEqual(translator.request?.id, next.id)
            return task
        }
        let old = request("first")
        let new = request("second")
        let first = try await start(old)
        let second = try await start(new)
        translator.finish(old.id, result: .ready("stale"))
        XCTAssertEqual(translator.request?.id, new.id)
        translator.finish(new.id, result: .ready("ikinci"))
        let discarded = await first.value
        let translated = await second.value
        XCTAssertEqual(discarded, .empty)
        XCTAssertEqual(translated, .ready("ikinci"))
        let third = try await start(request("third"))
        third.cancel()
        let cancelled = await third.value
        XCTAssertEqual(cancelled, .empty)
        XCTAssertNil(translator.request)
    }

    @MainActor
    func testTranslationStateHandlesSameLanguageEmptyAndSwap() async throws {
        let suiteName = "fumiha.test.tr.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let translator = IosTranslator()
        let emptyRes = await translator.translate(text: "   ", sourceCode: "en", targetCode: "tr", allowDownload: false)
        XCTAssertEqual(emptyRes, .empty)
        let sameRes = await translator.translate(text: "Hello", sourceCode: "tr", targetCode: "tr", allowDownload: false)
        XCTAssertEqual(sameRes, .sameLang)

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(bridge) {} }
        bridge.controller.dispatch(action: "translateLang:src:ja")
        bridge.controller.dispatch(action: "translateLang:dst:en")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.translate.src", default: ""), "ja")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.translate.dst", default: ""), "en")
        bridge.controller.dispatch(action: "translateSwap")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.translate.src", default: ""), "en")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.translate.dst", default: ""), "ja")
    }

    func testALanguagePackWaitsForWifiOnlyWhereThatWasAskedFor() {
        XCTAssertEqual(PackRoute.over(wifiOnly: true, online: true, wifi: true, waited: false), .open)
        XCTAssertEqual(PackRoute.over(wifiOnly: false, online: true, wifi: false, waited: false), .open)
        XCTAssertEqual(PackRoute.over(wifiOnly: true, online: true, wifi: false, waited: false), .wifi)
        XCTAssertEqual(PackRoute.over(wifiOnly: true, online: false, wifi: false, waited: true), .wifi)
        XCTAssertEqual(PackRoute.over(wifiOnly: true, online: false, wifi: true, waited: false), .offline)
        XCTAssertEqual(PackRoute.over(wifiOnly: false, online: false, wifi: false, waited: true), .offline)
    }

    @MainActor
    func testUncompressedAndCompressedCbrArchive() async throws {
        // Minimal 1x1 PNG image bytes.
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 24, height: 24))
        let png = renderer.image { ctx in
            UIColor.systemBlue.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 24, height: 24))
        }.pngData()!

        let rar4Header: [UInt8] = [0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00]
        func makeRar4Entry(name: String, payload: Data, method: UInt8) -> Data {
            let nameData = Data(name.utf8)
            let headSize = UInt16(32 + nameData.count)
            var h = Data(count: Int(headSize))
            h[0] = 0; h[1] = 0
            h[2] = 0x74 // file header
            h[3] = 0x00; h[4] = 0x80 // LONG_BLOCK
            h[5] = UInt8(headSize & 0xFF); h[6] = UInt8((headSize >> 8) & 0xFF)
            var packSize = UInt32(payload.count).littleEndian
            withUnsafeBytes(of: &packSize) { raw in h.replaceSubrange(7..<11, with: raw) }
            h[25] = method
            var ns = UInt16(nameData.count).littleEndian
            withUnsafeBytes(of: &ns) { raw in h.replaceSubrange(26..<28, with: raw) }
            h.replaceSubrange(32..<Int(headSize), with: nameData)
            var out = h
            out.append(payload)
            return out
        }

        var storedCbr = Data(rar4Header)
        storedCbr.append(makeRar4Entry(name: "page01.png", payload: png, method: 0x30))
        let cbrURL = tempRoot.appending(path: "comic.cbr")
        try storedCbr.write(to: cbrURL)

        let opened = try BookDocumentLoader.open(url: cbrURL, format: .cbr, fallbackTitle: "Comic")
        XCTAssertEqual(opened.pageCount, 1)
        XCTAssertTrue(opened.isFixedLayout)
        if case let .cbr(book) = opened {
            XCTAssertNotNil(book.image(at: 0))
        } else {
            XCTFail("Expected .cbr document")
        }

        let imported = try await store.importBook(from: cbrURL)
        XCTAssertEqual(imported.format, BookFormat.cbr.name)
        XCTAssertEqual(imported.pages, 1)

        var compressedCbr = Data(rar4Header)
        compressedCbr.append(makeRar4Entry(name: "page01.png", payload: png, method: 0x33))
        let compURL = tempRoot.appending(path: "compressed.cbr")
        try compressedCbr.write(to: compURL)
        XCTAssertThrowsError(try BookDocumentLoader.open(url: compURL, format: .cbr)) { error in
            XCTAssertTrue(error.localizedDescription.contains("UnRAR"))
        }
    }

    func testCustomFontImportAndCssInjection() throws {
        // Minimal valid SFNT/TTF signature + padding (>= 32 bytes) to verify validation and @font-face generation.
        var fontBytes = Data([0x00, 0x01, 0x00, 0x00])
        fontBytes.append(Data(repeating: 0x00, count: 64))
        let fontURL = tempRoot.appending(path: "MySerif-Regular.ttf")
        try fontBytes.write(to: fontURL)

        let imported = try CustomFontStore.importFonts(from: [fontURL], into: tempRoot)
        XCTAssertEqual(imported.name, "MySerif")
        XCTAssertTrue(FileManager.default.fileExists(atPath: imported.regularPath))
        XCTAssertEqual(imported.faces.count, 1)

        let style = FlowTypographyStyle(
            fontSize: 20,
            fontFamily: "custom",
            fontWeight: "400",
            lineHeight: 1.5,
            margin: 32,
            align: "left",
            hyphenate: false,
            indent: 0,
            paragraphSpacing: 0.6,
            letterSpacing: 0,
            ignorePublisher: false,
            background: "doc",
            night: false,
            verticalRTL: false,
            customFontName: imported.name,
            customFontPath: imported.regularPath,
            customFacesJson: imported.facesJson
        )
        let css = style.buildCssText()
        XCTAssertTrue(css.contains("@font-face"))
        XCTAssertTrue(css.contains("'FumihaCustom'"))
        XCTAssertTrue(css.contains("font/ttf;base64,"))

        let badURL = tempRoot.appending(path: "bad.ttf")
        try Data("not a font file at all 12345678901234567890".utf8).write(to: badURL)
        XCTAssertThrowsError(try CustomFontStore.importFonts(from: [badURL], into: tempRoot))
    }

    func testReaderNotesAndInkPdfExport() throws {
        let book = Book(id: "b1", filename: "test.pdf", format: "PDF", title: "Deneme Kitap", author: "Yazar", pages: 12)
        let mark1 = CatalogAnnotationRecord(id: "m1", fields: [
            "page": 3,
            "text": "Önemli alıntı",
            "note": "Kenar notum",
            "chapter": "Bölüm 1",
            "createdAt": Int64(1_700_000_000_000),
            "hlc": 0,
        ])
        let mark2 = CatalogAnnotationRecord(id: "m2", fields: [
            "page": 8,
            "text": "İkinci cümle",
            "note": "",
            "createdAt": Int64(1_700_000_100_000),
            "style": "underline",
        ])
        let inkBySlot = [
            "4": "[{\"w\":4,\"c\":\"#1E1D1B\",\"kind\":\"pen\",\"pts\":\"100,120 350,240 500,300\",\"paperAspect\":0.707},{\"w\":12,\"c\":\"#2E5E8E\",\"kind\":\"textbox\",\"pts\":\"80,80\",\"text\":\"Başlık notu\"}]",
            "notebook": "[{\"w\":3,\"c\":\"#3D7051\",\"kind\":\"marker\",\"pts\":\"50,50 400,50\"}]",
        ]

        let md = ReaderNotesExporter.renderMarkdown(
            book: book,
            annotations: [mark1, mark2],
            inkBySlot: inkBySlot,
            notebookText: "Defter özeti",
            chapters: [],
            options: NotesExportOptions(includeChapter: true, includeTime: false, includePage: true, selectedIds: nil)
        )
        XCTAssertTrue(md.contains("# Deneme Kitap"))
        XCTAssertTrue(md.contains("> Önemli alıntı"))
        XCTAssertTrue(md.contains("Kenar notum"))
        XCTAssertTrue(md.contains("Defter özeti"))
        XCTAssertTrue(md.contains("<svg"))

        let selectedOnlyTxt = ReaderNotesExporter.renderPlainText(
            book: book,
            annotations: [mark1, mark2],
            inkBySlot: inkBySlot,
            notebookText: "Defter özeti",
            chapters: [],
            options: NotesExportOptions(selectedIds: ["m2"])
        )
        XCTAssertTrue(selectedOnlyTxt.contains("İkinci cümle"))
        XCTAssertFalse(selectedOnlyTxt.contains("Önemli alıntı"))
        XCTAssertFalse(selectedOnlyTxt.contains("Defter özeti"))

        let notesPdf = ReaderNotesExporter.renderNotesPdfData(
            book: book,
            annotations: [mark1],
            inkBySlot: inkBySlot,
            notebookText: "Defter özeti",
            chapters: [],
            options: NotesExportOptions()
        )
        XCTAssertTrue(notesPdf.starts(with: Data("%PDF-1.".utf8)))

        let inkPdf = try XCTUnwrap(ReaderNotesExporter.renderInkPdfData(title: book.title, inkBySlot: inkBySlot))
        XCTAssertTrue(inkPdf.starts(with: Data("%PDF-1.".utf8)))
    }

    @MainActor
    func testLicensesAndPreferencesPersistenceActions() throws {
        let suiteName = "fumiha.test.prefs.\(UUID().uuidString)"
        let testDefaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { testDefaults.removePersistentDomain(forName: suiteName) }

        let bridge = FumihaIosBridge(store: store, defaults: testDefaults)
        bridge.controller.dispatch(action: "showLicenses:fumiha")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "licenses")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.licenseKind", default: ""), "fumiha")
        bridge.controller.dispatch(action: "dismissTool")

        bridge.controller.dispatch(action: "set:r.f.size:23")
        bridge.controller.dispatch(action: "set:r.f.family:sans")
        bridge.controller.dispatch(action: "set:opt.exp:md")
        bridge.persistPreferences()

        let reloadedBridge = FumihaIosBridge(store: store, defaults: testDefaults)
        defer { withExtendedLifetime(reloadedBridge) {} }
        XCTAssertEqual(reloadedBridge.controller.currentState().n(path: "r.f.size", default: 0), 23, accuracy: 0.1)
        XCTAssertEqual(reloadedBridge.controller.currentState().s(path: "r.f.family", default: ""), "sans")
        XCTAssertEqual(reloadedBridge.controller.currentState().s(path: "opt.exp", default: ""), "md")
    }

    @MainActor
    func testBookMapOpenSeekEntryAndReturn() async throws {
        let pdfURL = try makeSamplePDF(named: "map.pdf", pageCount: 14, title: "Harita Kitabı", author: "Test")
        let imported = try await store.importBook(from: pdfURL)
        var bookWithBookmark = imported
        bookWithBookmark.bookmarks = [5]
        try store.save(bookWithBookmark)
        let db = try store.database()
        try db.saveAnnotation(
            CatalogAnnotationRecord(id: "m-bm", fields: [
                "page": 9, "text": "Önemli satır", "note": "Notum", "createdAt": Int64(100), "hlc": 0, "style": "highlight",
            ]),
            bookId: imported.id
        )

        let suite = "fumiha.test.map.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        bridge.controller.dispatch(action: "ink:3:#1E1D1B:100,100 300,100")

        bridge.controller.dispatch(action: "bookMap")
        let snapshot = try XCTUnwrap(bridge.controller.currentBookMap())
        XCTAssertEqual(snapshot.title, "Harita Kitabı")
        XCTAssertFalse(snapshot.canReturn)
        XCTAssertTrue(snapshot.entries.contains { $0.kind == SharedMapMark.pages })
        XCTAssertTrue(snapshot.entries.contains { $0.kind == SharedMapMark.bookmark && $0.page == 5 })
        XCTAssertTrue(snapshot.entries.contains { $0.kind == SharedMapMark.note && $0.page == 9 })
        XCTAssertTrue(snapshot.entries.contains { $0.kind == SharedMapMark.ink && $0.page == 1 })

        bridge.controller.dispatch(action: "bookMapSeek:8")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 8)
        XCTAssertEqual(bridge.controller.currentBookMap()?.canReturn, true)

        bridge.controller.dispatch(action: "bookMapReturn")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 1)
        XCTAssertEqual(bridge.controller.currentBookMap()?.canReturn, false)

        if let bmIndex = snapshot.entries.firstIndex(where: { $0.kind == SharedMapMark.bookmark }) {
            bridge.controller.dispatch(action: "bookMapEntry:\(bmIndex)")
            XCTAssertNil(bridge.controller.currentBookMap())
            XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 5)
        }
        bridge.controller.dispatch(action: "bookMap")
        bridge.controller.dispatch(action: "closeBookMap")
        XCTAssertNil(bridge.controller.currentBookMap())
    }

    @MainActor
    func testInkMarksInkGoLassoAndLiveOpen() async throws {
        let pdfURL = try makeSamplePDF(named: "inkmarks.pdf", pageCount: 4, title: "İşaret Kitabı", author: nil)
        _ = try await store.importBook(from: pdfURL)

        let suite = "fumiha.test.inkmarks.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        bridge.controller.dispatch(action: "penTool:marker")
        bridge.controller.dispatch(action: "ink:14:#D4A017:100,100 500,100:marker")

        bridge.controller.dispatch(action: "inkMarks")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "inkMarks")

        bridge.controller.dispatch(action: "inkMark:0")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "inkMark")
        for _ in 0..<50 where bridge.controller.currentState().b(path: "r.tool.inkLoading", default: true) {
            try await Task.sleep(for: .milliseconds(25))
        }
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.tool.inkLoading", default: true))
        bridge.controller.dispatch(action: "dismissTool")

        bridge.controller.dispatch(action: "inkGo:3")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 3)

        // The drawing split is gone: its old bookmark opens the book's notebook beside it.
        bridge.controller.dispatch(action: "inkGo:notebook")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.split", default: ""), "text")
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.pen.on", default: false))

        bridge.controller.dispatch(action: "lassoRect:0:0:950:300")
        for _ in 0..<50 where !bridge.controller.currentState().liveNoteOpen() {
            try await Task.sleep(for: .milliseconds(25))
        }
        XCTAssertTrue(bridge.controller.currentState().liveNoteOpen())
        XCTAssertTrue(bridge.controller.currentState().s(path: "r.live.quote", default: "").contains("Page 3"))
        bridge.controller.dispatch(action: "liveClose")

        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: ["r.tool.mode": "footnote", "r.tool.text": "Seçili alıntı"]
        ))
        bridge.controller.dispatch(action: "liveOpen")
        XCTAssertTrue(bridge.controller.currentState().liveNoteOpen())
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.live.quote", default: ""), "Seçili alıntı")

        // What is being written is put by when the app is left, and is there again once the book is opened anew.
        bridge.controller.dispatch(action: "liveText:Geri: kaldı")
        bridge.storeDrafts()
        let after = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(after) {} }
        for _ in 0..<100 where after.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let sameBook = try XCTUnwrap(after.controller.currentState().books.first)
        after.controller.dispatch(action: "open:\(sameBook.id)")
        XCTAssertTrue(after.controller.currentState().liveNoteOpen())
        XCTAssertEqual(after.controller.currentState().s(path: "r.live.text", default: ""), "Geri: kaldı")

        // Back saves it into the notebook, as the card's own button does.
        func bodies() throws -> [String] {
            let db = try store.database()
            return try db.studyNotebooks(binned: false).flatMap { try db.studyEntries(notebookId: $0.id) }.map(\.body)
        }
        bridge.controller.dispatch(action: "back")
        XCTAssertFalse(bridge.controller.currentState().liveNoteOpen())
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(try bodies().filter { $0 == "Geri: kaldı" }.count, 1)

        // A text box on the page is kept the same way, and only its cancel leaves the page as it was.
        func boxes() -> Int { bridge.controller.currentState().ink(split: false).filter { $0.kind == "textbox" }.count }
        bridge.controller.dispatch(action: "inkTextOpen:page:300:300:-1")
        bridge.controller.dispatch(action: "inkTextDraft:Kutu: bir")
        bridge.controller.dispatch(action: "inkTextClose")
        XCTAssertEqual(boxes(), 0)
        bridge.controller.dispatch(action: "inkTextOpen:page:300:300:-1")
        bridge.controller.dispatch(action: "inkTextDraft:Kutu: bir")
        bridge.controller.dispatch(action: "back")
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.pen.textDraft.open", default: false))
        XCTAssertEqual(boxes(), 1)
    }

    @MainActor
    func testScrapAddToastOpenAndUndo() async throws {
        let pdfURL = try makeSamplePDF(named: "scrap.pdf", pageCount: 2, title: "Karalama", author: nil)
        _ = try await store.importBook(from: pdfURL)

        let suite = "fumiha.test.scrap.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Deftere giden cümle"]
        ))
        bridge.controller.dispatch(action: "scrapAdd:full")
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.scrap.full", default: false))
        XCTAssertTrue(bridge.controller.scrapbookLoaded())
        XCTAssertTrue(bridge.controller.scrapbookPlaceAuto())

        let toastItemId = bridge.controller.currentState().s(path: "r.scrapToast.itemId", default: "")
        let toastNoteId = bridge.controller.currentState().s(path: "r.scrapToast.noteId", default: "")
        XCTAssertFalse(toastItemId.isEmpty)
        XCTAssertFalse(toastNoteId.isEmpty)
        XCTAssertEqual(bridge.controller.scrapbookCurrentItemCount(), 1)
        try await Task.sleep(for: .milliseconds(50))
        XCTAssertGreaterThanOrEqual(try store.database().studyPages(notebookId: toastNoteId).count, 1)

        bridge.controller.dispatch(action: "scrapToastUndo")
        XCTAssertTrue(bridge.controller.currentState().s(path: "r.scrapToast.noteId", default: "").isEmpty)
        XCTAssertEqual(bridge.controller.scrapbookCurrentItemCount(), 0)

        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "İkinci cümle"]
        ))
        bridge.controller.dispatch(action: "scrapAdd:full")
        XCTAssertTrue(bridge.controller.scrapbookPlaceAuto())
        bridge.controller.dispatch(action: "scrapToastOpen")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "notes")
        XCTAssertFalse(bridge.controller.currentState().b(path: "notes.browse", default: true))
        XCTAssertTrue(bridge.controller.currentState().s(path: "r.scrapToast.noteId", default: "").isEmpty)
    }

    @MainActor
    func testCustomThemesAndPenPresetsPersistence() throws {
        let suite = "fumiha.test.themes.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.controller.dispatch(action: "set:r.bg:sepia")
        bridge.controller.dispatch(action: "themeSave:0:Akşam Okuma")
        bridge.controller.dispatch(action: "penPick:1")
        bridge.controller.dispatch(action: "set:r.pen.w:7")
        bridge.controller.dispatch(action: "set:r.pen.color:#2E5E8E")
        bridge.controller.dispatch(action: "fab:0.1:0.35")
        bridge.persistPreferences()

        let reloaded = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(reloaded) {} }
        let st = reloaded.controller.currentState()
        XCTAssertEqual(FumihaIosRootKt.customThemeName(state: st, slot: 0), "Akşam Okuma")
        XCTAssertTrue(FumihaIosRootKt.customThemeSaved(state: st, slot: 0))
        XCTAssertEqual(st.i(path: "r.pen.presets.1.w", default: 0), 7)
        XCTAssertEqual(st.s(path: "r.pen.presets.1.color", default: ""), "#2E5E8E")
        XCTAssertEqual(st.fabX(), 0.0, accuracy: 0.01)
        XCTAssertEqual(st.fabY(), 0.35, accuracy: 0.01)
    }

    @MainActor
    func testTxtEncodingDecodeAndReload() async throws {
        let turkishSample = "Türkçe metin: ğüşöçı İĞÜŞÖÇ."
        let cp1254Data = try XCTUnwrap(turkishSample.data(using: .windowsCP1254))
        XCTAssertEqual(TxtParser.decodeTextData(cp1254Data, preferredEncoding: "Windows-1254"), turkishSample)
        let cfEnc = CFStringEncoding(CFStringEncodings.isoLatin5.rawValue)
        let latin5Enc = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(cfEnc))
        let iso9Data = try XCTUnwrap(turkishSample.data(using: latin5Enc))
        XCTAssertEqual(TxtParser.decodeTextData(iso9Data, preferredEncoding: "ISO-8859-9"), turkishSample)

        let txtURL = tempRoot.appending(path: "turkce.txt")
        try cp1254Data.write(to: txtURL)
        _ = try await store.importBook(from: txtURL)

        let suite = "fumiha.test.txtenc.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        bridge.controller.dispatch(action: "set:r.a.enc:Windows-1254")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.a.enc", default: ""), "Windows-1254")
    }

    /// A bookmark keeps the first words of its page inside its place, also through being deleted and
    /// put back; one from before they were kept gets them when its page is next in view.
    @MainActor
    func testABookmarkKeepsTheFirstWordsOfItsPage() async throws {
        let pdfURL = try makeSamplePDF(named: "yerimi.pdf", pageCount: 5, title: "Yer İmi", author: nil)
        let imported = try await store.importBook(from: pdfURL)
        var old = try XCTUnwrap(try store.database().book(id: imported.id))
        old.bookmarks = [3]
        try store.database().saveBookState(old)
        let suite = "fumiha.test.bmwords.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        for _ in 0..<200 where bridge.controller.currentState().i(path: "r.book", default: 0) != uiBook.id {
            try await Task.sleep(for: .milliseconds(20))
        }
        func words(_ number: Int) -> String {
            (bridge.controller.currentState().value(path: "r.bmWords") as? [String: Any])?[String(number)] as? String ?? ""
        }
        func kept() throws -> [Int: String] {
            try XCTUnwrap(try store.database().book(id: imported.id)).bookmarkPlaces
        }
        XCTAssertEqual(words(3), "")
        bridge.controller.dispatch(action: "bm")
        XCTAssertEqual(words(1), "Page 1")
        // The place itself reads as it always did.
        XCTAssertEqual(CatalogDatabase.decodePdfPage(from: try kept()[1]), 1)
        XCTAssertEqual(BookmarkWordsKt.wordsOfBookmark(place: try kept()[1]), "Page 1")

        bridge.controller.dispatch(action: "bmdel:1")
        XCTAssertNil(try kept()[1])
        bridge.controller.dispatch(action: "removedRestore")
        XCTAssertEqual(BookmarkWordsKt.wordsOfBookmark(place: try kept()[1]), "Page 1")

        bridge.controller.dispatch(action: "jump:3")
        XCTAssertEqual(words(3), "Page 3")
        XCTAssertEqual(BookmarkWordsKt.wordsOfBookmark(place: try kept()[3]), "Page 3")
    }

    /// The note's page puts the words into the notebook with the note, once, and only where it was asked to.
    @MainActor
    func testANoteTakesItsWordsToTheNotebookOnce() async throws {
        let pdfURL = try makeSamplePDF(named: "notlu.pdf", pageCount: 3, title: "Notlu", author: nil)
        let imported = try await store.importBook(from: pdfURL)
        let suite = "fumiha.test.quotetoo.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        let db = try store.database()
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        for _ in 0..<200 where bridge.controller.currentState().i(path: "r.book", default: 0) != uiBook.id {
            try await Task.sleep(for: .milliseconds(20))
        }
        func write(_ words: String, too: Bool) {
            bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: bridge.controller.currentState(), updates: ["r.tool.mode": "selection", "r.tool.id": "", "r.tool.text": words]))
            bridge.controller.dispatch(action: "noteTool")
            bridge.controller.dispatch(action: "quoteInto")
            if too { bridge.controller.dispatch(action: "set:r.tool.quoteToo:true") }
            bridge.controller.dispatch(action: "noteText:Not")
            bridge.controller.dispatch(action: "saveMark:Not")
            bridge.controller.dispatch(action: "quoteOfNote:new")
            bridge.controller.dispatch(action: "quoteOfNote:new")
        }
        func quotes() throws -> [String] {
            try db.allStudyPages().flatMap { ScrapbookKt.decodeScrapPage(raw: $0.payload).items.filter(\.isQuote).map(\.text) }
        }
        write("Page 1", too: false)
        XCTAssertEqual(try db.annotations(bookId: imported.id).count, 1)
        XCTAssertEqual(try quotes(), [])
        // Asking which notebook it would be has made none.
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.quoteInto.id", default: "x"), "")
        XCTAssertEqual(try db.studyNotebooks(binned: false).count, 0)

        write("Page", too: true)
        for _ in 0..<200 where bridge.controller.currentState().s(path: "r.scrapToast.noteId", default: "").isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertEqual(try db.annotations(bookId: imported.id).count, 2)
        XCTAssertEqual(try quotes(), ["Page"])
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.scrapToast.withNote", default: false))
    }

    /// A quote in a notebook is deleted from the notes' list with a mark and put back with it, and nothing else leaves its page.
    @MainActor
    func testANotebooksQuoteIsDeletedWithTheNotesAndPutBack() async throws {
        let pdfURL = try makeSamplePDF(named: "alintili.pdf", pageCount: 3, title: "Alıntılı", author: nil)
        let imported = try await store.importBook(from: pdfURL)
        let db = try store.database()
        try db.saveStudyNotebook(CatalogStudyNotebook(id: "nb-q", title: "Gezi", template: "dot", bookId: nil, updatedAt: 5, cover: "", deletedAt: 0))
        func page() throws -> [String] {
            try db.studyPages(notebookId: "nb-q").flatMap { ScrapbookKt.decodeScrapPage(raw: $0.payload).items.map(\.id) }
        }
        let payload = """
        {"items":[{"id":"t-1","kind":"text","x":60,"y":60,"w":400,"text":"Kendi yazım"},\
        {"id":"q-1","kind":"quote","x":60,"y":300,"w":460,"text":"Page 2","bookKey":"\(imported.id)","bookTitle":"Alıntılı","page":2}],"strokes":[]}
        """
        try db.saveStudyPage(CatalogStudyPage(notebookId: "nb-q", page: 0, payload: payload, updatedAt: 5))
        XCTAssertEqual(try page(), ["t-1", "q-1"])
        try db.saveAnnotation(CatalogAnnotationRecord(id: "ann-1", fields: ["page": 1, "text": "Page 1", "style": "highlight", "createdAt": Int64(5)]),
                              bookId: imported.id)

        let suite = "fumiha.test.quotedelete.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")
        for _ in 0..<200 where bridge.controller.currentState().i(path: "r.book", default: 0) != uiBook.id {
            try await Task.sleep(for: .milliseconds(20))
        }
        let quote = ChosenQuotesKt.quoteNoteId(notebook: "nb-q", item: "q-1")
        bridge.controller.dispatch(action: "notesSelectToggle")
        bridge.controller.dispatch(action: "notesSelectAll:ann-1,\(quote)")
        // The way older screens delete takes the marks alone; this one takes both.
        bridge.controller.dispatch(action: "annotationDeleteBatch:quotes")
        for _ in 0..<200 where try page().count > 1 { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertEqual(try page(), ["t-1"])
        XCTAssertEqual(try db.annotations(bookId: imported.id).count, 0)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.quotes", default: 0), 1)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.marks", default: 0), 1)

        bridge.controller.dispatch(action: "removedRestore")
        for _ in 0..<200 where try page().count < 2 { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertEqual(try page(), ["t-1", "q-1"])
        XCTAssertEqual(try db.annotations(bookId: imported.id).count, 1)
    }

    /// A text file is read as was chosen for it; another one is not, and is read as before.
    @MainActor
    func testATextFilesEncodingIsItsOwn() async throws {
        for name in ["bir", "iki"] {
            let url = tempRoot.appending(path: "\(name).txt")
            try Data("Metin \(name).".utf8).write(to: url)
            _ = try await store.importBook(from: url)
        }
        let suite = "fumiha.test.txtenc.own.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        // What an older version kept for every text file.
        prefs.set(["r.a.enc": "ISO-8859-9"], forKey: "fumiha.ui.prefs.v1")
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.count < 2 {
            try await Task.sleep(for: .milliseconds(20))
        }
        let books = bridge.controller.currentState().books
        XCTAssertEqual(books.count, 2)
        func encoding() -> String { bridge.controller.currentState().s(path: "r.a.enc", default: "") }
        func open(_ index: Int) async throws {
            bridge.controller.dispatch(action: "open:\(books[index].id)")
            for _ in 0..<200 where bridge.controller.currentState().i(path: "r.book", default: 0) != books[index].id {
                try await Task.sleep(for: .milliseconds(20))
            }
        }
        try await open(0)
        XCTAssertEqual(encoding(), "ISO-8859-9")
        bridge.controller.dispatch(action: "set:r.a.enc:Windows-1254")
        bridge.persistPreferences()
        try await open(1)
        XCTAssertEqual(encoding(), "ISO-8859-9")
        try await open(0)
        XCTAssertEqual(encoding(), "Windows-1254")
    }

    @MainActor
    func testGotoEpubSeekAndPdfTonePreview() async throws {
        let pdfURL = try makeSamplePDF(named: "goto.pdf", pageCount: 11, title: "Git Kitabı", author: nil)
        _ = try await store.importBook(from: pdfURL)

        let suite = "fumiha.test.goto.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiBook = try XCTUnwrap(bridge.controller.currentState().books.first)
        bridge.controller.dispatch(action: "open:\(uiBook.id)")

        bridge.controller.dispatch(action: "gotoOpen")
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.goto", default: false))
        bridge.controller.dispatch(action: "gotoClose")
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.goto", default: false))

        bridge.controller.dispatch(action: "epubSeek:50")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 6)

        bridge.controller.dispatch(action: "pdfTonePreview:contrast:42")
        XCTAssertEqual(PdfRenderOptions(state: bridge.controller.currentState()).contrast, 42)
        bridge.controller.dispatch(action: "pdfTonePreview:contrast:")
        XCTAssertEqual(PdfRenderOptions(state: bridge.controller.currentState()).contrast, 0)
    }

    @MainActor
    func testLibraryNotesSearchAndOpenNoteAndInkMarkTexts() async throws {
        let pdfURL = try makeSamplePDF(named: "notes.pdf", pageCount: 4, title: "Notlu Kitap", author: "Yazar")
        let imported = try await store.importBook(from: pdfURL)
        let db = try store.database()
        try db.saveAnnotation(
            CatalogAnnotationRecord(id: "ann-find-1", fields: [
                "page": 3, "text": "Özel arama cümlesi", "note": "Sayfa üç notu", "createdAt": Int64(200), "hlc": 1, "style": "underline",
            ]),
            bookId: imported.id
        )

        let suite = "fumiha.test.opennote.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        bridge.controller.dispatch(action: "go:search")
        bridge.controller.dispatch(action: "set:q.tab:notes")
        bridge.controller.dispatch(action: "set:q.text:özel arama")
        let noteHits = bridge.controller.currentState().list(path: "q.notes").compactMap { $0 as? CatalogNoteResult }
        XCTAssertEqual(noteHits.count, 1)
        XCTAssertEqual(noteHits.first?.page?.intValue, 3)

        let hitId = try XCTUnwrap(noteHits.first?.id)
        bridge.controller.dispatch(action: "openNote:\(hitId)")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 3)

        bridge.controller.dispatch(action: "jump:2")
        bridge.controller.dispatch(action: "penTool:marker")
        bridge.controller.dispatch(action: "ink:14:#D4A017:0,0 900,260:marker")
        bridge.controller.dispatch(action: "inkMarkTexts")
        for _ in 0..<60 {
            let map = bridge.controller.currentState().value(path: "r.inkMarkText") as? [AnyHashable: Any]
            if map?["2:0"] != nil { break }
            try await Task.sleep(for: .milliseconds(25))
        }
        let markTexts = bridge.controller.currentState().value(path: "r.inkMarkText") as? [AnyHashable: Any]
        XCTAssertTrue((markTexts?["2:0"] as? String ?? "").contains("Page 2"))

        bridge.controller.dispatch(action: "jump:1")
        bridge.controller.dispatch(action: "inkMarkAt:2:0")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "inkMark")
    }

    @MainActor
    func testIncomingURLTurkishOcrAndLibraryPositionLabel() async throws {
        let externalURL = try makeSamplePDF(named: "incoming.pdf", pageCount: 6, title: "Gelen Kitap", author: nil)
        let suite = "fumiha.test.openin.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }

        bridge.handleIncomingURL(externalURL)
        for _ in 0..<120 where bridge.controller.currentState().s(path: "screen", default: "") != "reader" {
            try await Task.sleep(for: .milliseconds(25))
        }
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.book", default: 0), 1)

        let unread = Book(id: "u1", filename: "u.pdf", format: "PDF", title: "Yeni", pages: 20, page: 1, progress: nil)
        XCTAssertEqual(FumihaIosBridge.libraryPositionLabel(for: unread, isFixed: true), "")
        let readingPdf = Book(id: "p1", filename: "p.pdf", format: "PDF", title: "Okunan", pages: 20, page: 7, progress: 35)
        XCTAssertEqual(FumihaIosBridge.libraryPositionLabel(for: readingPdf, isFixed: true), "7 / 20")
        let readingEpub = Book(id: "e1", filename: "e.epub", format: "EPUB", title: "Akış", pages: 10, page: 4, progress: 40)
        XCTAssertFalse(FumihaIosBridge.libraryPositionLabel(for: readingEpub, isFixed: false).isEmpty)

        // Turkish OCR repair restores digit 1 -> ı, Hungarian ű/ő -> ü/ö, and dotless ı via tr.dawg when present.
        let dawgURL = Bundle.main.url(forResource: "tr", withExtension: "dawg")
        let automaton = dawgURL.flatMap { FumihaIosRootKt.loadTurkishOcrAutomatonFromFile(path: $0.path) }
        XCTAssertNotNil(automaton, "tr.dawg should be bundled into Fumiha.app")
        let sampleLines = [
            PageWords.Line(text: "Türkçe ışıklı şafak çağrısı", box: CGRect(x: 0, y: 0.2, width: 1, height: 0.1), words: nil),
            PageWords.Line(text: "k1sa őzet gűnübirlik kisim", box: CGRect(x: 0, y: 0.4, width: 1, height: 0.1), words: nil),
        ]
        let repaired = PDFTextSource.repairRecognizedLines(sampleLines, automaton: automaton)
        XCTAssertEqual(repaired[1].text, "kısa özet günübirlik kısım")
    }

    @MainActor
    func testSharedScrapbookPagesPersistenceUndoRedoAndDatedPlanner() async throws {
        let suite = "fumiha.test.sharedscrap.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let db = try store.database()
        let nbId = "nb-shared-\(UUID().uuidString.prefix(6))"
        try db.saveStudyNotebook(CatalogStudyNotebook(
            id: nbId,
            title: "Günlük Plan",
            template: "dot",
            bookId: nil,
            updatedAt: nowMs,
            cover: "band:#2E5E8E",
            deletedAt: 0
        ))
        let page0 = ScrapPage(items: [], strokes: [], template: "day@2026-12-31", landscape: true)
        try db.saveStudyPages(notebookId: nbId, pages: [(0, page0.encode())], updatedAt: nowMs)

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.controller.dispatch(action: "noteOpen:\(nbId)")
        XCTAssertTrue(bridge.controller.scrapbookLoaded())
        XCTAssertEqual(bridge.controller.scrapbookCurrentTemplate(), "day@2026-12-31")
        XCTAssertTrue(bridge.controller.scrapbookCurrentLandscape())

        // Adding a page advances the dated planner and preserves landscape orientation.
        bridge.controller.scrapbookAddPage()
        XCTAssertEqual(bridge.controller.scrapbookActivePageCount(), 2)
        XCTAssertEqual(bridge.controller.scrapbookCurrentPageIndex(), 1)
        XCTAssertEqual(bridge.controller.scrapbookCurrentTemplate(), "day@2027-01-01")
        XCTAssertTrue(bridge.controller.scrapbookCurrentLandscape())

        // Add typed text and pen stroke, verify undo/redo and duplicate/move/delete page.
        bridge.controller.scrapbookAddText(x: 100, y: 120, text: "İstanbul notu")
        bridge.controller.scrapbookCommitPenStroke(tool: "pen", width: 3.0, color: "#1E1D1B", pointsFlat: [80, 200, 280, 240])
        XCTAssertEqual(bridge.controller.scrapbookCurrentItemCount(), 1)
        XCTAssertEqual(bridge.controller.scrapbookCurrentStrokeCount(), 1)

        bridge.controller.scrapbookUndo()
        XCTAssertEqual(bridge.controller.scrapbookCurrentStrokeCount(), 0)
        bridge.controller.scrapbookRedo()
        XCTAssertEqual(bridge.controller.scrapbookCurrentStrokeCount(), 1)

        bridge.controller.scrapbookDuplicatePage()
        XCTAssertEqual(bridge.controller.scrapbookActivePageCount(), 3)
        bridge.controller.scrapbookMovePage(from: 2, to: 1)
        XCTAssertEqual(bridge.controller.scrapbookCurrentPageIndex(), 1)
        bridge.controller.scrapbookDeletePage()
        XCTAssertEqual(bridge.controller.scrapbookActivePageCount(), 2)
        bridge.controller.flushScrapbook()
        try await Task.sleep(for: .milliseconds(80))

        // Reopen inside a fresh bridge instance and verify SQLite study_pages persistence.
        let reloaded = FumihaIosBridge(store: store, defaults: prefs)
        reloaded.controller.dispatch(action: "noteOpen:\(nbId)")
        XCTAssertTrue(reloaded.controller.scrapbookLoaded())
        XCTAssertEqual(reloaded.controller.scrapbookActivePageCount(), 2)
        XCTAssertEqual(reloaded.controller.scrapbookCurrentTemplate(), "day@2027-01-01")
        XCTAssertTrue(reloaded.controller.scrapbookCurrentLandscape())
        XCTAssertEqual(reloaded.controller.scrapbookCurrentItemCount(), 1)
        XCTAssertEqual(reloaded.controller.scrapbookCurrentStrokeCount(), 1)
    }

    func testCustomPaperTemplateStoreImageAndPdfNotebook() throws {
        let tplRoot = tempRoot.appendingPathComponent("custom_templates_test", isDirectory: true)
        let tplStore = IosCustomPaperTemplateStore(rootDir: tplRoot)

        // 1. PNG image import
        let pngURL = tempRoot.appendingPathComponent("grid-custom.png")
        let img = UIGraphicsImageRenderer(size: CGSize(width: 240, height: 320)).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 240, height: 320))
            UIColor.black.setStroke()
            ctx.stroke(CGRect(x: 20, y: 20, width: 200, height: 280))
        }
        try XCTUnwrap(img.pngData()).write(to: pngURL)

        guard case .imported(let pngTemplate) = tplStore.inspectOrImport(url: pngURL) else {
            return XCTFail("Expected PNG to import directly as template")
        }
        XCTAssertTrue(pngTemplate.id.hasPrefix("custom:"))
        XCTAssertFalse(pngTemplate.forPage)
        XCTAssertNotNil(tplStore.imageData(id: pngTemplate.id, thumbnail: false))
        XCTAssertNotNil(tplStore.imageData(id: pngTemplate.id, thumbnail: true))

        // 2. Multi-page PDF with portrait (page 0) and landscape (page 1)
        let pdfURL = tempRoot.appendingPathComponent("mixed-planner.pdf")
        let pdfData = UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 300, height: 400)).pdfData { ctx in
            ctx.beginPage(withBounds: CGRect(x: 0, y: 0, width: 300, height: 400), pageInfo: [:])
            UIColor.black.setFill()
            ctx.fill(CGRect(x: 40, y: 40, width: 100, height: 40))
            ctx.beginPage(withBounds: CGRect(x: 0, y: 0, width: 400, height: 300), pageInfo: [:])
            ctx.fill(CGRect(x: 40, y: 40, width: 140, height: 40))
        }
        try pdfData.write(to: pdfURL)

        guard case let .needsPdfPageChoice(handle, displayName, pageCount) = tplStore.inspectOrImport(url: pdfURL) else {
            return XCTFail("Expected 2-page PDF to ask page choice / notebook conversion")
        }
        XCTAssertEqual(displayName, "mixed-planner")
        XCTAssertEqual(pageCount, 2)
        XCTAssertNotNil(tplStore.renderPdfPageThumbnail(path: handle, pageIndex: 1))

        let singlePage = try XCTUnwrap(tplStore.importPdfPage(path: handle, displayName: displayName, pageIndex: 0))
        XCTAssertFalse(singlePage.forPage)

        var progressCalls: [(Int, Int)] = []
        let notebookPages = try XCTUnwrap(tplStore.importPdfPages(path: handle, displayName: displayName) { done, total in
            progressCalls.append((done, total))
        })
        XCTAssertEqual(notebookPages.count, 2)
        XCTAssertEqual(notebookPages.map(\.sideways), [false, true])
        XCTAssertTrue(notebookPages.allSatisfy { $0.template.forPage })
        XCTAssertEqual(progressCalls.last?.0, 2)
        XCTAssertEqual(progressCalls.last?.1, 2)

        tplStore.delete(id: pngTemplate.id)
        XCTAssertNil(tplStore.imageData(id: pngTemplate.id, thumbnail: false))
        XCTAssertFalse(tplStore.list().contains(where: { $0.id == pngTemplate.id }))
    }

    @MainActor
    func testNotebookShelfCoverBinAndScrapExport() async throws {
        let suite = "fumiha.test.shelf.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.controller.dispatch(action: "noteCreate:Deneme Defteri")
        let nbId = bridge.controller.currentState().s(path: "notes.active", default: "")
        XCTAssertFalse(nbId.isEmpty)

        bridge.controller.dispatch(action: "noteOpen:\(nbId)")
        bridge.controller.scrapbookAddText(x: 80, y: 100, text: "Huzur romanından arama notu")
        bridge.controller.scrapbookCommitPenStroke(tool: "marker", width: 8, color: "#2E5E8E", pointsFlat: [60, 80, 300, 80])
        bridge.controller.flushScrapbook()
        try await Task.sleep(for: .milliseconds(80))

        // Cover, rename, delete -> bin -> restore -> purge.
        bridge.controller.dispatch(action: "noteCover:\(nbId):band:#3D7051")
        XCTAssertEqual(bridge.controller.currentState().studyNotebooks().first(where: { $0.id == nbId })?.cover, "band:#3D7051")
        bridge.controller.dispatch(action: "noteRename:\(nbId):Yeni Başlık")
        XCTAssertEqual(bridge.controller.currentState().studyNotebooks().first(where: { $0.id == nbId })?.title, "Yeni Başlık")

        // Export views from ScrapPage include both typed text and sketch ink strokes.
        let exportViews = bridge.controller.currentScrapExportViews(notebookId: nbId)
        XCTAssertTrue(exportViews.contains(where: { $0.body == "Huzur romanından arama notu" }))
        XCTAssertTrue(exportViews.contains(where: { $0.hasInk }))

        // Library search q.notebooks finds text written in ScrapPages.
        bridge.controller.dispatch(action: "set:q.text:Huzur")
        let hits = bridge.controller.currentState().list(path: "q.notebooks")
        XCTAssertFalse(hits.isEmpty)

        bridge.controller.dispatch(action: "noteDelete:\(nbId)")
        XCTAssertEqual(bridge.controller.currentState().deletedNotebooks().first?.id, nbId)
        bridge.controller.dispatch(action: "noteRestore:\(nbId)")
        XCTAssertTrue(bridge.controller.currentState().studyNotebooks().contains(where: { $0.id == nbId }))
        XCTAssertNil(bridge.controller.currentState().removedNotebook())

        // Put back right after it was deleted, it keeps its own time and with it its place in the list.
        let changedAt = bridge.controller.currentState().studyNotebooks().first(where: { $0.id == nbId })?.updatedAt
        bridge.controller.dispatch(action: "noteDelete:\(nbId)")
        XCTAssertEqual(bridge.controller.currentState().removedNotebook()?.id, nbId)
        bridge.controller.dispatch(action: "notePutBack")
        XCTAssertNil(bridge.controller.currentState().removedNotebook())
        XCTAssertEqual(bridge.controller.currentState().studyNotebooks().first(where: { $0.id == nbId })?.updatedAt, changedAt)
        bridge.controller.dispatch(action: "noteDelete:\(nbId)")
        bridge.controller.dispatch(action: "notePurge:\(nbId)")
        XCTAssertFalse(bridge.controller.currentState().deletedNotebooks().contains(where: { $0.id == nbId }))
    }

    @MainActor
    func testRemovedRestoreAndDismissForAnnotationsAndBookmarks() async throws {
        let suite = "fumiha.test.removed.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let pdf = try makeSamplePDF(named: "undo.pdf", pageCount: 3, title: "Geri Al", author: "Yazar")
        let imported = try await store.importPDF(from: pdf)
        let db = try store.database()
        try db.saveAnnotation(
            CatalogAnnotationRecord(id: "ann-1", fields: [
                "page": 1,
                "text": "Önemli cümle",
                "note": "Notum",
                "hlc": 0,
                "underline": false,
                "created": 1_000,
            ]),
            bookId: imported.id
        )

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let bookUiId = try XCTUnwrap(bridge.controller.currentState().books.first?.id)
        bridge.controller.dispatch(action: "open:\(bookUiId)")

        XCTAssertEqual(bridge.controller.currentState().list(path: "r.annotations").count, 1)
        bridge.controller.dispatch(action: "annotationDelete:ann-1")
        XCTAssertEqual(bridge.controller.currentState().list(path: "r.annotations").count, 0)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.marks", default: 0), 1)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.bookmarks", default: 0), 0)

        bridge.controller.dispatch(action: "removedRestore")
        XCTAssertEqual(bridge.controller.currentState().list(path: "r.annotations").count, 1)
        XCTAssertNil(bridge.controller.currentState().value(path: "r.removed"))

        // Dismiss clears undo state so restore does nothing afterwards.
        bridge.controller.dispatch(action: "annotationDelete:ann-1")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.marks", default: 0), 1)
        bridge.controller.dispatch(action: "removedDismiss")
        XCTAssertNil(bridge.controller.currentState().value(path: "r.removed"))
        bridge.controller.dispatch(action: "removedRestore")
        XCTAssertEqual(bridge.controller.currentState().list(path: "r.annotations").count, 0)

        // Bookmark delete + restore.
        bridge.controller.dispatch(action: "bm")
        XCTAssertEqual(bridge.controller.currentState().ints(path: "r.bms").map(\.int32Value), [1])
        bridge.controller.dispatch(action: "bmdel:1")
        XCTAssertTrue(bridge.controller.currentState().ints(path: "r.bms").isEmpty)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.removed.bookmarks", default: 0), 1)
        bridge.controller.dispatch(action: "removedRestore")
        XCTAssertEqual(bridge.controller.currentState().ints(path: "r.bms").map(\.int32Value), [1])
        XCTAssertNil(bridge.controller.currentState().value(path: "r.removed"))
    }

    @MainActor
    func testPdfTextLayoutSnapshotAndInkSnapping() async throws {
        let suite = "fumiha.test.snap.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let pdfURL = tempRoot.appendingPathComponent("snap-lines.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 300, height: 420)).writePDF(to: pdfURL) { ctx in
            ctx.beginPage()
            ("Birinci satır örnek metin" as NSString).draw(at: CGPoint(x: 36, y: 48), withAttributes: [
                .font: UIFont.systemFont(ofSize: 16),
            ])
            ("İkinci satır devam ediyor" as NSString).draw(at: CGPoint(x: 36, y: 92), withAttributes: [
                .font: UIFont.systemFont(ofSize: 16),
            ])
        }

        let imported = try await store.importPDF(from: pdfURL)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let bookUiId = try XCTUnwrap(bridge.controller.currentState().books.first(where: { $0.t == imported.title })?.id)
        bridge.controller.dispatch(action: "open:\(bookUiId)")

        let layout = try XCTUnwrap(bridge.currentPdfTextLayoutOnMain(bookId: bookUiId, page: 1))
        XCTAssertEqual(layout.pageWidth, 300, accuracy: 1)
        XCTAssertEqual(layout.pageHeight, 420, accuracy: 1)
        XCTAssertEqual(layout.lines.count, 2)
        XCTAssertTrue(layout.lines[0].bounds.top < layout.lines[1].bounds.top)
        XCTAssertFalse(layout.lines[0].words.isEmpty)

        // Draw an underline stroke across the bottom edge of line 1 and verify snapPdfMarkSamples aligns it cleanly.
        let line = layout.lines[0]
        let sxInk = 1000.0 / layout.pageWidth
        let syInk = 1400.0 / layout.pageHeight
        let rawSamples = [
            InkSample(x: (line.bounds.left + 2) * sxInk, y: line.bounds.bottom * syInk, pressure: nil, tiltX: nil, tiltY: nil, roll: nil),
            InkSample(x: (line.bounds.right - 2) * sxInk, y: (line.bounds.bottom + 2) * syInk, pressure: nil, tiltX: nil, tiltY: nil, roll: nil),
        ]
        let snapped = FumihaIosRootKt.snapPdfMarkSamples(samples: rawSamples, tool: "underline", layout: layout)
        XCTAssertEqual(snapped.count, 1)
        let seg = try XCTUnwrap(snapped.first)
        XCTAssertEqual(seg.count, 2)
        XCTAssertEqual(seg[0].y, seg[1].y, accuracy: 0.01)
        XCTAssertEqual(seg[0].x, line.bounds.left * sxInk, accuracy: 8.0)
        XCTAssertEqual(seg[1].x, line.bounds.right * sxInk, accuracy: 8.0)
    }

    @MainActor
    func testPdfFigureDetectionCropAndTextSelectAndOcrScanPage() async throws {
        let suite = "fumiha.test.figures.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let pdfURL = tempRoot.appendingPathComponent("figure-and-text.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 480)).writePDF(to: pdfURL) { ctx in
            ctx.beginPage()
            ("Üstteki başlık metni" as NSString).draw(at: CGPoint(x: 28, y: 36), withAttributes: [
                .font: UIFont.systemFont(ofSize: 16),
            ])
            UIColor.black.setFill()
            ctx.fill(CGRect(x: 56, y: 200, width: 180, height: 110))
            ("Alttaki açıklama metni" as NSString).draw(at: CGPoint(x: 28, y: 360), withAttributes: [
                .font: UIFont.systemFont(ofSize: 16),
            ])
        }

        let pdfDoc = try XCTUnwrap(PDFDocument(url: pdfURL))
        let page = try XCTUnwrap(pdfDoc.page(at: 0))
        let layout = try XCTUnwrap(PDFTextSource.textLayoutSnapshot(for: page, ocrWords: nil))
        let figures = PDFTextSource.findFigures(
            on: page,
            textBoxes: layout.lines.map(\.bounds),
            pageWidth: CGFloat(layout.pageWidth),
            pageHeight: CGFloat(layout.pageHeight)
        )
        XCTAssertEqual(figures.count, 1)
        let fig = try XCTUnwrap(figures.first)
        XCTAssertTrue(fig.top >= 170 && fig.bottom <= 340, "Unexpected figure bounds: \(fig)")
        XCTAssertTrue(fig.left >= 30 && fig.right <= 265, "Unexpected figure X bounds: \(fig)")

        let cropData = try XCTUnwrap(PDFTextSource.renderFigureCrop(
            for: page,
            box: CGRect(x: CGFloat(fig.left), y: CGFloat(fig.top), width: CGFloat(fig.right - fig.left), height: CGFloat(fig.bottom - fig.top))
        ))
        XCTAssertNotNil(UIImage(data: cropData))

        let imported = try await store.importPDF(from: pdfURL)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let bookUiId = try XCTUnwrap(bridge.controller.currentState().books.first(where: { $0.t == imported.title })?.id)
        bridge.controller.dispatch(action: "open:\(bookUiId)")

        // Test pdfText -> figure loading & showTextWithLayout -> pdfTextSelect.
        var inputs = layout.lines.map {
            IosPdfTextLineInput(text: $0.text, left: $0.bounds.left, top: $0.bounds.top, right: $0.bounds.right, bottom: $0.bounds.bottom, isFigure: false)
        }
        inputs.append(IosPdfTextLineInput(text: "", left: fig.left, top: fig.top, right: fig.right, bottom: fig.bottom, isFigure: true))
        bridge.controller.showTextWithLayout(
            page: 1,
            text: "Üstteki başlık metni\nAlttaki açıklama metni",
            recognized: true,
            failed: false,
            pageWidth: layout.pageWidth,
            pageHeight: layout.pageHeight,
            lines: inputs,
            hasSelectableWords: true
        )
        XCTAssertTrue(bridge.controller.hasOpenPageText())
        XCTAssertTrue(bridge.controller.canSelectPageText())
        XCTAssertNotNil(bridge.loadPdfFigureBytes(page: 1, left: fig.left, top: fig.top, right: fig.right, bottom: fig.bottom))

        bridge.controller.dispatch(action: "pdfTextSelect")
        XCTAssertFalse(bridge.controller.hasOpenPageText())
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.pdf.select", default: false))

        // Test pdfOcrScanPage starts OCR progress tracking and closes cleanly.
        bridge.controller.dispatch(action: "pdfOcrScanPage")
        for _ in 0..<80 {
            try await Task.sleep(for: .milliseconds(25))
            if bridge.controller.currentState().value(path: "r.ocr") != nil { break }
        }
        bridge.controller.dispatch(action: "closePdfOcr")
    }

    @MainActor
    func testSpokenNamesEditorPersistenceAndRewrite() throws {
        let suite = "fumiha.test.spokennames.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        XCTAssertEqual(FumihaIosRootKt.spokenNameCandidate(selected: " “Michael’ın "), "Michael")
        XCTAssertEqual(
            FumihaIosRootKt.applySpokenNames(text: "Saint-Simon ile René Descartes", languageTag: "tr-TR", own: [:]),
            "Sen Simon ile Röne Dekart"
        )

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.controller.dispatch(action: "ttsName:Michael")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "name")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.name", default: ""), "Michael")
        XCTAssertFalse(bridge.controller.currentState().b(path: "r.tool.nameOwn", default: true))

        bridge.controller.dispatch(action: "ttsNameSave:Mihael")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "")
        XCTAssertEqual(
            FumihaIosRootKt.spokenNameReading(name: "Michael", languageTag: "en-US", own: ["Michael": "Mihael"]),
            "Mihael"
        )

        // Reload bridge with same UserDefaults to verify persistence + forget.
        let reloaded = FumihaIosBridge(store: store, defaults: prefs)
        reloaded.controller.dispatch(action: "ttsName:Michael")
        XCTAssertEqual(reloaded.controller.currentState().s(path: "r.tool.reading", default: ""), "Mihael")
        XCTAssertTrue(reloaded.controller.currentState().b(path: "r.tool.nameOwn", default: false))

        reloaded.controller.dispatch(action: "ttsNameSave:")
        reloaded.controller.dispatch(action: "ttsName:Michael")
        XCTAssertFalse(reloaded.controller.currentState().b(path: "r.tool.nameOwn", default: true))
    }

    @MainActor
    func testRelinkQuoteSourceAndStudyNotebookPdfExport() async throws {
        let suite = "fumiha.test.relink.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let pdfURL = try makeSamplePDF(named: "tanpinar.pdf", pageCount: 3, title: "Saatleri Ayarlama Enstitüsü", author: "Ahmet Hamdi Tanpınar")
        let imported = try await store.importPDF(from: pdfURL)

        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        bridge.controller.dispatch(action: "noteCreate:Relink Defteri")
        let nbId = bridge.controller.currentState().s(path: "notes.active", default: "")
        bridge.controller.dispatch(action: "noteOpen:\(nbId)")
        bridge.controller.stageScrapQuote(
            id: "q-missing",
            text: "Hayri İrdal konuşmaya başladı.",
            bookKey: "missing-old-key",
            bookTitle: "Saatleri Ayarlama Enstitüsü",
            page: 2,
            location: "",
            pageLabel: "s. 2"
        )
        XCTAssertTrue(bridge.controller.scrapbookPlaceAuto())
        bridge.controller.flushScrapbook()
        try await Task.sleep(for: .milliseconds(60))

        // Trigger scrapSource for the missing key -> opens relink dialog with fuzzy match.
        bridge.controller.dispatch(action: "scrapSource:q-missing")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "relink")
        let matches = bridge.controller.currentState().list(path: "r.tool.relinkMatches")
        XCTAssertFalse(matches.isEmpty)

        // Select the matching book -> updates study_pages bookKey & opens reader on page 2.
        bridge.controller.dispatch(action: "relinkSelect:\(imported.id)")
        XCTAssertEqual(bridge.controller.currentState().s(path: "r.tool.mode", default: ""), "")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)

        let updatedPages = try store.database().studyPages(notebookId: nbId)
        XCTAssertTrue(updatedPages.contains { $0.payload.contains(imported.id) })

        // Render Study Notebook PDF/MD/TXT export.
        bridge.controller.scrapbookAddText(x: 60, y: 120, text: "İhracat notu")
        bridge.controller.scrapbookCommitPenStroke(tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: [40, 200, 300, 200])
        bridge.controller.flushScrapbook()
        let views = bridge.controller.currentScrapExportViews(notebookId: nbId)
        XCTAssertFalse(views.isEmpty)

        // The PDF is the notebook itself: a page for each of its pages, and no title page of its own.
        XCTAssertTrue(bridge.controller.notebookHasPages(notebookId: nbId))
        let pdfFile = FileManager.default.temporaryDirectory.appendingPathComponent("relink-\(UUID().uuidString).pdf")
        defer { try? FileManager.default.removeItem(at: pdfFile) }
        let written = expectation(description: "PDF written")
        bridge.controller.exportNotebookPdf(notebookId: nbId, path: pdfFile.path) { done in
            XCTAssertTrue(Thread.isMainThread)
            XCTAssertTrue(done.boolValue)
            written.fulfill()
        }
        await fulfillment(of: [written], timeout: 20)
        let pdfDoc = try XCTUnwrap(PDFDocument(url: pdfFile))
        XCTAssertEqual(pdfDoc.pageCount, Int(bridge.controller.scrapbookActivePageCount()))
        let extracted = (0..<pdfDoc.pageCount).compactMap { pdfDoc.page(at: $0)?.string }.joined(separator: "\n")
        XCTAssertFalse(extracted.contains("Relink Defteri"))
        XCTAssertTrue(extracted.contains("Hayri İrdal"))
        XCTAssertTrue(extracted.contains("İhracat notu"))

        let md = ReaderNotesExporter.renderStudyNotebookMarkdown(title: "Relink Defteri", entries: views)
        XCTAssertTrue(md.contains("<svg"))
        XCTAssertTrue(md.contains("Hayri İrdal"))
    }

    @MainActor
    func testWidgetSnapshotStoreAndDeepLinkRouting() async throws {
        let widgetDir = tempRoot.appendingPathComponent("widget-cache", isDirectory: true)
        let pdfA = try makeSamplePDF(named: "opened-late.pdf", pageCount: 2, title: "Son Açılan", author: "Yazar A")
        let pdfB = try makeSamplePDF(named: "unopened-new.pdf", pageCount: 2, title: "Yeni Eklenen", author: "Yazar B")

        let now = Date()
        let booksInput = [
            WidgetSnapshotStore.BookInput(
                id: "b-unopened",
                title: "Yeni Eklenen",
                author: "Yazar B",
                progress: 0,
                format: "PDF",
                lastOpened: Date(timeIntervalSince1970: 0),
                added: now,
                coverFileURL: tempRoot.appendingPathComponent("missing-b.png"),
                bookFileURL: pdfB
            ),
            WidgetSnapshotStore.BookInput(
                id: "b-opened",
                title: "Son Açılan",
                author: "Yazar A",
                progress: 50,
                format: "PDF",
                lastOpened: now.addingTimeInterval(-60),
                added: now.addingTimeInterval(-120),
                coverFileURL: tempRoot.appendingPathComponent("missing-a.png"),
                bookFileURL: pdfA
            ),
        ]
        let sampleScrapPayload = ##"{"template":"dot","landscape":false,"items":[{"id":"q1","kind":"quote","x":40,"y":60,"w":460,"h":120,"text":"Alıntı"}],"strokes":[{"w":4,"c":"#1E1D1B","pts":"50,50 200,50","kind":"pen"}]}"##
        let nbInput = [
            WidgetSnapshotStore.NotebookInput(
                id: "nb-1",
                title: "Çalışma Notum",
                template: "dot",
                cover: "",
                updatedAtMs: 5000,
                pageCount: 2,
                firstPagePayload: sampleScrapPayload
            ),
        ]
        WidgetSnapshotStore.saveSnapshot(books: booksInput, notebooks: nbInput, baseURL: widgetDir, reloadTimelines: false)

        let loaded = try XCTUnwrap(WidgetSnapshotStore.loadSnapshot(baseURL: widgetDir))
        XCTAssertEqual(loaded.books.map(\.id), ["b-opened", "b-unopened"])
        XCTAssertEqual(loaded.notebooks.first?.id, "nb-1")
        XCTAssertNotNil(WidgetSnapshotStore.imageURL(filename: loaded.books.first?.coverFilename, baseURL: widgetDir))
        XCTAssertNotNil(WidgetSnapshotStore.imageURL(filename: loaded.notebooks.first?.thumbFilename, baseURL: widgetDir))

        // Deep-link routing checks in FumihaIosBridge.
        let suite = "fumiha.test.deeplink.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let imported = try await store.importPDF(from: pdfA)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        XCTAssertTrue(bridge.routeDeepLink(try XCTUnwrap(URL(string: "fumiha://open?bookId=\(imported.id)&page=2"))))
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)

        XCTAssertTrue(bridge.routeDeepLink(try XCTUnwrap(URL(string: "fumiha://library"))))
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "library")

        XCTAssertTrue(bridge.routeDeepLink(try XCTUnwrap(URL(string: "fumiha://notes/new"))))
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "notes")
        let createdNbId = bridge.controller.currentState().s(path: "notes.active", default: "")
        XCTAssertFalse(createdNbId.isEmpty)

        XCTAssertTrue(bridge.routeDeepLink(try XCTUnwrap(URL(string: "fumiha://notes"))))
        XCTAssertTrue(bridge.controller.currentState().b(path: "notes.browse", default: false))

        XCTAssertTrue(bridge.routeDeepLink(try XCTUnwrap(URL(string: "fumiha://notes?id=\(createdNbId)"))))
        XCTAssertFalse(bridge.controller.currentState().b(path: "notes.browse", default: true))
        XCTAssertEqual(bridge.controller.currentState().s(path: "notes.active", default: ""), createdNbId)
    }

    @MainActor
    func testWatchRemoteCommandTurnsPagesAndSyncsReaderState() async throws {
        let pdfURL = try makeSamplePDF(named: "watch-remote.pdf", pageCount: 3, title: "Saatler", author: "Tanpınar")
        let suite = "fumiha.test.watchremote.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        _ = try await store.importPDF(from: pdfURL)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        let initial = bridge.watchRemoteStatePayload()
        XCTAssertFalse(initial.inReader)
        XCTAssertFalse(initial.canNext)
        XCTAssertFalse(initial.canPrev)

        let bookUiId = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(bookUiId)")
        let opened = bridge.handleWatchRemoteCommand("sync")
        XCTAssertTrue(opened.inReader)
        XCTAssertEqual(opened.page, 1)
        XCTAssertEqual(opened.pages, 3)
        XCTAssertFalse(opened.canPrev)
        XCTAssertTrue(opened.canNext)

        let page2 = bridge.handleWatchRemoteCommand("next")
        XCTAssertEqual(page2.page, 2)
        XCTAssertTrue(page2.canPrev)
        XCTAssertTrue(page2.canNext)

        let page3 = bridge.handleWatchRemoteCommand("next")
        XCTAssertEqual(page3.page, 3)
        XCTAssertTrue(page3.canPrev)
        XCTAssertFalse(page3.canNext)

        let backToPage2 = bridge.handleWatchRemoteCommand("prev")
        XCTAssertEqual(backToPage2.page, 2)

        bridge.controller.dispatch(action: "libDirect")
        let exited = bridge.watchRemoteStatePayload()
        XCTAssertFalse(exited.inReader)
    }

    @MainActor
    func testWatchRemoteStatsTrackPagesMinutesAndDailyGoal() async throws {
        let pdfURL = try makeSamplePDF(named: "watch-stats.pdf", pageCount: 4, title: "Saatler", author: "Tanpınar")
        let suite = "fumiha.test.watchstats.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }

        let imported = try await store.importPDF(from: pdfURL)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        let bookUiId = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(bookUiId)")
        XCTAssertEqual(bridge.watchRemoteStatePayload().dailyGoalMinutes, 30)

        let page2 = bridge.handleWatchRemoteCommand("next")
        XCTAssertEqual(page2.page, 2)
        XCTAssertEqual(page2.todayPages, 1)

        let page3 = bridge.handleWatchRemoteCommand("next")
        XCTAssertEqual(page3.page, 3)
        XCTAssertEqual(page3.todayPages, 2)

        let backToPage2 = bridge.handleWatchRemoteCommand("prev")
        XCTAssertEqual(backToPage2.page, 2)
        XCTAssertEqual(backToPage2.todayPages, 2)

        let goalUpdated = bridge.handleWatchRemoteCommand("setGoal:45")
        XCTAssertEqual(goalUpdated.dailyGoalMinutes, 45)
        XCTAssertEqual(bridge.dailyReadingGoalMinutes(), 45)
        XCTAssertEqual(bridge.controller.currentState().i(path: "opt.goal", default: 0), 45)

        bridge.controller.dispatch(action: "set:opt.goal:60")
        bridge.persistPreferences()
        XCTAssertEqual(bridge.dailyReadingGoalMinutes(), 60)
        XCTAssertEqual(bridge.watchRemoteStatePayload().dailyGoalMinutes, 60)

        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        try store.database().recordReadingSession(bookId: imported.id, started: nowMs - 180_000, duration: 180_000)

        let withMinutes = bridge.watchRemoteStatePayload()
        XCTAssertGreaterThanOrEqual(withMinutes.todayMinutes, 3)
        XCTAssertGreaterThanOrEqual(withMinutes.weekMinutes, 3)
        XCTAssertGreaterThanOrEqual(withMinutes.streakDays, 1)

        bridge.controller.dispatch(action: "libDirect")
        let exited = bridge.watchRemoteStatePayload()
        XCTAssertFalse(exited.inReader)
        XCTAssertEqual(exited.title, "Saatler")
        XCTAssertEqual(exited.page, 2)
        XCTAssertEqual(exited.pages, 4)
    }

    func testReadingPositionPercent() {
        XCTAssertEqual(ReadingPosition(page: 1, pages: 4, isFlowing: false).percent, 25)
        XCTAssertEqual(ReadingPosition(page: 3, pages: 4, isFlowing: false).percent, 75)
        XCTAssertEqual(ReadingPosition(page: 4, pages: 4, isFlowing: false).percent, 100)

        XCTAssertEqual(ReadingPosition(page: 1, pages: 2, screen: 0, screens: 10, isFlowing: true).percent, 5)
        XCTAssertEqual(ReadingPosition(page: 1, pages: 2, screen: 9, screens: 10, isFlowing: true).percent, 50)
        XCTAssertEqual(ReadingPosition(page: 2, pages: 2, screen: 8, screens: 10, isFlowing: true).percent, 95)
        XCTAssertEqual(ReadingPosition(page: 2, pages: 2, screen: 9, screens: 10, isFlowing: true).percent, 100)

        XCTAssertEqual(ReadingPosition(page: 2, pages: 4, screen: 0, screens: 1, isFlowing: true).percent, 50)

        XCTAssertEqual(ReadingPosition(page: 0, pages: 4, isFlowing: false).page, 1)
        XCTAssertEqual(ReadingPosition(page: 9, pages: 4, isFlowing: false).page, 4)
        let clampedScreens = ReadingPosition(page: 1, pages: 4, screen: 2, screens: 0, isFlowing: true)
        XCTAssertEqual(clampedScreens.screens, 1)
        XCTAssertEqual(clampedScreens.screen, 0)

        XCTAssertEqual(ReadingPosition(page: 1, pages: 4, screen: 3, screens: 10, isFlowing: true).placeInChapter, 0.3)
    }

    /// A trailing margin or the column gap must not add a screen that holds nothing.
    func testFlowPageMathCountsOnlyScreensWithContent() throws {
        let context = try XCTUnwrap(JSContext())
        var exception: String?
        context.exceptionHandler = { _, error in exception = error?.toString() }
        context.evaluateScript(FlowWebReaderView.pageMathScript)
        XCTAssertNil(exception)

        func pages(_ expression: String) throws -> Int {
            XCTAssertNil(exception)
            let value = try XCTUnwrap(context.evaluateScript(expression),
                                      "no value for \(expression)")
            return Int(value.toInt32())
        }

        // Left to right: the last line is on the second screen, though the scroll width is longer.
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfRect({left: 420, right: 700, top: 40}, 393, false, false, 0, 0), 810, 393)"
        ), 2)
        // Paged: the content position does not depend on how far the page has been scrolled.
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfRect({left: 40, right: 300, top: 40}, 393, false, false, 393, 0), 1200, 393)"
        ), 2)
        // Right to left: the last line lies in the left-hand screen.
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfRect({left: -380, right: -20, top: 40}, 393, false, true, 0, 0), 810, 393)"
        ), 2)
        // Vertical: screens stack below, one screen height each.
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfRect({left: 40, right: 300, top: 850}, 800, true, false, 0, 0), 1700, 800)"
        ), 2)
        // The far edge of the last box gives the same screen in each direction.
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfEdge({left: 40, right: 780, top: 40, bottom: 60}, 393, false, false, 0, 0), 810, 393)"
        ), 2)
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfEdge({left: -380, right: -20, top: 40, bottom: 60}, 393, false, true, 0, 0), 810, 393)"
        ), 2)
        XCTAssertEqual(try pages(
            "fumihaPagesFor(fumihaPageOfEdge({left: 40, right: 300, top: 700, bottom: 850}, 800, true, false, 0, 0), 1700, 800)"
        ), 2)
        // Nothing to measure (a picture-only chapter still being parsed): the scroll width remains.
        XCTAssertEqual(try pages("fumihaPagesFor(-1, 1700, 800)"), 3)
    }

    /// A note opens its chapter at the sentence it was taken on, a share of the chapter's text in,
    /// not at the first screen of the chapter.
    func testANoteOpensAtTheSentenceItWasTakenOn() {
        XCTAssertEqual(FumihaIosBridge.flowShare(offset: 0, letters: 200), 0)
        XCTAssertEqual(FumihaIosBridge.flowShare(offset: 100, letters: 200), 0.5)
        // A note on the very last letter still opens inside the chapter, never at its end.
        XCTAssertEqual(FumihaIosBridge.flowShare(offset: 200, letters: 200), 0.999)
        // Nothing to divide: the chapter has no text, or the note kept no offset.
        XCTAssertEqual(FumihaIosBridge.flowShare(offset: 10, letters: 0), 0)
        XCTAssertEqual(FumihaIosBridge.flowShare(offset: -1, letters: 200), 0)
    }

    /// A tap on a highlighted sentence opens that mark's tools, and a tap off the marks turns the
    /// page as it always did. A mark that cannot compare with the caret is not a hit.
    func testATapOpensTheMarkItFallsOn() throws {
        let context = try XCTUnwrap(JSContext())
        context.evaluateScript(FlowWebReaderView.markHitScript)
        let script = """
        (function () {
            function mark(id, from, to) {
                return {id: id, range: {comparePoint: function (node, offset) {
                    if (node.offset < from) return -1;
                    if (node.offset > to) return 1;
                    return 0;
                }}};
            }
            var marks = [
                mark('a', 0, 10),
                mark('b', 20, 30),
                {id: 'gone', range: {comparePoint: function () { throw new Error('gone'); }}}
            ];
            function hit(at) { return fumihaMarkAt({startContainer: {offset: at}, startOffset: 0}, marks); }
            return [hit(5), hit(10), hit(15), hit(25), hit(99)].join(',');
        })()
        """
        let value = try XCTUnwrap(context.evaluateScript(script))
        XCTAssertEqual(value.toString(), "a,a,,b,")
    }

    /// The same words at another place must not take the predecessor of the earlier one.
    func testSpokenSentencePreviousFollowsPositionsNotText() {        var history = SpokenSentenceHistory()
        let first = NSRange(location: 0, length: 10)
        let second = NSRange(location: 20, length: 10)

        XCTAssertNil(history.previous(for: "The first flock crossed.", page: 1, range: first))
        XCTAssertEqual(history.previous(for: "In the town below.", page: 1, range: second),
                       "The first flock crossed.")
        // The same words at the head of the next chapter have no predecessor from the one before.
        XCTAssertNil(history.previous(for: "In the town below.", page: 2, range: second))
        XCTAssertEqual(history.previous(for: "The notebook was older.", page: 2, range: first),
                       "In the town below.")
        // Said again at the same place, it keeps the predecessor it had.
        XCTAssertEqual(history.previous(for: "The notebook was older.", page: 2, range: first),
                       "In the town below.")
    }

    /// The library card reads the same percent the menu shows, also after the app is left.
    @MainActor
    func testStoredProgressMatchesTheMenuAfterAChapterJump() async throws {
        let epub = try makeSampleEPUB(named: "four-chapters.epub", chapterCount: 4)
        let imported = try await store.importBook(from: epub)
        let suite = "fumiha.test.progress.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.refreshCatalog()
        for _ in 0..<50 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }

        let uiId = try XCTUnwrap(bridge.controller.currentState().books.first).id
        bridge.controller.dispatch(action: "open:\(uiId)")
        XCTAssertTrue(bridge.controller.currentState().b(path: "r.epub", default: false))

        // The chapter's own screens say 58; the old page share said 75. The menu shows this percent,
        // and the book record left for the library card must hold the same number.
        let position = ReadingPosition(page: 3, pages: 4, screen: 0, screens: 3, isFlowing: true)
        XCTAssertEqual(position.percent, 58)
        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: [
                "r.page": Int32(position.page),
                "r.part": Int32(position.screen + 1),
                "r.parts": Int32(position.screens),
                "r.progress": Int32(position.percent),
            ]
        ))

        // Back to the library, then the app leaves the screen: both save the book.
        bridge.controller.dispatch(action: "libDirect")
        NotificationCenter.default.post(name: UIApplication.willResignActiveNotification, object: nil)
        try await Task.sleep(for: .milliseconds(150))

        let stored = try XCTUnwrap(try store.database().book(id: imported.id))
        XCTAssertEqual(stored.progress, position.percent)
        // The place is kept by the file it is in, and opens on the same chapter.
        XCTAssertNotNil(BookLocator(stored.location))
        let again = FumihaIosBridge(store: store, defaults: prefs)
        for _ in 0..<50 where again.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        again.controller.dispatch(action: "open:\(try XCTUnwrap(again.controller.currentState().books.first).id)")
        XCTAssertEqual(again.controller.currentState().i(path: "r.page", default: 0), Int32(position.page))
    }

    func testProfilePhotoIsSquaredTo512AndWritten() throws {
        // A wide image, so the square must be cut from the middle and the sides dropped.
        let source = UIGraphicsImageRenderer(size: CGSize(width: 900, height: 600)).image { context in
            UIColor.red.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 900, height: 600))
            UIColor.blue.setFill()
            context.fill(CGRect(x: 450, y: 0, width: 450, height: 600))
        }
        let url = tempRoot.appending(path: "profile/photo.draft.jpg")

        XCTAssertTrue(ProfilePhotoProcessor.write(source, to: url))
        XCTAssertTrue(FileManager.default.fileExists(atPath: url.path))

        let stored = try XCTUnwrap(UIImage(data: Data(contentsOf: url)))
        XCTAssertEqual(stored.size.width, 512)
        XCTAssertEqual(stored.size.height, 512)
    }

    private func makeSampleEPUB(named filename: String, chapterCount: Int) throws -> URL {
        let container = """
        <?xml version="1.0" encoding="UTF-8"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
        </container>
        """
        let items = (1...chapterCount)
            .map { "<item id=\"ch\($0)\" href=\"ch\($0).xhtml\" media-type=\"application/xhtml+xml\"/>" }
            .joined()
        let spine = (1...chapterCount)
            .map { "<itemref idref=\"ch\($0)\"/>" }
            .joined()
        let opf = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Four Chapters</dc:title><dc:creator>Test</dc:creator><dc:language>en</dc:language>
          </metadata>
          <manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>\(items)</manifest>
          <spine toc="ncx">\(spine)</spine>
        </package>
        """
        let navPoints = (1...chapterCount)
            .map { "<navPoint id=\"p\($0)\" playOrder=\"\($0)\"><navLabel><text>Chapter \($0)</text></navLabel><content src=\"ch\($0).xhtml\"/></navPoint>" }
            .joined()
        let ncx = """
        <?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>\(navPoints)</navMap></ncx>
        """
        var entries: [(name: String, data: Data)] = [
            ("mimetype", Data("application/epub+zip".utf8)),
            ("META-INF/container.xml", Data(container.utf8)),
            ("OEBPS/content.opf", Data(opf.utf8)),
            ("OEBPS/toc.ncx", Data(ncx.utf8)),
        ]
        for index in 1...chapterCount {
            let html = "<html><body><h2>Chapter \(index)</h2><p>A sentence in chapter \(index).</p></body></html>"
            entries.append(("OEBPS/ch\(index).xhtml", Data(html.utf8)))
        }
        let url = tempRoot.appending(path: filename)
        try ZipArchive.createStoredArchive(entries: entries).write(to: url)
        return url
    }

    func testPageIndexPdfOutlineIsNotChapters() throws {
        let url = try makeOutlinedPDF(named: "scan.pdf", pageCount: 12, pageIndexed: true)
        let doc = try XCTUnwrap(PDFDocument(url: url))
        XCTAssertEqual(doc.pageCount, 12)
        XCTAssertEqual(OpenedBookDocument.pdf(doc).chapters().count, 0)
    }

    func testRealPdfOutlineStaysChapters() throws {
        let url = try makeOutlinedPDF(named: "chapters.pdf", pageCount: 12, pageIndexed: false)
        let doc = try XCTUnwrap(PDFDocument(url: url))
        let chapters = OpenedBookDocument.pdf(doc).chapters()
        XCTAssertEqual(chapters.map(\.title), ["Chapter 1", "Chapter 2", "Chapter 3"])
        XCTAssertEqual(chapters.map { Int($0.page) }, [1, 5, 9])
    }

    func testFlowStyleCarriesTopAndBottomMargins() {
        let style = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 36, marginBottom: 44, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: false)
        let css = style.buildCssText()
        XCTAssertTrue(css.contains("padding: 36.0px 12.0px 44.0px"))
        XCTAssertTrue(style.layoutSignature.hasSuffix("|36.0|44.0"))
        XCTAssertTrue(style.snapsToLines)
        XCTAssertNotEqual(style.layoutSignature, FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 32, marginBottom: 44, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: false).layoutSignature)
    }

    func testTwoPageSpreadIsTheOnlyChangeToTheLayoutSignature() {
        // With one page the signature is byte for byte the one above: the ink written on every
        // existing EPUB page still belongs to the layout it was drawn in, so updating moves none.
        // The marker is added only when two pages are really shown.
        let one = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 28, marginBottom: 28, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: false, twoPageSpread: false)
        let two = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 28, marginBottom: 28, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: false, twoPageSpread: true)
        XCTAssertEqual(one.layoutSignature, "18.0|serif|400|1.55|24.0|left|false|0.0|0.6|0.0|false|false|")
        XCTAssertEqual(two.layoutSignature, one.layoutSignature + "|spread")

        // The chapter is laid in columns two pages wide, the gutter twice the side margin.
        let oneCss = one.buildCssText()
        let twoCss = two.buildCssText()
        XCTAssertFalse(oneCss.contains("column-count: 2"))
        XCTAssertTrue(twoCss.contains("column-count: 2 !important"))
        XCTAssertTrue(twoCss.contains("column-gap: 24.0px !important"))
    }

    func testVerticalLinesNeverLieAsTwoPages() {
        let style = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 28, marginBottom: 28, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: true, twoPageSpread: true)
        XCTAssertFalse(style.twoPageSpread)
        XCTAssertFalse(style.buildCssText().contains("column-count: 2"))
    }

    /// The window rule: two readable pages (700 dp) and lying across. The same numbers the
    /// Android reader asks core-ui for, tested there at its boundary.
    func testTwoPagesNeedSevenHundredPointsAndALandscapeWindow() {
        XCTAssertTrue(WindowLayoutKt.windowAllowsTwoPages(widthDp: 1280, heightDp: 800))
        XCTAssertTrue(WindowLayoutKt.windowAllowsTwoPages(widthDp: 700, heightDp: 500))
        XCTAssertFalse(WindowLayoutKt.windowAllowsTwoPages(widthDp: 699, heightDp: 500))
        XCTAssertFalse(WindowLayoutKt.windowAllowsTwoPages(widthDp: 800, heightDp: 1280))
    }

    func testALoneColumnStandsInTheMiddleOfAnIPadOnItsSide() {
        func shift(_ width: CGFloat, _ height: CGFloat, tablet: Bool = true, twoColumns: Bool = true, lone: Bool = true) -> CGFloat {
            FlowWebReaderView.loneColumnShift(size: CGSize(width: width, height: height), scale: 2, tablet: tablet,
                twoColumns: twoColumns, lone: lone)
        }
        XCTAssertEqual(shift(1366, 1024), 341.5)
        XCTAssertEqual(shift(1323, 992), 331)
        XCTAssertEqual(shift(1366, 1024, lone: false), 0)
        XCTAssertEqual(shift(1366, 1024, twoColumns: false), 0)
        XCTAssertEqual(shift(1024, 1366), 0)
        XCTAssertEqual(shift(932, 430, tablet: false), 0)
    }

    /// Both columns of a spread are on one screen: the left page and the right page answer with
    /// the same page number, and the next screen starts after both.
    func testTheTwoColumnsOfASpreadAreOnePage() throws {
        let context = try XCTUnwrap(JSContext())
        var exception: String?
        context.exceptionHandler = { _, error in exception = error?.toString() }
        context.evaluateScript(FlowWebReaderView.pageMathScript)
        XCTAssertNil(exception)
        func page(_ expression: String) throws -> Int {
            XCTAssertNil(exception)
            let value = try XCTUnwrap(context.evaluateScript(expression), "no value for \(expression)")
            return Int(value.toInt32())
        }
        XCTAssertEqual(try page("fumihaPageOfRect({left: 40, right: 460, top: 40}, 1000, false, false, 0, 0)"), 0)
        XCTAssertEqual(try page("fumihaPageOfRect({left: 540, right: 960, top: 40}, 1000, false, false, 0, 0)"), 0)
        XCTAssertEqual(try page("fumihaPageOfRect({left: 40, right: 460, top: 40}, 1000, false, false, 1000, 0)"), 1)
        // Right to left the first page is the right-hand column, and both columns still share it.
        XCTAssertEqual(try page("fumihaPageOfRect({left: 540, right: 960, top: 40}, 1000, false, true, 0, 0)"), 0)
        XCTAssertEqual(try page("fumihaPageOfRect({left: 40, right: 460, top: 40}, 1000, false, true, 0, 0)"), 0)
        XCTAssertEqual(try page("fumihaPageOfRect({left: 540, right: 960, top: 40}, 1000, false, true, -1000, 0)"), 1)
    }

    func testLegacyMarginsKeepTheOldLayoutSignature() {
        // A reader who changes nothing must keep the layout key of the previous version, or the
        // ink on every existing EPUB page would no longer belong to the layout it was drawn in.
        let legacy = FlowTypographyStyle(
            fontSize: 18, fontFamily: "serif", fontWeight: "400", lineHeight: 1.55, margin: 24,
            marginTop: 28, marginBottom: 28, align: "left", hyphenate: false, indent: 0,
            paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false, background: "paper",
            night: false, verticalRTL: false)
        XCTAssertEqual(legacy.layoutSignature,
                       "18.0|serif|400|1.55|24.0|left|false|0.0|0.6|0.0|false|false|")
        XCTAssertFalse(legacy.snapsToLines)
        // The default style starts at that edge too.
        XCTAssertEqual(FlowTypographyStyle.default.marginTop, FlowTypographyStyle.legacyEdge)
        XCTAssertEqual(FlowTypographyStyle.default.marginBottom, FlowTypographyStyle.legacyEdge)
        XCTAssertFalse(FlowTypographyStyle.default.snapsToLines)
    }

    /// A PDF written out with its outline in the file: either a label for every page, as a scanning
    /// tool leaves it, or three chapters. Written by hand because an outline added to a document
    /// that was only opened is not saved when it is written back.
    private func makeOutlinedPDF(named filename: String, pageCount: Int, pageIndexed: Bool) throws -> URL {
        let url = tempRoot.appending(path: filename)
        let entries: [(label: String, pageIndex: Int)] = pageIndexed
            ? (0..<pageCount).map { ("Book h - \(String(format: "%04d", $0 + 1))", $0) }
            : [("Chapter 1", 0), ("Chapter 2", 4), ("Chapter 3", 8)]
        let pageObject = { (index: Int) in 3 + index }
        let outlineRoot = 3 + pageCount
        let firstItem = outlineRoot + 1
        let lastObject = 3 + pageCount + entries.count

        var objects: [Int: String] = [:]
        objects[1] = "<< /Type /Catalog /Pages 2 0 R /Outlines \(outlineRoot) 0 R >>"
        let kids = (0..<pageCount).map { "\(pageObject($0)) 0 R" }.joined(separator: " ")
        objects[2] = "<< /Type /Pages /Count \(pageCount) /Kids [\(kids)] >>"
        for index in 0..<pageCount {
            objects[pageObject(index)] = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 420] >>"
        }
        for (index, entry) in entries.enumerated() {
            let number = firstItem + index
            var item = "<< /Title (\(entry.label)) /Parent \(outlineRoot) 0 R " +
                "/Dest [\(pageObject(entry.pageIndex)) 0 R /Fit]"
            if index > 0 { item += " /Prev \(number - 1) 0 R" }
            if index < entries.count - 1 { item += " /Next \(number + 1) 0 R" }
            objects[number] = item + " >>"
        }
        objects[outlineRoot] = "<< /Type /Outlines /First \(firstItem) 0 R " +
            "/Last \(firstItem + entries.count - 1) 0 R /Count \(entries.count) >>"

        var data = Data("%PDF-1.4\n".utf8)
        var offsets: [Int: Int] = [:]
        for number in 1...lastObject {
            guard let body = objects[number] else { continue }
            offsets[number] = data.count
            data.append(Data("\(number) 0 obj\n\(body)\nendobj\n".utf8))
        }
        let xrefStart = data.count
        var xref = "xref\n0 \(lastObject + 1)\n0000000000 65535 f \n"
        for number in 1...lastObject {
            if let offset = offsets[number] {
                xref += String(format: "%010d 00000 n \n", offset)
            } else {
                xref += "0000000000 65535 f \n"
            }
        }
        xref += "trailer\n<< /Size \(lastObject + 1) /Root 1 0 R >>\nstartxref\n\(xrefStart)\n%%EOF\n"
        data.append(Data(xref.utf8))
        try data.write(to: url)

        let reopened = try XCTUnwrap(PDFDocument(url: url))
        XCTAssertEqual(reopened.outlineRoot?.numberOfChildren, entries.count)
        return url
    }

    // MARK: - Messages, deletion, and the look of one book

    /// A message written in one language is wrong for every other reader. Every reader message is
    /// localized, and this fails on a new one that is not.
    func testEveryReaderMessageIsLocalized() throws {
        let source = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .appendingPathComponent("Fumiha/FumihaIosBridge.swift")
        let text = try String(contentsOf: source, encoding: .utf8)
        let fixed = text.split(separator: "\n").filter { $0.contains("showMessage(\"") }
        XCTAssertTrue(fixed.isEmpty, "Fixed-text messages must be localized: \(fixed)")
    }

    @MainActor
    func testDeletingABookTakesItsMarksAndInkButNotItsNotebooksOrQuotes() async throws {
        let url = try makeSamplePDF(named: "delete.pdf", pageCount: 2, title: nil, author: nil)
        let book = try await store.importPDF(from: url)
        let db = try store.database()
        try db.saveReaderAttachment(bookId: book.id, kind: "ink", slot: "1", payload: "[]")
        try db.saveAnnotation(CatalogAnnotationRecord(id: "a1", fields: [
            "page": NSNumber(value: 1), "text": "a sentence", "style": "highlight",
        ]), bookId: book.id)
        try db.saveStudyNotebook(CatalogStudyNotebook(
            id: "nb-keep", title: "Notes", template: "dot", bookId: book.id,
            updatedAt: 1, cover: "", deletedAt: 0
        ))
        try db.saveStudyEntry(CatalogStudyEntry(
            id: "e-keep", notebookId: "nb-keep", kind: "quote", body: "", quote: "a sentence",
            bookId: book.id, bookTitle: book.title, page: 1, location: nil, inkPayload: nil,
            createdAt: 1, sortOrder: 0
        ))
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiId = try XCTUnwrap(controller.currentState().books.first?.id)
        controller.dispatch(action: "set:lib.book:\(uiId)")
        controller.dispatch(action: "catalog:delete")

        XCTAssertTrue(try db.readerAttachments(bookId: book.id, kind: "ink").isEmpty)
        XCTAssertTrue(try db.annotations(bookId: book.id).isEmpty)
        let remaining = try await store.books()
        XCTAssertTrue(remaining.isEmpty)
        // A notebook made for the book, and a quote it holds, are not the book's own marks.
        XCTAssertTrue(try db.studyNotebooks(binned: false).contains { $0.id == "nb-keep" })
        XCTAssertTrue(try db.studyEntries(notebookId: "nb-keep").contains { $0.bookId == book.id })
    }

    /// A book with a mark, a note, ink, a bookmark and a place, as the tests of its removal need it.
    @MainActor
    private func bookWithMarks(_ name: String) async throws -> Fumiha.Book {
        var book = try await store.importPDF(from: makeSamplePDF(named: "\(name).pdf", pageCount: 3, title: name, author: nil))
        book.page = 2
        book.bookmarks = [1, 3]
        try store.save(book)
        let db = try store.database()
        try db.saveReaderAttachment(bookId: book.id, kind: "ink", slot: "1", payload: "[]")
        try db.saveAnnotation(CatalogAnnotationRecord(id: "mark-\(name)", fields: [
            "page": NSNumber(value: 1), "text": "a sentence", "style": "highlight", "note": "a thought",
        ]), bookId: book.id)
        return book
    }

    @MainActor
    private func assertWhole(_ book: Fumiha.Book, file: StaticString = #filePath, line: UInt = #line) async throws {
        let db = try store.database()
        let kept = try await store.books().first { $0.id == book.id }
        XCTAssertEqual(kept?.page, 2, file: file, line: line)
        XCTAssertEqual(kept?.bookmarks, [1, 3], file: file, line: line)
        XCTAssertEqual(try db.readerAttachments(bookId: book.id, kind: "ink").count, 1, file: file, line: line)
        XCTAssertEqual(try db.annotations(bookId: book.id).count, 1, file: file, line: line)
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.bookFile(book).path), file: file, line: line)
    }

    @MainActor
    private func assertGone(_ book: Fumiha.Book, file: StaticString = #filePath, line: UInt = #line) throws {
        let db = try store.database()
        XCTAssertNil(try db.book(id: book.id), file: file, line: line)
        XCTAssertTrue(try db.readerAttachments(bookId: book.id, kind: "ink").isEmpty, file: file, line: line)
        XCTAssertTrue(try db.annotations(bookId: book.id).isEmpty, file: file, line: line)
        XCTAssertFalse(FileManager.default.fileExists(atPath: store.root.appending(path: book.id).path), file: file, line: line)
        XCTAssertFalse(store.removedBooks().contains(book.id), file: file, line: line)
    }

    @MainActor
    private func waitForBooks(_ count: Int, in controller: FumihaIosController) async throws {
        for _ in 0..<150 where controller.currentState().books.count != count {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertEqual(controller.currentState().books.count, count)
    }

    @MainActor
    func testARemovedBookComesBackWithAllThatWasInIt() async throws {
        let book = try await bookWithMarks("Undo")
        let bridge = FumihaIosBridge(store: store)
        let controller = bridge.controller
        try await waitForBooks(1, in: controller)
        controller.dispatch(action: "info:\(try XCTUnwrap(controller.currentState().books.first?.id))")
        controller.dispatch(action: "catalog:remove")
        // Touched twice, it is removed once and can still come back.
        controller.dispatch(action: "catalog:remove")
        XCTAssertEqual(controller.currentState().s(path: "sheet", default: ""), "")
        XCTAssertEqual(controller.currentState().removedBooks()?.title, "Undo")
        try await waitForBooks(0, in: controller)
        let hidden = try await store.books()
        XCTAssertTrue(hidden.isEmpty)

        controller.dispatch(action: "catalog:putBack")
        try await waitForBooks(1, in: controller)
        XCTAssertNil(controller.currentState().removedBooks())
        XCTAssertTrue(store.removedBooks().isEmpty)
        try await assertWhole(book)
        // Nothing is left that would delete it later.
        store.finishRemovals()
        try await assertWhole(book)
    }

    @MainActor
    func testARemovedBookIsDeletedOnceTheOfferHasGone() async throws {
        let book = try await bookWithMarks("Late")
        let bridge = FumihaIosBridge(store: store)
        bridge.removedBooksStay = .milliseconds(200)
        let controller = bridge.controller
        try await waitForBooks(1, in: controller)
        controller.dispatch(action: "set:lib.book:\(try XCTUnwrap(controller.currentState().books.first?.id))")
        controller.dispatch(action: "catalog:remove")
        XCTAssertNotNil(try store.database().book(id: book.id))
        for _ in 0..<150 where controller.currentState().removedBooks() != nil {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertNil(controller.currentState().removedBooks())
        try assertGone(book)
        controller.dispatch(action: "catalog:putBack")
        try assertGone(book)
    }

    @MainActor
    func testAnAppClosedWhileTheOfferStandsFinishesTheRemovalWhenItStarts() async throws {
        let book = try await bookWithMarks("Closed")
        let other = try await bookWithMarks("Stays")
        try store.setAside([book.id])
        try await assertWhole(other)
        // The next start opens the same folder anew.
        store = BookStore(root: store.root)
        let bridge = FumihaIosBridge(store: store)
        try assertGone(book)
        try await waitForBooks(1, in: bridge.controller)
        try await assertWhole(other)
    }

    /// An app closed between the record and the file: what is left of the book goes at the next start.
    @MainActor
    func testARemovalCutShortIsFinished() async throws {
        let book = try await bookWithMarks("Half")
        try store.setAside([book.id])
        try store.database().removeBook(id: book.id)
        store = BookStore(root: store.root)
        store.finishRemovals()
        try assertGone(book)
    }

    @MainActor
    func testSeveralBooksRemovedTogetherComeBackTogether() async throws {
        let books = [try await bookWithMarks("One"), try await bookWithMarks("Two"), try await bookWithMarks("Three")]
        let bridge = FumihaIosBridge(store: store)
        let controller = bridge.controller
        try await waitForBooks(3, in: controller)
        controller.dispatch(action: "select")
        for shown in controller.currentState().books where shown.t != "Three" {
            controller.dispatch(action: "book:\(shown.id)")
        }
        controller.dispatch(action: "catalog:remove")
        XCTAssertFalse(controller.currentState().b(path: "lib.select", default: true))
        XCTAssertEqual(controller.currentState().removedBooks()?.ids.count, 2)
        try await waitForBooks(1, in: controller)
        controller.dispatch(action: "catalog:putBack")
        try await waitForBooks(3, in: controller)
        for book in books { try await assertWhole(book) }
    }

    @MainActor
    func testAnotherRemovalEndsTheOfferOfTheOneBefore() async throws {
        let first = try await bookWithMarks("First")
        let second = try await bookWithMarks("Second")
        let bridge = FumihaIosBridge(store: store)
        let controller = bridge.controller
        try await waitForBooks(2, in: controller)
        for title in ["First", "Second"] {
            let id = try XCTUnwrap(controller.currentState().books.first { $0.t == title }?.id)
            controller.dispatch(action: "set:lib.book:\(id)")
            controller.dispatch(action: "catalog:remove")
        }
        try assertGone(first)
        controller.dispatch(action: "catalog:putBack")
        try await waitForBooks(1, in: controller)
        try await assertWhole(second)
    }

    @MainActor
    func testABookAddedAgainAfterItsRemovalIsNotDeleted() async throws {
        let book = try await bookWithMarks("Again")
        try store.setAside([book.id])
        _ = try await store.importPDF(from: tempRoot.appending(path: "Again.pdf"))
        store.finishRemovals()
        try await assertWhole(book)
    }

    @MainActor
    func testHidingABookKeepsIt() async throws {
        let url = try makeSamplePDF(named: "hide.pdf", pageCount: 1, title: nil, author: nil)
        _ = try await store.importPDF(from: url)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiId = try XCTUnwrap(controller.currentState().books.first?.id)
        controller.dispatch(action: "set:lib.book:\(uiId)")
        controller.dispatch(action: "catalog:hide")
        let kept = try await store.books()
        XCTAssertEqual(kept.count, 1)
    }

    @MainActor
    func testGoBackReturnsToThePageAJumpLeft() async throws {
        let epub = try makeSampleEPUB(named: "jump.epub", chapterCount: 3)
        _ = try await store.importBook(from: epub)
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        bridge.refreshCatalog()
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let controller = bridge.controller
        let uiId = try XCTUnwrap(controller.currentState().books.first?.id)
        controller.dispatch(action: "open:\(uiId)")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 1)
        XCTAssertFalse(controller.currentState().b(path: "r.canReturn", default: true))

        // A jump from the contents leaves the page it was made from.
        controller.dispatch(action: "jump:2")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertTrue(controller.currentState().b(path: "r.canReturn", default: false))
        XCTAssertEqual(controller.currentState().i(path: "r.prev", default: 0), 1)

        controller.dispatch(action: "backpos")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 1)
        XCTAssertFalse(controller.currentState().b(path: "r.canReturn", default: true))
    }

    @MainActor
    func testDeletingAShelfClosesItsSheetAndReturnsToEveryShelf() async throws {
        let first = try store.createShelf(name: "First")
        _ = try store.createShelf(name: "Second")
        let bridge = FumihaIosBridge(store: store)
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        for _ in 0..<100 where (controller.currentState().catalog?.shelves.count ?? 0) < 2 {
            try await Task.sleep(for: .milliseconds(20))
        }
        controller.dispatch(action: "set:lib.source:shelves")
        controller.dispatch(action: "shelf:0")
        controller.dispatch(action: "sheet:deleteShelf")
        XCTAssertEqual(controller.currentState().i(path: "lib.shelf", default: -1), 0)

        controller.dispatch(action: "catalog:deleteShelf:\(first.id)")
        // The sheet goes with the shelf; leaving it open would name whatever took its place.
        XCTAssertNil(controller.currentState().value(path: "lib.shelf"))
        XCTAssertTrue(controller.currentState().s(path: "sheet", default: "").isEmpty)
        XCTAssertEqual(try store.shelves().map(\.name), ["Second"])
    }

    @MainActor
    func testThisBooksLookDoesNotChangeTheDefaults() async throws {
        let epub = try makeSampleEPUB(named: "look.epub", chapterCount: 2)
        let book = try await store.importBook(from: epub)
        let suite = "fumiha.test.look.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        bridge.refreshCatalog()
        for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
            try await Task.sleep(for: .milliseconds(20))
        }
        let uiId = try XCTUnwrap(bridge.controller.currentState().books.first?.id)
        bridge.controller.dispatch(action: "open:\(uiId)")
        bridge.controller.dispatch(action: "set:r.scope:book")
        bridge.controller.dispatch(action: "set:r.f.size:31")
        bridge.persistPreferences()

        let stored = prefs.dictionary(forKey: "fumiha.ui.prefs.v1") ?? [:]
        XCTAssertNil(stored["r.f.size"], "This book's look must not become every book's default")
        let bookLook = prefs.dictionary(forKey: "fumiha.book.appearance.v1.\(book.id)") ?? [:]
        XCTAssertEqual((bookLook["r.f.size"] as? NSNumber)?.doubleValue, 31.0)
    }

    @MainActor
    func testABookRemembersTheNotebookItWasUsedWith() throws {
        let suite = "fumiha.test.notebook.\(UUID().uuidString)"
        let prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { prefs.removePersistentDomain(forName: suite) }
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        defer { withExtendedLifetime(bridge) {} }
        let db = try store.database()
        try db.saveStudyNotebook(CatalogStudyNotebook(
            id: "nb-book", title: "Book notes", template: "dot", bookId: nil,
            updatedAt: 1, cover: "", deletedAt: 0
        ))
        let book = Book(id: "book-key", filename: "book.epub", format: "EPUB", title: "Book", pages: 2)
        prefs.set("nb-book", forKey: "fumiha.book.notebook.v1.\(book.id)")
        XCTAssertEqual(
            bridge.ensureBookNotebookId(in: db, book: book, state: bridge.controller.currentState(), nowMs: 2),
            "nb-book"
        )
    }

    func testTheSystemResumesOnlyAnInterruptionItStarted() {
        typealias Outcome = BookSpeaker.InterruptionOutcome
        typealias Options = AVAudioSession.InterruptionOptions
        // A call begins while reading: the reading waits, not as the person's pause.
        XCTAssertEqual(BookSpeaker.interruptionOutcome(
            kind: .began, options: [], active: true, paused: false, interruptedBySystem: false
        ), .pause)
        // The call ends and the system says the reading may go on: it does.
        XCTAssertEqual(BookSpeaker.interruptionOutcome(
            kind: .ended, options: [.shouldResume], active: true, paused: true, interruptedBySystem: true
        ), .resume)
        // Without the system's word, or for a pause the person made, nothing resumes by itself.
        XCTAssertEqual(BookSpeaker.interruptionOutcome(
            kind: .ended, options: [], active: true, paused: true, interruptedBySystem: true
        ), .none)
        XCTAssertEqual(BookSpeaker.interruptionOutcome(
            kind: .ended, options: [.shouldResume], active: true, paused: true, interruptedBySystem: false
        ), .none)
    }

    func testTheIosLibrarySaysWhatItsRemovalAndSleepTimerReallyDo() {
        let state = FumihaIosRootKt.applyCatalogSnapshot(
            state: FumihaIosRootKt.initialIosState(),
            books: [], shelves: [], recent: [], loading: false, appVersion: "1", sources: [], elsewhere: [], finishedElsewhere: 0
        )
        // Removing a book here deletes it for good, and the sleep timer is kept.
        XCTAssertEqual(state.catalog?.removeDeletesBook, true)
        XCTAssertEqual(state.catalog?.supportsSleepTimer, true)
    }

    private func makeSamplePDF(
        named filename: String,
        pageCount: Int,
        title: String?,
        author: String?
    ) throws -> URL {
        let url = tempRoot.appending(path: filename)
        var info: [String: Any] = [:]
        if let title { info[kCGPDFContextTitle as String] = title }
        if let author { info[kCGPDFContextAuthor as String] = author }

        let format = UIGraphicsPDFRendererFormat()
        format.documentInfo = info

        let bounds = CGRect(x: 0, y: 0, width: 300, height: 420)
        let renderer = UIGraphicsPDFRenderer(bounds: bounds, format: format)
        try renderer.writePDF(to: url) { context in
            for page in 1...pageCount {
                context.beginPage()
                let text = "Page \(page)" as NSString
                text.draw(at: CGPoint(x: 32, y: 32), withAttributes: [
                    .font: UIFont.systemFont(ofSize: 18),
                ])
            }
        }
        return url
    }

    @MainActor
    func testTheReaderKeyCommandsHoldTheSharedShortcutsAndRunTheirActions() throws {
        var dispatched: [String] = []
        var context = ReaderKeyContext()
        context.reader = true
        context.page = 25
        context.pageKeysFree = true
        context.quotes = [
            BookQuote(page: 20, noteId: "nb-1", bookId: 4, entryId: "q-b"),
            BookQuote(page: 30, noteId: "nb-1", bookId: 4, entryId: "q-c"),
        ]
        let shortcuts = ReaderKeyCommands(dispatch: { dispatched.append($0) }, context: { context })
        let host = FumihaWindowHostController(content: UIViewController(), shortcuts: shortcuts)
        let all = try XCTUnwrap(host.keyCommands)
        // Escape closes what is open, not a shared shortcut; it is checked on its own below.
        XCTAssertTrue(all.contains { $0.input == UIKeyCommand.inputEscape })
        let commands = all.filter { $0.input != UIKeyCommand.inputEscape }

        XCTAssertEqual(commands.map { $0.input }, [
            UIKeyCommand.inputLeftArrow, UIKeyCommand.inputRightArrow,
            " ", " ", "f", "n", "d", "[", "]",
        ])
        XCTAssertEqual(commands.map { $0.modifierFlags }, [[], [], [], .shift, .command, .command, .command, .command, .command])
        XCTAssertEqual(commands.map { $0.discoverabilityTitle }, [
            "Previous page", "Next page", "Next page", "Previous page",
            "Find in book", "New notebook page", "Notebook beside the book",
            "Previous quote", "Next quote",
        ])

        for command in commands { shortcuts.handleShortcut(command) }
        XCTAssertEqual(dispatched, [
            "turn:-1", "turn:1", "turn:1", "turn:-1",
            "find", "noteNewPage", "split:text",
            "noteCiteJump:nb-1:4:20:q-b", "noteCiteJump:nb-1:4:30:q-c",
        ])
    }

    func testThePageKeysStepAsideWhileATextFieldWaitsForThem() {
        var context = ReaderKeyContext()
        context.reader = true
        context.pageKeysFree = false
        let shortcuts = ReaderKeyCommands(dispatch: { _ in }, context: { context })
        // The command keys carry no text, so they stay; the arrows and the space bar do not. Escape
        // closes what is open and carries no text either.
        XCTAssertEqual(shortcuts.keyCommands().map { $0.input }, ["f", "n", "d", "[", "]", UIKeyCommand.inputEscape])
    }

    func testAShortcutStaysOffOnAnotherScreen() {
        var dispatched: [String] = []
        var context = ReaderKeyContext()
        context.notes = true
        context.pageKeysFree = true
        var shortcuts = ReaderKeyCommands(dispatch: { dispatched.append($0) }, context: { context })
        for command in shortcuts.keyCommands() { shortcuts.handleShortcut(command) }
        // On the notebook's own screen only a new page is offered.
        XCTAssertEqual(dispatched, ["noteNewPage"])

        context.notes = false
        shortcuts = ReaderKeyCommands(dispatch: { dispatched.append($0) }, context: { context })
        for command in shortcuts.keyCommands() { shortcuts.handleShortcut(command) }
        XCTAssertEqual(dispatched, ["noteNewPage"])
    }
}

/// A token store in memory, for the Drive tests; the Keychain is tested on its own.
private final class MemoryTokenStore: TokenStoring, @unchecked Sendable {
    private var values: [String: String] = [:]

    func read(_ account: String) -> String? { values[account] }

    func write(_ value: String?, account: String) throws {
        values[account] = value
    }

    func clear() { values.removeAll() }
}

/// Answers Drive and Google requests from a closure, so no test touches the network.
private final class StubURLProtocol: URLProtocol {
    nonisolated(unsafe) static var handler: ((URLRequest) throws -> (Int, [String: String], Data))?

    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        guard let handler = Self.handler else {
            client?.urlProtocol(self, didFailWithError: URLError(.unsupportedURL))
            return
        }
        do {
            let (status, headers, data) = try handler(request)
            let response = HTTPURLResponse(
                url: request.url!,
                statusCode: status,
                httpVersion: "HTTP/1.1",
                headerFields: headers
            )!
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: data)
            client?.urlProtocolDidFinishLoading(self)
        } catch {
            client?.urlProtocol(self, didFailWithError: error)
        }
    }

    override func stopLoading() {}
}

private func requestBody(_ request: URLRequest) -> Data {
    if let body = request.httpBody { return body }
    guard let stream = request.httpBodyStream else { return Data() }
    stream.open()
    defer { stream.close() }
    var data = Data()
    var buffer = [UInt8](repeating: 0, count: 4096)
    while stream.hasBytesAvailable {
        let read = stream.read(&buffer, maxLength: buffer.count)
        if read <= 0 { break }
        data.append(buffer, count: read)
    }
    return data
}

final class DriveSyncTests: XCTestCase {
    private var folder: URL!
    private var defaults: UserDefaults!
    private var suite: String!

    override func setUpWithError() throws {
        try super.setUpWithError()
        folder = FileManager.default.temporaryDirectory
            .appending(path: "drive-sync-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        suite = "drive-test-\(UUID().uuidString)"
        defaults = UserDefaults(suiteName: suite)!
    }

    override func tearDownWithError() throws {
        StubURLProtocol.handler = nil
        defaults.removePersistentDomain(forName: suite)
        try? FileManager.default.removeItem(at: folder)
        try super.tearDownWithError()
    }

    private func session() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        return URLSession(configuration: configuration)
    }

    private func drive(clientID: String = "123456.apps.googleusercontent.com", tokens: MemoryTokenStore? = nil) -> DriveSync {
        let store = tokens ?? signedInTokens()
        return DriveSync(
            clientID: clientID,
            tokens: store,
            defaults: defaults,
            support: folder.appendingPathComponent("kept", isDirectory: true),
            session: session()
        )
    }

    private func signedInTokens() -> MemoryTokenStore {
        let tokens = MemoryTokenStore()
        try? tokens.write("refresh-test", account: "refresh")
        try? tokens.write("access-test", account: "access")
        try? tokens.write(String(Date().timeIntervalSince1970 + 3600), account: "expires")
        return tokens
    }

    private func state(_ notebooks: [String]) -> SyncState {
        SyncState(library: LibraryBackup(
            shelves: [],
            books: [],
            studyNotebooks: notebooks.map {
                BackupStudyNotebook(id: $0, title: $0, template: "dot", bookId: nil, bookKey: nil, updatedAt: 10, cover: "")
            },
            studyEntries: [],
            studyPages: []
        ), settings: [:], settingsAt: 0, generation: "", profile: nil, readingLog: nil)
    }

    private func notebooks(_ raw: String) throws -> [String] {
        try XCTUnwrap(SyncState.companion.fromJson(raw: raw))
            .library.studyNotebooks.map(\.id).sorted()
    }

    func testPKCEVerifierAndChallenge() {
        // The verifier and challenge from RFC 7636, Appendix B.
        XCTAssertEqual(
            PKCE.challenge(for: "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        )
        let verifier = PKCE.verifier()
        XCTAssertEqual(verifier.count, 43)
        XCTAssertNil(verifier.rangeOfCharacter(from: CharacterSet(charactersIn: "+/=")))
    }

    func testKeychainKeepsTokensUnderItsService() throws {
        let service = "io.github.zaryob.fumiha.tests.\(UUID().uuidString)"
        let store = KeychainTokenStore(service: service)
        defer { store.clear() }
        XCTAssertNil(store.read("refresh"))
        try store.write("first", account: "refresh")
        XCTAssertEqual(store.read("refresh"), "first")
        try store.write("second", account: "refresh")
        XCTAssertEqual(store.read("refresh"), "second")
        try store.write(nil, account: "refresh")
        XCTAssertNil(store.read("refresh"))
    }

    func testDriveIsHiddenWithoutAClientID() {
        XCTAssertFalse(drive(clientID: "").available)
        XCTAssertFalse(drive(clientID: "$(FUMIHA_GOOGLE_IOS_CLIENT_ID)").available)
        XCTAssertTrue(drive(clientID: "123456.apps.googleusercontent.com").available)
    }

    func testBothProvidersCanBeOn() {
        let icloud = ICloudSync(
            remote: folder.appendingPathComponent("icloud.json"),
            support: folder.appendingPathComponent("icloud", isDirectory: true),
            defaults: defaults
        )
        let sync = drive()
        XCTAssertFalse(sync.active || icloud.enabled)
        icloud.enabled = true
        sync.enabled = true
        XCTAssertTrue(sync.active && icloud.enabled)
        // Turned off, one leaves the other as it is and keeps its account.
        sync.enabled = false
        XCTAssertTrue(icloud.enabled && sync.connected)
    }

    /// With both on, what one cloud brings goes to the other, removals too, and one out of reach does not stop the other.
    @MainActor
    func testTheAppStandsBetweenICloudAndDrive() async throws {
        let cloud = folder.appendingPathComponent("icloud.json")
        try state(["m"]).toJson().write(to: cloud, atomically: true, encoding: .utf8)
        nonisolated(unsafe) var remote = state(["k", "n"]).toJson()
        nonisolated(unsafe) var reachable = true
        StubURLProtocol.handler = { request in
            let url = request.url!
            guard reachable else { return (503, [:], Data()) }
            if url.host == "oauth2.googleapis.com" {
                return (200, [:], Data(#"{"access_token":"access-test","expires_in":3600}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files" {
                return (200, [:], Data(#"{"files":[{"id":"file-1"}]}"#.utf8))
            }
            if request.httpMethod == "GET", url.query?.contains("alt=media") == true {
                return (200, ["ETag": "\"v1\""], Data(remote.utf8))
            }
            if request.httpMethod == "GET" {
                return (200, ["ETag": "\"v1\""], Data(#"{"md5Checksum":"\#(md5(remote))"}"#.utf8))
            }
            remote = String(decoding: requestBody(request), as: UTF8.self)
            return (200, [:], Data("{}".utf8))
        }
        let icloud = ICloudSync(remote: cloud, support: folder.appendingPathComponent("icloud", isDirectory: true), defaults: defaults)
        let google = drive()
        icloud.enabled = true
        google.enabled = true
        let store = BookStore(root: folder.appendingPathComponent("Books", isDirectory: true))
        let bridge = FumihaIosBridge(store: store, defaults: defaults, icloud: icloud, drive: google)
        func kept() throws -> [String] { try store.database().studyNotebooks(binned: false).map(\.id).sorted() }
        func inICloud() throws -> [String] { try notebooks(String(contentsOf: cloud, encoding: .utf8)) }
        func until(_ ids: [String], _ read: () throws -> [String], line: UInt = #line) async throws {
            for _ in 0..<200 where (try? read()) != ids { try await Task.sleep(for: .milliseconds(25)) }
            XCTAssertEqual(try read(), ids, line: line)
        }
        // The app syncs as it starts.
        try await until(["k", "m", "n"], kept)
        try await until(["k", "m", "n"], inICloud)
        XCTAssertEqual(try notebooks(remote), ["k", "m", "n"])

        // A device on Drive alone removed one that came from iCloud.
        let agreed = try XCTUnwrap(SyncState.companion.fromJson(raw: remote))
        let left = agreed.library.studyNotebooks.filter { $0.id != "m" }
        remote = agreed.doCopy(
            library: LibraryBackup(shelves: [], books: [], studyNotebooks: left, studyEntries: [], studyPages: []),
            settings: agreed.settings, settingsAt: agreed.settingsAt, generation: agreed.generation, profile: agreed.profile, readingLog: agreed.readingLog
        ).toJson()
        try await Task.sleep(for: .milliseconds(200))
        bridge.syncNow(quiet: false)
        try await until(["k", "n"], inICloud)
        try await until(["k", "n"], kept)

        // Drive is out of reach: iCloud goes on, and Drive catches up later.
        reachable = false
        try await Task.sleep(for: .milliseconds(200))
        try store.database().saveStudyNotebook(CatalogStudyNotebook(id: "z", title: "z", template: "dot", bookId: nil, updatedAt: 20, cover: "", deletedAt: 0))
        bridge.syncNow(quiet: false)
        try await until(["k", "n", "z"], inICloud)
        XCTAssertEqual(try notebooks(remote), ["k", "n"])
        reachable = true
        try await Task.sleep(for: .milliseconds(200))
        bridge.syncNow(quiet: false)
        try await until(["k", "n", "z"], { try notebooks(remote) })
    }

    func testDriveSyncCreatesTheFileAndAgreesOnlyOnceTaken() async throws {
        var remote: String?
        var created = false
        let sync = drive()
        StubURLProtocol.handler = { request in
            let url = request.url!
            if url.host == "oauth2.googleapis.com" {
                return (200, [:], Data(#"{"access_token":"access-test","expires_in":3600}"#.utf8))
            }
            if request.httpMethod == "POST", url.path == "/upload/drive/v3/files" {
                created = true
                remote = jsonPart(of: requestBody(request))
                return (200, [:], Data(#"{"id":"file-1"}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files" {
                return (200, [:], Data(#"{"files":[]}"#.utf8))
            }
            XCTFail("Unexpected request \(request.httpMethod ?? "") \(url)")
            return (404, [:], Data())
        }

        let first = try await sync.sync(local: state(["n"]))
        XCTAssertTrue(created)
        XCTAssertEqual(try notebooks(XCTUnwrap(remote)), ["n"])
        XCTAssertEqual(first.merged.library.studyNotebooks.map(\.id).sorted(), ["n"])
        XCTAssertFalse(FileManager.default.fileExists(atPath: folder.appendingPathComponent("kept/drive-base.json").path))
        try sync.accept(first)
        XCTAssertTrue(FileManager.default.fileExists(atPath: folder.appendingPathComponent("kept/drive-base.json").path))
    }

    func testDriveSyncMergesTheOtherDeviceAndWritesTheResult() async throws {
        let theirs = state(["m"]).toJson()
        var remote = theirs
        var patched = ""
        var uploads = 0
        let sync = drive()
        StubURLProtocol.handler = { request in
            let url = request.url!
            if url.host == "oauth2.googleapis.com" {
                return (200, [:], Data(#"{"access_token":"access-test","expires_in":3600}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files" {
                return (200, [:], Data(#"{"files":[{"id":"file-1"}]}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files/file-1", url.query?.contains("alt=media") == true {
                return (200, ["ETag": "\"v1\""], Data(remote.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files/file-1" {
                return (200, ["ETag": "\"v1\""], Data(#"{"md5Checksum":"\#(md5(remote))"}"#.utf8))
            }
            if request.httpMethod == "PATCH", url.path == "/upload/drive/v3/files/file-1" {
                uploads += 1
                XCTAssertEqual(request.value(forHTTPHeaderField: "If-Match"), "\"v1\"")
                patched = String(decoding: requestBody(request), as: UTF8.self)
                remote = patched
                return (200, [:], Data("{}".utf8))
            }
            XCTFail("Unexpected request \(request.httpMethod ?? "") \(url)")
            return (404, [:], Data())
        }

        let pending = try await sync.sync(local: state(["n"]))
        XCTAssertEqual(uploads, 1)
        XCTAssertEqual(try notebooks(patched), ["m", "n"])
        XCTAssertEqual(pending.merged.library.studyNotebooks.map(\.id).sorted(), ["m", "n"])
        XCTAssertEqual(try notebooks(remote), ["m", "n"])
    }

    func testA412ConflictReplansAgainstTheChangedCopy() async throws {
        var remote = state(["m"]).toJson()
        var patches = 0
        let sync = drive()
        StubURLProtocol.handler = { request in
            let url = request.url!
            if url.host == "oauth2.googleapis.com" {
                return (200, [:], Data(#"{"access_token":"access-test","expires_in":3600}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files" {
                return (200, [:], Data(#"{"files":[{"id":"file-1"}]}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files/file-1", url.query?.contains("alt=media") == true {
                return (200, ["ETag": "\"v\(patches)\""], Data(remote.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files/file-1" {
                return (200, ["ETag": "\"v\(patches)\""], Data(#"{"md5Checksum":"\#(md5(remote))"}"#.utf8))
            }
            if request.httpMethod == "PATCH", url.path == "/upload/drive/v3/files/file-1" {
                patches += 1
                if patches == 1 {
                    // Another device wrote between the read and this write.
                    remote = self.state(["k", "m"]).toJson()
                    return (412, [:], Data())
                }
                remote = String(decoding: requestBody(request), as: UTF8.self)
                return (200, [:], Data("{}".utf8))
            }
            XCTFail("Unexpected request \(request.httpMethod ?? "") \(url)")
            return (404, [:], Data())
        }

        let pending = try await sync.sync(local: state(["n"]))
        XCTAssertEqual(patches, 2)
        XCTAssertEqual(try notebooks(remote), ["k", "m", "n"])
        XCTAssertEqual(pending.merged.library.studyNotebooks.map(\.id).sorted(), ["k", "m", "n"])
    }

    func testAnUnreadableDriveCopyStopsAndNothingIsWritten() async throws {
        let newer = #"{"version":99,"settings":{},"library":{}}"#
        var writes = 0
        let sync = drive()
        StubURLProtocol.handler = { request in
            let url = request.url!
            if url.host == "oauth2.googleapis.com" {
                return (200, [:], Data(#"{"access_token":"access-test","expires_in":3600}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files" {
                return (200, [:], Data(#"{"files":[{"id":"file-1"}]}"#.utf8))
            }
            if request.httpMethod == "GET", url.path == "/drive/v3/files/file-1" {
                return (200, ["ETag": "\"v1\""], Data(newer.utf8))
            }
            if request.httpMethod == "PATCH" || request.httpMethod == "POST" {
                writes += 1
            }
            return (404, [:], Data())
        }

        do {
            _ = try await sync.sync(local: state(["n"]))
            XCTFail("A newer copy must stop the sync")
        } catch {
            // The Kotlin exception crosses as an NSError; either way the sync stopped.
            XCTAssertTrue((error as NSError).userInfo["KotlinException"] is SyncUnreadableException
                || error is SyncUnreadableException)
        }
        XCTAssertEqual(writes, 0)
    }

    /// The old drawing split's pad reaches the notebook once, and a second open adds nothing.
    func testSplitPadIsCopiedIntoTheNotebookOnce() throws {
        let pad = ##"[{"w":3.0,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"}]"##
        let first = SplitPadMigrationKt.planSplitPadCopy(
            existing: [SplitPadPage](),
            template: "dot",
            padStrokesJson: pad,
            padText: "",
            marker: "",
            unitsPerDp: 3
        )
        XCTAssertEqual(first.pages.count, 1)
        XCTAssertEqual(first.copiedStrokes, 1)
        XCTAssertFalse(first.marker.isEmpty)
        // The same copy id as on Android, which prints its numbers differently: a device that never
        // saw the copy made finds it by this id on the synced page.
        XCTAssertTrue(first.pages[0].payload.contains("inkpad-e510bdaa5d6b7a2c-0"))
        let again = SplitPadMigrationKt.planSplitPadCopy(
            existing: first.pages,
            template: "dot",
            padStrokesJson: pad,
            padText: "",
            marker: first.marker,
            unitsPerDp: 3
        )
        XCTAssertTrue(again.pages.isEmpty)
        XCTAssertEqual(again.marker, first.marker)
    }
}

private func md5(_ text: String) -> String {
    Insecure.MD5.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined()
}

/// The JSON part of a multipart upload, which is what Drive stores.
private func jsonPart(of body: Data) -> String {
    let text = String(decoding: body, as: UTF8.self)
    guard let start = text.range(of: "Content-Type: application/json\r\n\r\n") else { return "" }
    let rest = text[start.upperBound...]
    guard let end = rest.range(of: "\r\n--") else { return "" }
    return String(rest[..<end.lowerBound])
}
