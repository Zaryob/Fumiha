import FumihaKit
import XCTest
@testable import Fumiha

/// The one rule these tests hold: no note, ink, position, bookmark, setting or sync state is lost
/// because two windows are open. Each test also names the protection it would fail without.
@MainActor
final class NotebookWindowTests: XCTestCase {
    private var tempRoot: URL!
    private var store: BookStore!
    private var suiteName: String!
    private var prefs: UserDefaults!
    private var main: FumihaIosBridge!

    override func setUpWithError() throws {
        try super.setUpWithError()
        NotebookWindowCoordinator.shared.resetForTesting()
        SceneRoleRegistry.shared.resetForTesting()
        tempRoot = FileManager.default.temporaryDirectory
            .appending(path: "NotebookWindowTests-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: tempRoot, withIntermediateDirectories: true)
        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
        suiteName = "fumiha.test.notebookwindow.\(UUID().uuidString)"
        prefs = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        prefs.removePersistentDomain(forName: suiteName)
        main = FumihaIosBridge(store: store, defaults: prefs)
    }

    override func tearDownWithError() throws {
        NotebookWindowCoordinator.shared.resetForTesting()
        SceneRoleRegistry.shared.resetForTesting()
        main = nil
        if let suiteName { prefs?.removePersistentDomain(forName: suiteName) }
        prefs = nil
        store = nil
        if let tempRoot { try? FileManager.default.removeItem(at: tempRoot) }
        try super.tearDownWithError()
    }

    // MARK: - Helpers

    private func waitForCatalog() async {
        for _ in 0..<200 where main.controller.currentState().books.isEmpty {
            try? await Task.sleep(for: .milliseconds(10))
        }
    }

    private func makeNotebook(_ title: String = "Plan", bookId: String? = nil) throws -> String {
        let db = try store.database()
        let id = "nb-\(UUID().uuidString.lowercased())"
        let now = Int64((Date().timeIntervalSince1970 * 1000).rounded())
        try db.saveStudyNotebook(CatalogStudyNotebook(
            id: id,
            title: title,
            template: "dot",
            bookId: bookId,
            updatedAt: now,
            cover: "",
            deletedAt: 0
        ))
        try db.saveStudyPages(
            notebookId: id,
            pages: [(0, ScrapPage(items: [], strokes: [], template: "dot", landscape: false).encode())],
            updatedAt: now
        )
        return id
    }

    private func makeWindow(_ notebookId: String? = nil, sceneID: String = UUID().uuidString) async -> NotebookWindowBridge {
        let window = NotebookWindowBridge(
            store: store,
            customTemplates: main.customTemplateStore,
            restoredNotebookId: notebookId
        )
        window.setSceneSessionIDForTesting(sceneID)
        window.reloadState()
        if let notebookId {
            let took = await window.chooseNotebook(notebookId)
            XCTAssertTrue(took, "the notebook should be free to take")
        }
        return window
    }

    private func waitLoaded(_ controller: FumihaIosController, file: StaticString = #filePath, line: UInt = #line) async {
        for _ in 0..<300 where !controller.scrapbookLoaded() {
            try? await Task.sleep(for: .milliseconds(10))
        }
        XCTAssertTrue(controller.scrapbookLoaded(), "notebook page should load", file: file, line: line)
    }

    private func storedPage(_ notebookId: String, page: Int = 0) throws -> ScrapPage {
        let rows = try store.database().studyPages(notebookId: notebookId)
        let payload = try XCTUnwrap(rows.first(where: { $0.page == page })?.payload)
        return NotebookCompatKt.decodeScrapPage(raw: payload)
    }

    /// Draws without saving, the way a stroke sits in a window between the 400 ms save and a flush.
    private func draw(_ window: NotebookWindowBridge, text: String, stroke: [KotlinFloat] = [40, 200, 300, 200]) {
        window.controller.scrapbookAddText(x: 80, y: 100, text: text, flush: false)
        window.controller.scrapbookCommitPenStroke(
            tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: stroke, flush: false
        )
    }

    // MARK: - One owner per notebook

    /// A window that went away is forgotten: the next library window is the main one again.
    func testAWindowThatWentAwayIsForgotten() async throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let registry = SceneRoleRegistry.shared
        registry.resetForTesting()
        registry.startObserving()
        XCTAssertEqual(registry.role(for: scene), .main)
        XCTAssertNotNil(registry.mainScene())
        NotificationCenter.default.post(name: UIScene.didDisconnectNotification, object: scene)
        for _ in 0..<50 where registry.mainScene() != nil { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertNil(registry.mainScene())
        XCTAssertEqual(registry.role(for: scene), .main)
    }

    func testTheSameNotebookNeverHasTwoOwners() async throws {
        let id = try makeNotebook()
        let first = await makeWindow(id)
        let second = await makeWindow()

        // The protection: NotebookWindowCoordinator.claim refuses a second owner and brings the
        // first window forward. Take the guard out and this returns true, so the assert fails.
        let secondTook = await second.chooseNotebook(id)
        XCTAssertFalse(secondTook)
        XCTAssertNil(second.notebookId)
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(id) === first)
        XCTAssertEqual(second.controller.scrapbookNotebookId(), "")

        // Once released it is free again, and exactly one window holds it.
        first.releaseOwnership()
        let retook = await second.chooseNotebook(id)
        XCTAssertTrue(retook)
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(id) === second)
        XCTAssertNil(first.notebookId)
    }

    // MARK: - Ink and text survive every way a window ends

    func testStrokeAndTypedTextAreInTheStoreAfterCloseBackgroundAndHandOver() async throws {
        let id = try makeNotebook()
        let closeScene = UUID().uuidString
        let window = await makeWindow(id, sceneID: closeScene)
        await waitLoaded(window.controller)
        draw(window, text: "Kapanış notu")
        XCTAssertEqual(try storedPage(id).strokes.count, 0, "nothing written before a flush")

        // Close: the scene disconnects; the window flushes and releases. Without the flush in
        // sceneDisconnected the page below would still hold no stroke.
        await NotebookWindowCoordinator.shared.sceneDisconnected(closeScene)
        XCTAssertEqual(try storedPage(id).strokes.count, 1)
        XCTAssertEqual(try storedPage(id).items.count, 1)
        XCTAssertNil(NotebookWindowCoordinator.shared.owner(id))

        // Background: the second window saves and keeps the notebook; the ownership gap it used to
        // leave let the main window open the same pages meanwhile.
        let background = await makeWindow(id)
        await waitLoaded(background.controller)
        draw(background, text: "Arka plan notu", stroke: [60, 120, 320, 160])
        await NotebookWindowCoordinator.shared.appDidEnterBackground()
        XCTAssertEqual(try storedPage(id).strokes.count, 2)
        XCTAssertEqual(try storedPage(id).items.count, 2)
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(id) === background, "the window keeps its notebook")

        // Hand-over: drawing once more, then "Bring It Back Here". The window flushes and releases,
        // the main window loads it from the store with both its own stroke and the window's.
        draw(background, text: "Devir notu", stroke: [90, 260, 280, 300])
        await NotebookWindowCoordinator.shared.bringToMain(id)
        XCTAssertNil(NotebookWindowCoordinator.shared.owner(id))
        XCTAssertTrue(background.closeRequested)
        XCTAssertEqual(try storedPage(id).strokes.count, 3)
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), id)
        XCTAssertEqual(main.controller.scrapbookCurrentStrokeCount(), 3)
        XCTAssertEqual(main.controller.scrapbookCurrentItemCount(), 3)
    }

    // MARK: - A quote sent from the book lands in the window's notebook

    func testQuoteFromTheBookReachesTheOwnedNotebookAndKeepsBoth() async throws {
        let pdfURL = try makeSamplePDF(named: "quote.pdf", pageCount: 2, title: "Alıntı Kitabı", author: nil)
        let book = try await store.importBook(from: pdfURL)
        main.refreshCatalog()
        await waitForCatalog()
        let uiBook = try XCTUnwrap(main.controller.currentState().books.first)
        let id = try makeNotebook("Kitap Defteri", bookId: book.id)
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        draw(window, text: "Önce çizilen", stroke: [30, 100, 300, 120])
        await window.flushAndWait()
        XCTAssertEqual(try storedPage(id).strokes.count, 1)

        main.controller.dispatch(action: "open:\(uiBook.id)")
        main.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: main.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Penceredeki deftere giden cümle"]
        ))
        // The protection: scrapAdd hands the quote to the owner (isTaken → .quote) instead of
        // staging it in the main window. Without it the main window stages it and the window's
        // notebook below still has no quote.
        main.controller.dispatch(action: "scrapAdd:full")
        XCTAssertFalse(main.controller.currentState().b(path: "r.scrap.full", default: false))
        XCTAssertFalse(main.controller.scrapbookLoaded(), "the main window must not hold the owned notebook")

        let windowState = window.controller.currentState()
        XCTAssertEqual(windowState.s(path: "notes.active", default: ""), id)
        XCTAssertTrue(window.controller.scrapbookLoaded())
        XCTAssertTrue(window.controller.notebookWindowHasPendingQuote())
        XCTAssertTrue(window.controller.scrapbookPlaceAuto())
        _ = await window.flushAndWait()

        let page = try storedPage(id)
        XCTAssertEqual(page.strokes.count, 1, "the window's own stroke stays")
        XCTAssertEqual(page.items.count, 2, "the window's typed text and the quote")
        XCTAssertTrue(page.items.contains { $0.kind == "quote" && $0.text == "Penceredeki deftere giden cümle" })
    }

    /// In a tablet's window the notebook gives the quote its place without being asked, once, and keeps it.
    func testAQuoteSentToANotebookOnATabletTakesItsPlaceOnceAndIsSaved() async throws {
        let pdfURL = try makeSamplePDF(named: "kendi.pdf", pageCount: 2, title: "Kendi Kitabı", author: nil)
        let book = try await store.importBook(from: pdfURL)
        main.refreshCatalog()
        await waitForCatalog()
        let uiBook = try XCTUnwrap(main.controller.currentState().books.first)
        let id = try makeNotebook("Ekrandaki Defter", bookId: book.id)
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let screen = UIWindow(windowScene: scene)
        screen.rootViewController = window.makeViewController()
        // The size of a tablet, whatever the tests run on: a phone still asks where the quote goes.
        screen.frame = CGRect(x: 0, y: 0, width: 1024, height: 1366)
        screen.windowLevel = .normal + 1
        screen.isHidden = false
        defer { screen.isHidden = true; screen.rootViewController = nil }
        try await Task.sleep(for: .milliseconds(500))

        main.controller.dispatch(action: "open:\(uiBook.id)")
        main.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: main.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Kendi yerini bulan cümle"]
        ))
        main.controller.dispatch(action: "scrapAdd:full")
        for _ in 0..<200 where window.controller.notebookWindowHasPendingQuote() || window.controller.scrapbookCurrentItemCount() == 0 {
            try await Task.sleep(for: .milliseconds(20))
        }
        XCTAssertFalse(window.controller.notebookWindowHasPendingQuote(), "no touch is waited for")
        XCTAssertFalse(window.controller.scrapbookPlaceAuto(), "there is nothing left to place")

        // Saved by the notebook itself: nothing here asks for it.
        for _ in 0..<200 where try storedPage(id).items.isEmpty { try await Task.sleep(for: .milliseconds(20)) }
        let rows = try store.database().studyPages(notebookId: id)
        let kept = rows.flatMap { NotebookCompatKt.decodeScrapPage(raw: $0.payload).items }.filter { $0.text == "Kendi yerini bulan cümle" }
        XCTAssertEqual(kept.count, 1)
        XCTAssertEqual(kept.first?.kind, "quote")
    }

    // MARK: - Two notebooks side by side in one window

    private func stroke(_ controller: FumihaIosController, _ points: [KotlinFloat]) {
        controller.scrapbookCommitPenStroke(tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: points, flush: false)
    }

    private func openPair(_ first: String, _ second: String) async throws -> FumihaIosController {
        main.controller.dispatch(action: "noteOpen:\(first)")
        await waitLoaded(main.controller)
        main.controller.dispatchToNotebook(second: false, action: "notePair:\(second)")
        let beside = try XCTUnwrap(main.controller.notebookBeside, "the second notebook should open beside the first")
        await waitLoaded(beside)
        return beside
    }

    func testTwoNotebooksSideBySideEachSaveToTheirOwnOnly() async throws {
        let first = try makeNotebook("Bir")
        let second = try makeNotebook("İki")
        let beside = try await openPair(first, second)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), first)
        XCTAssertEqual(beside.scrapbookNotebookId(), second)

        stroke(main.controller, [40, 200, 300, 200])
        stroke(beside, [60, 400, 320, 400])
        stroke(beside, [60, 500, 320, 500])
        // The protection: closing the pair stores the second notebook's strokes before anything
        // else may open it. Without the flush in closeNotebookBeside its page below is still empty.
        main.controller.dispatchToNotebook(second: false, action: "notePairClose")
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertEqual(try storedPage(second).strokes.count, 2, "the second notebook's strokes are in its own pages")
        main.controller.flushScrapbook()
        XCTAssertEqual(try storedPage(first).strokes.count, 1, "and none of them in the first's")

        // Opened alone, each shows its own.
        main.controller.dispatch(action: "noteOpen:\(second)")
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), second)
        XCTAssertEqual(main.controller.scrapbookCurrentStrokeCount(), 2)
    }

    func testOneNotebookIsNeverOpenOnBothPages() async throws {
        let first = try makeNotebook("Bir")
        let second = try makeNotebook("İki")
        main.controller.dispatch(action: "noteOpen:\(first)")
        await waitLoaded(main.controller)
        // Beside itself: refused.
        main.controller.dispatchToNotebook(second: false, action: "notePair:\(first)")
        XCTAssertNil(main.controller.notebookBeside)

        let beside = try await openPair(first, second)
        stroke(beside, [60, 400, 320, 400])
        // The first page asks for the notebook the second holds: the pair ends, the stroke is
        // stored, and the first page opens that notebook with it. Without the guard two readers
        // would hold the same pages.
        main.controller.dispatchToNotebook(second: false, action: "noteSelect:\(second)")
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertEqual(try storedPage(second).strokes.count, 1)
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), second)
        XCTAssertEqual(main.controller.scrapbookCurrentStrokeCount(), 1)

        // The second page asks for the first's: the pair ends as well, and the first keeps its own.
        main.controller.dispatch(action: "noteOpen:\(first)")
        await waitLoaded(main.controller)
        _ = try await openPair(first, second)
        main.controller.dispatchToNotebook(second: true, action: "noteSelect:\(first)")
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), first)
    }

    func testANotebookInAWindowOfItsOwnIsNotOpenedBesideAnother() async throws {
        let first = try makeNotebook("Bir")
        let second = try makeNotebook("İki")
        let window = await makeWindow(second)
        main.controller.dispatch(action: "noteOpen:\(first)")
        await waitLoaded(main.controller)
        main.controller.dispatchToNotebook(second: false, action: "notePair:\(second)")
        // The protection: the "notebookTaken" question before the pair opens.
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(second) === window)
    }

    func testWhatTheSecondNotebookAsksForLeavesTheFirstWhereItIs() async throws {
        let first = try makeNotebook("Bir")
        let second = try makeNotebook("İki")
        let beside = try await openPair(first, second)

        // A new name for the second, asked on the first page's list or on its own: the pair stays.
        main.controller.dispatchToNotebook(second: true, action: "noteRename:\(second):İkinci")
        XCTAssertNotNil(main.controller.notebookBeside)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), first)
        XCTAssertEqual(main.controller.currentState().s(path: "notes.active", default: ""), first)
        let renamed = try store.database().studyNotebooks(binned: false).first { $0.id == second }
        XCTAssertEqual(renamed?.title, "İkinci")
        XCTAssertEqual(main.controller.notebookPairState().s(path: "notes.active", default: ""), second)

        // The second notebook's paper changes that notebook, not the first.
        main.controller.dispatchToNotebook(second: true, action: "noteTemplate:grid")
        let rows = try store.database().studyNotebooks(binned: false)
        XCTAssertEqual(rows.first { $0.id == second }?.template, "grid")
        XCTAssertEqual(rows.first { $0.id == first }?.template, "dot")
        XCTAssertEqual(main.controller.scrapbookNotebookId(), first)
        XCTAssertEqual(beside.scrapbookNotebookId(), second)

        // Closing the first leaves the second alone on screen, with what was written in it.
        stroke(beside, [60, 400, 320, 400])
        main.controller.dispatchToNotebook(second: false, action: "notePairLeave")
        XCTAssertNil(main.controller.notebookBeside)
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), second)
        XCTAssertEqual(main.controller.scrapbookCurrentStrokeCount(), 1)
    }

    func testLeavingTheNotebookScreenAndTheBackgroundStoreBothNotebooks() async throws {
        let first = try makeNotebook("Bir")
        let second = try makeNotebook("İki")
        var beside = try await openPair(first, second)
        stroke(beside, [60, 400, 320, 400])
        // Background: flushScrapbook is what the app calls; it must reach the second notebook too.
        main.controller.flushScrapbook()
        XCTAssertEqual(try storedPage(second).strokes.count, 1)
        XCTAssertNotNil(main.controller.notebookBeside, "the pair is still there after a flush")

        stroke(beside, [60, 500, 320, 500])
        // Leaving for the list of notebooks ends the pair and stores what was written.
        main.controller.dispatch(action: "notesIndex")
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertEqual(try storedPage(second).strokes.count, 2)

        // A notebook deleted while it stands beside another is on neither page any more.
        beside = try await openPair(first, second)
        main.controller.dispatchToNotebook(second: false, action: "noteDelete:\(second)")
        XCTAssertNil(main.controller.notebookBeside)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), first)
        _ = beside
    }

    // MARK: - Every way a window gets a notebook flushes the main window first

    func testAWindowTakesANotebookTheMainWindowHoldsWithoutDroppingItsInk() async throws {
        let id = try makeNotebook()
        main.controller.dispatch(action: "noteOpen:\(id)")
        await waitLoaded(main.controller)
        // Still wet: no flush has run.
        main.controller.scrapbookAddText(x: 70, y: 90, text: "Ana pencerede", flush: false)
        main.controller.scrapbookCommitPenStroke(
            tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: [40, 200, 300, 200], flush: false
        )
        XCTAssertEqual(try storedPage(id).strokes.count, 0)

        let window = await makeWindow(id)
        // The protection: chooseNotebook goes through claimForWindow, which has the main window
        // flush and wait before the window claims. Without it the claim succeeds and the page below
        // still has no stroke: the main window's writer is then refused, and the ink is gone.
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(id) === window)
        XCTAssertEqual(try storedPage(id).strokes.count, 1, "the main window's stroke reached the store")
        XCTAssertEqual(try storedPage(id).items.count, 1)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), "", "the main window let the notebook go")
        await waitLoaded(window.controller)
        XCTAssertEqual(window.controller.scrapbookCurrentStrokeCount(), 1)
        XCTAssertEqual(window.controller.scrapbookCurrentItemCount(), 1)
    }

    // MARK: - A write made while the window is being made

    func testAQuoteSentWhileTheWindowIsBeingMadeLandsWhenItClaims() async throws {
        let pdfURL = try makeSamplePDF(named: "bekleyen.pdf", pageCount: 2, title: "Bekleyen Kitap", author: nil)
        let book = try await store.importBook(from: pdfURL)
        main.refreshCatalog()
        await waitForCatalog()
        let uiBook = try XCTUnwrap(main.controller.currentState().books.first)
        let id = try makeNotebook("Bekleyen Defter", bookId: book.id)
        main.controller.dispatch(action: "open:\(uiBook.id)")

        // The main window reserved the notebook and asked the system for a scene.
        XCTAssertTrue(NotebookWindowCoordinator.shared.reserve(id))
        main.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: main.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Bekleyen cümle"]
        ))
        // No window owns it yet: the quote must be kept, not thrown away.
        main.controller.dispatch(action: "scrapAdd:full")

        let window = NotebookWindowBridge(
            store: store, customTemplates: main.customTemplateStore, restoredNotebookId: nil
        )
        window.setSceneSessionIDForTesting(UUID().uuidString)
        window.reloadState()
        let took = await window.chooseNotebook(id)
        XCTAssertTrue(took)
        // The protection: perform keeps a write under a reservation in the coordinator and the
        // claim hands it over. Without it perform returns false and the quote is gone.
        XCTAssertTrue(window.controller.notebookWindowHasPendingQuote())
        await waitLoaded(window.controller)
        XCTAssertTrue(window.controller.scrapbookPlaceAuto())
        _ = await window.flushAndWait()
        let page = try storedPage(id)
        XCTAssertTrue(page.items.contains { $0.kind == "quote" && $0.text == "Bekleyen cümle" })

        // The window never came: the reservation is released and the main window does the write.
        let otherURL = try makeSamplePDF(named: "gelmeyen.pdf", pageCount: 2, title: "Gelmeyen Kitap", author: nil)
        let otherBook = try await store.importBook(from: otherURL)
        main.refreshCatalog()
        for _ in 0..<200 where main.controller.currentState().books.count < 2 {
            try? await Task.sleep(for: .milliseconds(10))
        }
        let otherUi = try XCTUnwrap(main.controller.currentState().books.first { $0.id != uiBook.id })
        let secondId = try makeNotebook("Gelmeyen Defter", bookId: otherBook.id)
        main.controller.dispatch(action: "open:\(otherUi.id)")
        XCTAssertTrue(NotebookWindowCoordinator.shared.reserve(secondId))
        main.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: main.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Geri dönen cümle"]
        ))
        main.controller.dispatch(action: "scrapAdd:full")
        NotebookWindowCoordinator.shared.releaseReservation(secondId)
        await waitLoaded(main.controller)
        XCTAssertTrue(main.controller.notebookWindowHasPendingQuote(), "the main window did the held write")
    }

    // MARK: - A sketch goes on a page of its own

    func testASketchNeverLandsOnAPageThatAlreadyHasInk() async throws {
        let id = try makeNotebook()
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        draw(window, text: "Önce çizilen", stroke: [40, 200, 300, 200])

        let sketch = "3.0|#1E1D1B|100,100 200,200"
        let now = Int64((Date().timeIntervalSince1970 * 1000).rounded())
        let entry = CatalogStudyEntry(
            id: "entry-sketch", notebookId: id, kind: "sketch", body: "", quote: "",
            bookId: nil, bookTitle: "", page: nil, location: nil, inkPayload: sketch,
            createdAt: now, sortOrder: 0
        )
        XCTAssertTrue(NotebookWindowCoordinator.shared.perform(id, .addEntry(entry, sketchInk: sketch)))
        _ = await window.flushAndWait()

        // The protection: the sketch becomes a page after the first one, and the window's own page
        // is flushed before it. Writing the sketch over page 0 would leave one page and no stroke.
        XCTAssertEqual(try storedPage(id, page: 0).strokes.count, 1, "the window's ink stays on page 0")
        XCTAssertEqual(try storedPage(id, page: 0).items.count, 1)
        XCTAssertGreaterThanOrEqual(try storedPage(id, page: 1).strokes.count, 1, "the sketch has its own page")

        // The main window does the same: its sketch also goes on a page after the ones there.
        window.releaseOwnership()
        main.controller.dispatch(action: "noteOpen:\(id)")
        await waitLoaded(main.controller)
        main.controller.dispatch(action: "noteAddSketch:3.0|#1E1D1B|300,300 400,400")
        XCTAssertEqual(try storedPage(id, page: 0).strokes.count, 1, "the first page keeps its ink")
        XCTAssertEqual(try store.database().studyPages(notebookId: id).count, 3, "the sketch took a new page")
        XCTAssertGreaterThanOrEqual(try storedPage(id, page: 2).strokes.count, 1)
    }

    // MARK: - A failed save keeps the notebook where it is

    func testAFailedSaveDoesNotHandTheNotebookOver() async throws {
        let id = try makeNotebook()
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        draw(window, text: "Kaydedilemeyen not")

        window.failPageWritesForTesting = true
        let saved = await window.flushAndWait()
        XCTAssertFalse(saved, "the store refused the write and the flush says so")
        await NotebookWindowCoordinator.shared.bringToMain(id)
        // The protection: bringToMain checks the flush result. Without it the window releases and
        // closes, the main window loads an older page, and the note above is gone.
        XCTAssertTrue(NotebookWindowCoordinator.shared.owner(id) === window, "the window keeps the notebook")
        XCTAssertFalse(window.closeRequested)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), "")

        // Once the store accepts writes again the same flush goes through.
        window.failPageWritesForTesting = false
        let recovered = await window.flushAndWait()
        XCTAssertTrue(recovered)
        XCTAssertEqual(try storedPage(id).items.count, 1)
    }

    // MARK: - Where the main window goes after opening a window

    func testOpeningAWindowFromTheBookLeavesTheBookHere() async throws {
        let pdfURL = try makeSamplePDF(named: "kitap.pdf", pageCount: 4, title: "Kitap", author: nil)
        let book = try await store.importBook(from: pdfURL)
        main.refreshCatalog()
        await waitForCatalog()
        let uiBook = try XCTUnwrap(main.controller.currentState().books.first)
        let id = try makeNotebook("Kitabın Defteri", bookId: book.id)
        main.controller.canOpenNotebookWindow = true
        main.controller.dispatch(action: "open:\(uiBook.id)")
        main.controller.dispatch(action: "split:text")
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.currentState().s(path: "r.split", default: ""), "text")

        main.openNotebookWindowForUITest()
        for _ in 0..<100 where !NotebookWindowCoordinator.shared.isTaken(id) {
            try? await Task.sleep(for: .milliseconds(10))
        }
        // The protection: the main window closes the notebook and puts the book back at full width.
        // Without it the reader keeps the notebook place, replaced by a page with no way out.
        let state = main.controller.currentState()
        XCTAssertEqual(state.s(path: "screen", default: ""), "reader")
        XCTAssertEqual(state.s(path: "r.split", default: ""), "", "the book takes the width back")
        XCTAssertFalse(state.b(path: "r.scrap.full", default: false))
        XCTAssertFalse(state.b(path: "notes.elsewhere", default: false))
        XCTAssertEqual(main.controller.scrapbookNotebookId(), "")
    }

    func testOpeningAWindowFromTheLibraryLeavesTheNotebookList() async throws {
        let id = try makeNotebook()
        main.controller.canOpenNotebookWindow = true
        main.controller.dispatch(action: "notesIndex")
        main.controller.dispatch(action: "noteOpen:\(id)")
        await waitLoaded(main.controller)
        XCTAssertFalse(main.controller.currentState().b(path: "notes.browse", default: true))

        main.openNotebookWindowForUITest()
        for _ in 0..<100 where !NotebookWindowCoordinator.shared.isTaken(id) {
            try? await Task.sleep(for: .milliseconds(10))
        }
        // The protection: opened from the library, the main window returns to the notebook list.
        // Without it it stays on an empty notebook page with no library and no book.
        let state = main.controller.currentState()
        XCTAssertEqual(state.s(path: "screen", default: ""), "notes")
        XCTAssertTrue(state.b(path: "notes.browse", default: false), "the notebook list is back")
        XCTAssertEqual(main.controller.scrapbookNotebookId(), "")

        // The line's buttons do what they say: one reaches the window, the other brings it here.
        let window = NotebookWindowBridge(
            store: store, customTemplates: main.customTemplateStore, restoredNotebookId: nil
        )
        window.setSceneSessionIDForTesting(UUID().uuidString)
        window.reloadState()
        let took = await window.chooseNotebook(id)
        XCTAssertTrue(took)
        let before = window.bringToFrontCount
        main.controller.dispatch(action: "notebookShowWindow")
        XCTAssertEqual(window.bringToFrontCount, before + 1, "Show That Window reaches it")
        await NotebookWindowCoordinator.shared.bringToMain(id)
        await waitLoaded(main.controller)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), id, "Bring It Back Here takes it back")
    }

    // MARK: - The notebook button reaches the window

    func testTheNotebookButtonBringsItsWindowForwardInsteadOfWritingHere() async throws {
        let pdfURL = try makeSamplePDF(named: "dugme.pdf", pageCount: 3, title: "Düğme Kitabı", author: nil)
        let book = try await store.importBook(from: pdfURL)
        main.refreshCatalog()
        await waitForCatalog()
        let uiBook = try XCTUnwrap(main.controller.currentState().books.first)
        let id = try makeNotebook("Düğme Defteri", bookId: book.id)
        let window = await makeWindow(id)
        main.controller.dispatch(action: "open:\(uiBook.id)")
        let before = window.bringToFrontCount

        main.controller.dispatch(action: "notebookOpen")
        // The protection: the reader's Notebook button brings the owning window forward. Without
        // it the main window opens a second copy above the book.
        XCTAssertEqual(window.bringToFrontCount, before + 1)
        XCTAssertEqual(main.controller.scrapbookNotebookId(), "")
        XCTAssertFalse(main.controller.scrapbookLoaded())

        main.controller.dispatch(action: "split:text")
        XCTAssertEqual(window.bringToFrontCount, before + 2, "side by side reaches the window too")
        XCTAssertNotEqual(main.controller.currentState().s(path: "r.split", default: ""), "text")

        // A quote sent while both windows are visible lands without taking the person off the book.
        window.setBothWindowsVisibleForTesting(true)
        let sent = window.bringToFrontCount
        main.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: main.controller.currentState(),
            updates: ["r.tool.mode": "selection", "r.tool.text": "Yanda giden cümle"]
        ))
        main.controller.dispatch(action: "scrapAdd:full")
        XCTAssertEqual(window.bringToFrontCount, sent, "the window stays where it is")
        XCTAssertTrue(window.controller.notebookWindowHasPendingQuote())
    }

    // MARK: - Sync apply keeps a stroke drawn while it runs

    func testSyncApplyWhileTheWindowHasUnsavedStrokesKeepsThem() async throws {
        let id = try makeNotebook()
        let window = await makeWindow(id)
        await waitLoaded(window.controller)

        // A: saved before the sync reads, as the bridge does.
        window.controller.scrapbookCommitPenStroke(tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: [40, 100, 300, 100], flush: true)
        await NotebookWindowCoordinator.shared.flushAll()
        XCTAssertEqual(try storedPage(id).strokes.count, 1)

        // B: drawn between the read and the apply, still only in memory.
        window.controller.scrapbookCommitPenStroke(tool: "pen", width: 3, color: "#1E1D1B", pointsFlat: [40, 240, 300, 240], flush: false)
        let local = try store.syncState().state
        // What the other device agreed on: the page rewritten without either stroke. applySync
        // writes it, exactly as a merge that changed this page would.
        let remote = LibraryBackup(
            shelves: local.library.shelves,
            books: local.library.books,
            studyNotebooks: local.library.studyNotebooks,
            studyEntries: local.library.studyEntries,
            studyPages: [BackupStudyPage(
                notebookId: id,
                page: 0,
                payload: ScrapPage(items: [], strokes: [], template: "dot", landscape: false).encode()
            )]
        )
        try store.applySync(local: local.library, merged: remote)
        XCTAssertEqual(try storedPage(id).strokes.count, 0, "the merge replaced the page in the store")

        // The protection: reloadFromStore flushes B before reloading. Without that flush the
        // reload drops it and the page below is still empty.
        await NotebookWindowCoordinator.shared.reloadAll()
        XCTAssertEqual(try storedPage(id).strokes.count, 2, "A and B were saved by the reload's flush")
        XCTAssertEqual(window.controller.scrapbookCurrentStrokeCount(), 2)
    }

    // MARK: - Deleting a notebook closes its window

    func testDeletingTheNotebookClosesItsWindow() async throws {
        let id = try makeNotebook()
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        draw(window, text: "Silinecek not")
        // Unsaved on purpose: a deleted notebook must not be brought back by its window's flush.

        main.controller.dispatch(action: "noteDelete:\(id)")
        XCTAssertTrue(window.closeRequested)
        XCTAssertNil(window.notebookId)
        XCTAssertNil(NotebookWindowCoordinator.shared.owner(id))
        XCTAssertFalse(window.controller.scrapbookLoaded())
        // The protection: noteDelete calls coordinator.notebookDeleted, which forgets the window's
        // unsaved pages instead of flushing them. Take it out and the window stays open, owning it.
        let rows = try store.database().studyNotebooks(binned: true)
        XCTAssertTrue(rows.contains { $0.id == id })
    }

    // MARK: - The main window's own state is untouched

    func testMainPreferencesPositionAndBookmarksAreByteIdenticalAfterNotebookWindowUse() async throws {
        let pdfURL = try makeSamplePDF(named: "sakin.pdf", pageCount: 4, title: "Sakin Kitap", author: nil)
        var book = try await store.importBook(from: pdfURL)
        book.page = 3
        book.bookmarks = [2, 4]
        try store.save(book)
        main.refreshCatalog()
        await waitForCatalog()
        // Let the bridge's own launch work finish before the baseline is taken.
        try await Task.sleep(for: .milliseconds(120))
        let preferencesBefore = prefs.dictionaryRepresentation() as NSDictionary
        let booksBefore = try await store.books()

        let id = try makeNotebook()
        let window = await makeWindow(id)
        await waitLoaded(window.controller)
        draw(window, text: "Pencere notu")
        window.controller.scrapbookAddPage()
        window.controller.scrapbookCommitPenStroke(tool: "marker", width: 8, color: "#2E5E8E", pointsFlat: [30, 60, 310, 60], flush: true)
        await NotebookWindowCoordinator.shared.appDidEnterBackground()
        await NotebookWindowCoordinator.shared.sceneDisconnected(window.sceneSessionID ?? "")

        let preferencesAfter = prefs.dictionaryRepresentation() as NSDictionary
        // The protection: a notebook window writes no preferences. Its backend keeps the page
        // position in memory; saveNotebookPagePosition in the window writes none. Were that a
        // defaults.set, this comparison would differ.
        XCTAssertTrue(preferencesBefore.isEqual(preferencesAfter))
        let booksAfter = try await store.books()
        XCTAssertEqual(booksAfter, booksBefore)
        let after = try XCTUnwrap(booksAfter.first)
        XCTAssertEqual(after.page, 3)
        XCTAssertEqual(after.bookmarks, [2, 4])
        // The notebook itself was written, which is the one thing the window may change.
        XCTAssertEqual(try store.database().studyPages(notebookId: id).count, 2)
    }

    // MARK: - Sample book

    private func makeSamplePDF(named name: String, pageCount: Int, title: String?, author: String?) throws -> URL {
        let url = tempRoot.appending(path: name)
        let bounds = CGRect(x: 0, y: 0, width: 300, height: 400)
        let renderer = UIGraphicsPDFRenderer(bounds: bounds)
        try renderer.writePDF(to: url) { ctx in
            for page in 0..<pageCount {
                ctx.beginPage()
                ("Page \(page + 1)" as NSString).draw(
                    at: CGPoint(x: 20, y: 20),
                    withAttributes: [.font: UIFont.systemFont(ofSize: 16)]
                )
            }
        }
        return url
    }
}
