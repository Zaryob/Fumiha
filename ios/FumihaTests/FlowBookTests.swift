import FumihaKit
import JavaScriptCore
import WebKit
import XCTest
@testable import Fumiha

/// A flowing book behaves on iPhone as it does on Android.
@MainActor
final class FlowBookTests: XCTestCase {
    private var tempRoot: URL!
    private var store: BookStore!
    private var prefs: UserDefaults!
    private var suite = ""

    override func setUp() async throws {
        tempRoot = FileManager.default.temporaryDirectory
            .appending(path: "FlowBookTests-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: tempRoot, withIntermediateDirectories: true)
        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
        suite = "fumiha.test.flow.\(UUID().uuidString)"
        prefs = try XCTUnwrap(UserDefaults(suiteName: suite))
    }

    override func tearDown() async throws {
        prefs.removePersistentDomain(forName: suite)
        store = nil
        try? FileManager.default.removeItem(at: tempRoot)
    }

    // MARK: - The side a book turns to

    func testABookSaysWhichSideItsPagesTurnTo() throws {
        func book(_ progression: String, _ language: String, css: String = "") throws -> FlowBook {
            try flow(epub(progression: progression, language: language, css: css, chapters: ["<p>a</p>"]))
        }
        // Rows read from the right stay rows.
        let arabic = try book("rtl", "ar")
        XCTAssertFalse(arabic.isVerticalRTL)
        XCTAssertTrue(arabic.isRightToLeft)
        // A book that says nothing is taken by its language.
        XCTAssertTrue(try book("", "he-IL").isRightToLeft)
        XCTAssertFalse(try book("ltr", "ar").isRightToLeft)
        XCTAssertFalse(try book("", "tr").isRightToLeft)
        // Vertical lines run from the right; the same language in rows does not.
        let japanese = try book("rtl", "ja-JP")
        XCTAssertTrue(japanese.isVerticalRTL)
        XCTAssertTrue(japanese.isRightToLeft)
        XCTAssertFalse(try book("", "ja").isRightToLeft)
        XCTAssertTrue(try book("rtl", "", css: "html { writing-mode: vertical-rl; }").isVerticalRTL)
    }

    func testTouchZonesAndTheRailFollowABookReadFromTheRight() async throws {
        let bridge = try await open(epub(progression: "rtl", language: "ja", chapters: ["<p>一</p>", "<p>二</p>"]))
        defer { withExtendedLifetime(bridge) {} }
        let controller = bridge.controller
        XCTAssertTrue(controller.currentState().rightToLeft)
        XCTAssertTrue(controller.currentState().forwardOnLeft)
        let zones = controller.currentState().readerZones()
        let left = TouchZonesKt.touchZoneIndex(xFraction: 0.1, yFraction: 0.5)
        let right = TouchZonesKt.touchZoneIndex(xFraction: 0.9, yFraction: 0.5)
        XCTAssertEqual(zones[Int(left)], "next", "a tap on the left goes on in this book")
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zone:\(left)"), 1)
        XCTAssertEqual(FumihaIosRootKt.pageTurnOf(state: controller.currentState(), action: "zone:\(right)"), -1)

        // The next book opened is read from the left again.
        _ = try await store.importBook(from: epub(progression: "", language: "tr", chapters: ["<p>a</p>"]))
        bridge.refreshCatalog()
        let id = try await awaitBook("Deneme tr", in: controller)
        controller.dispatch(action: "open:\(id)")
        XCTAssertFalse(controller.currentState().rightToLeft)
    }

    func testRowsReadFromTheRightLayTheirScreensToTheLeft() async throws {
        let body = (1...60).map { "<p>هذه فقرة طويلة رقم \($0) في كتاب يقرأ من اليمين إلى اليسار على شاشة الهاتف.</p>" }.joined()
        // The chapter does not say so itself; only the package file does.
        let book = try flow(epub(progression: "rtl", language: "ar", chapters: [body]))
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 640))
        try await show(book, in: view)
        XCTAssertGreaterThan(view.pageCount, 2)
        XCTAssertTrue(view.turnsFromRight)
        XCTAssertEqual(view.turn(by: 1), .turned)
        let at = try await view.webView.evaluateJavaScript("window.scrollX / window.innerWidth") as? Double
        XCTAssertEqual(at, -1)
    }

    // MARK: - The place in a chapter

    /// A chapter is laid out once before the publisher's own style sheet is in, and the words move
    /// when it arrives. The word a page began with was taken from the first of these layouts, so
    /// every reopening moved the reader a little further off.
    func testAChapterReopensAtTheWordItsPageBeganWith() async throws {
        let css = "p { text-indent: 2em; margin: 0; } h1 { margin: 3em 0; }"
        let body = "<h1>Bir</h1>" + (1...70).map { number in
            "<p>\(number). paragraf sabah vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi ve geri döndü.</p>"
        }.joined()
        let book = try flow(epub(language: "tr", css: css, chapters: [body]))
        let size = CGRect(x: 0, y: 0, width: 402, height: 730)
        let first = FlowWebReaderView(frame: size)
        try await show(book, in: first)
        let count = first.pageCount
        XCTAssertGreaterThan(count, 5)
        for screen in 1..<count {
            XCTAssertEqual(first.turn(by: 1), .turned)
            try await settle(first)
            let offset = try XCTUnwrap(first.placeOffset)
            guard screen % 3 == 2 else { continue }
            let head = try await headOfPage(first)

            let again = FlowWebReaderView(frame: size)
            try await show(book, in: again, startAt: Double(screen) / Double(count), startOffset: offset)
            let reopened = try await headOfPage(again)
            XCTAssertEqual(reopened, head, "screen \(screen + 1) of \(count)")
            XCTAssertEqual(again.placeOffset, offset)

            // A place kept before letters were remembered opens on its screen and stays there.
            let older = FlowWebReaderView(frame: size)
            try await show(book, in: older, startAt: Double(screen) / Double(count))
            XCTAssertEqual(older.pageIndex, screen)
        }
    }

    /// In other type the page that opens is the one that holds the word, and the place stays put
    /// however often the book is opened so.
    func testAPlaceHoldsWhenTheTypeHasChanged() async throws {
        let body = (1...70).map { "<p>\($0). paragraf sabah vapuru iskeleden ayrıldı, martılar peşinden geldi.</p>" }.joined()
        let book = try flow(epub(language: "tr", chapters: [body]))
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 402, height: 730))
        try await show(book, in: view, startAt: 0.4, startOffset: 2000)
        XCTAssertEqual(view.placeOffset, 2000)
        let wide = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 730, height: 402))
        try await show(book, in: wide, startAt: 0.4, startOffset: 2000)
        XCTAssertEqual(wide.placeOffset, 2000)
        let shown = try await wide.webView.callAsyncJavaScript("""
            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            let at = 0, node;
            while ((node = walker.nextNode())) {
                if (2000 < at + node.length) break;
                at += node.length;
            }
            const range = document.createRange();
            range.setStart(node, 2000 - at);
            range.setEnd(node, 2001 - at);
            const box = range.getClientRects()[0];
            return box.left >= 0 && box.left < innerWidth;
            """, arguments: [:], in: nil, contentWorld: .page)
        XCTAssertEqual(shown as? Bool, true)
    }

    // MARK: - Going to a place

    func testWordsAreFoundByWhatStandsAroundThem() throws {
        let context = try XCTUnwrap(JSContext())
        context.evaluateScript(FlowWebReaderView.findScript)
        func find(_ text: String, _ target: FlowWebReaderView.Target) throws -> String? {
            context.setObject(text, forKeyedSubscript: "text" as NSString)
            context.setObject(target.script, forKeyedSubscript: "target" as NSString)
            let found = context.evaluateScript("var f = fumihaFind(text, target); f ? f.start + ':' + text.slice(f.start, f.end) : ''")
            return found?.toString()
        }
        let text = "\n  Çöl sessizdi.\n\n  Sonra çöl uyandı, büyük  çöl\n  rüzgârı esti."
        // Between the text searched and the text shown the spaces and line ends differ.
        XCTAssertEqual(try find(text, .init(quote: "çöl", before: "Sonra ", after: " uyandı")), "26:çöl")
        XCTAssertEqual(try find(text, .init(quote: "çöl rüzgârı", before: "büyük ")), "45:çöl\n  rüzgârı")
        // With nothing to tell them apart the nearer one is meant.
        XCTAssertEqual(try find(text, .init(quote: "çöl", share: 0.9)), "45:çöl")
        // A place kept by its letter is that one, and words that are gone are nowhere.
        XCTAssertEqual(try find(text, .init(quote: "çöl", offset: 45)), "45:çöl")
        XCTAssertEqual(try find(text, .init(quote: "deniz")), "")
    }

    func testAPlaceFoundInAFlowingBookIsShownAndUnderlined() async throws {
        let filler = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi ve geri döndü."
        func chapter(_ words: [Int: String]) -> String {
            (1...60).map { "<p>\($0). \(words[$0] ?? filler) \(filler)</p>" }.joined()
        }
        let bridge = try await open(epub(language: "tr", css: "p { text-indent: 2em; margin: 0; }", chapters: [
            chapter([:]), chapter([22: "Önlerinde çöl uzanıyordu.", 48: "Gece ÇÖL soğuktu."]), chapter([50: "Son çöl burada."]),
        ]))
        let controller = bridge.controller
        try await inWindow(bridge) { web in
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["r.find": "çöl", "r.menu": true, "r.panel": "toc", "r.toc": "find"]
            ))
            controller.dispatch(action: "searchBook")
            for _ in 0..<200 where controller.currentState().s(path: "r.search.status", default: "") != "ready" {
                try await Task.sleep(for: .milliseconds(20))
            }
            let results = controller.currentState().list(path: "r.search.results").compactMap { $0 as? ReaderResult }
            // Every place is listed, as on Android, not only the first of each chapter.
            XCTAssertEqual(results.map(\.page), [2, 2, 3])

            // From another chapter, inside the same one, and on to the next.
            for (index, words) in [(1, "ÇÖL"), (0, "çöl"), (2, "çöl")] {
                controller.dispatch(action: "set:r.menu:true")
                controller.dispatch(action: "searchHit:\(results[index].id)")
                XCTAssertFalse(controller.currentState().b(path: "r.menu", default: true))
                let shown = try await self.awaitScript(web, """
                    const focus = window.CSS && CSS.highlights.get('fumiha-focus');
                    if (!focus) return '';
                    const range = Array.from(focus)[0], box = range.getClientRects()[0];
                    if (!box || box.left < 0 || box.right > innerWidth) return '';
                    return range.startContainer.parentElement.textContent.split('.')[0] + ':' + range.toString();
                    """)
                XCTAssertEqual(shown, "\([22, 48, 50][index]):\(words)")
                XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), results[index].page)
                XCTAssertGreaterThan(controller.currentState().i(path: "r.part", default: 0), 1)
            }

            // Going to a mark closes the menu and shows its words, in the open chapter and in another.
            for page in [Int32(3), 1] {
                controller.reduceAction(action: "jump:1")
                try await self.mark("\(page == 3 ? 41 : 55). \(filler)", page: page, bridge: bridge)
                controller.dispatch(action: "set:r.menu:true")
                let id = try XCTUnwrap(controller.currentState().list(path: "r.annotations")
                    .compactMap { $0 as? ReaderResult }.first { $0.page == page }).id
                controller.dispatch(action: "annotationGo:\(id)")
                XCTAssertFalse(controller.currentState().b(path: "r.menu", default: true))
                XCTAssertEqual(controller.currentState().s(path: "r.tool.mode", default: ""), "")
                let shown = try await self.awaitScript(web, """
                    const range = Array.from(CSS.highlights.get('fumiha-underline') || [])[0];
                    const box = range && range.getClientRects()[0];
                    return box && box.left >= 0 && box.left < innerWidth ? range.toString().split('.')[0] : '';
                    """)
                XCTAssertEqual(shown, page == 3 ? "41" : "55")
            }
        }
    }

    func testHandwritingInAnEpubIsShownOnTheScreenItIsOn() async throws {
        let chapter = (1...60).map { "<p>\($0). Sabahın ilk vapuru iskeleden ayrıldı, martılar peşinden geldi.</p>" }.joined()
        let bridge = try await open(epub(language: "tr", chapters: [chapter, chapter, chapter]))
        let controller = bridge.controller
        try await inWindow(bridge) { web in
            controller.dispatch(action: "jump:2")
            try await self.awaitLaidOut(web)
            controller.dispatch(action: "turn:1")
            controller.dispatch(action: "turn:1")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == 3 }
            let sheet = controller.currentState().inkSheet()
            XCTAssertEqual(UiStateKt.inkSheetPage(sheet: sheet), 2)
            for command in ["inkMarkAt:\(sheet):0", "inkGo:\(sheet)"] {
                controller.dispatch(action: "jump:1")
                try await self.awaitLaidOut(web)
                controller.dispatch(action: "set:r.menu:true")
                controller.dispatch(action: command)
                XCTAssertFalse(controller.currentState().b(path: "r.menu", default: true))
                try await self.awaitState(controller) {
                    $0.i(path: "r.page", default: 0) == 2 && $0.i(path: "r.part", default: 0) == 3 && $0.inkSheet() == sheet
                }
                // Asked for again from another screen of the same chapter.
                controller.dispatch(action: "turn:-1")
                controller.dispatch(action: command)
                try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == 3 }
            }
        }
    }

    /// A quote in a notebook knows the chapter only. Tapped beside its book it leaves the page where it is.
    func testAQuotesLinkLeavesItsBookOnThePageItIsOn() async throws {
        let chapter = (1...60).map { "<p>\($0). Sabahın ilk vapuru iskeleden ayrıldı, martılar peşinden geldi.</p>" }.joined()
        let bridge = try await open(epub(language: "tr", chapters: [chapter, chapter]))
        let controller = bridge.controller
        let key = try XCTUnwrap(try store.database().books().first).id
        try await inWindow(bridge) { web in
            controller.dispatch(action: "jump:2")
            try await self.awaitLaidOut(web)
            controller.dispatch(action: "turn:1")
            controller.dispatch(action: "turn:1")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == 3 }
            bridge.openScrapSourceFromNotebookWindow(bookKey: key, bookTitle: "", page: 2)
            try await Task.sleep(for: .milliseconds(400))
            XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
            XCTAssertEqual(controller.currentState().i(path: "r.part", default: 0), 3)
        }
    }

    // MARK: - Helpers

    /// Runs the reader itself in a window, as the app does, and hands over the page it shows.
    private func inWindow(_ bridge: FumihaIosBridge, _ check: (FlowWebReaderView) async throws -> Void) async throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = bridge.makeViewController()
        window.windowLevel = .normal + 1
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        func page(in view: UIView) -> FlowWebReaderView? {
            (view as? FlowWebReaderView) ?? view.subviews.lazy.compactMap { page(in: $0) }.first
        }
        var found: FlowWebReaderView?
        for _ in 0..<400 where found == nil || bridge.controller.currentState().i(path: "r.parts", default: 0) == 0 {
            found = page(in: window)
            try await Task.sleep(for: .milliseconds(25))
        }
        try await check(XCTUnwrap(found))
    }

    /// Waits for the chapter just asked for: the counts in the state are the last one's until then.
    private func awaitLaidOut(_ web: FlowWebReaderView) async throws {
        for _ in 0..<200 where !web.placeSettled || web.pageCount < 4 { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertGreaterThan(web.pageCount, 3)
    }

    private func awaitState(_ controller: FumihaIosController, _ holds: (UiState) -> Bool,
                            line: UInt = #line) async throws {
        for _ in 0..<200 where !holds(controller.currentState()) { try await Task.sleep(for: .milliseconds(25)) }
        let state = controller.currentState()
        XCTAssertTrue(holds(state), "page \(state.i(path: "r.page", default: 0)), screen \(state.i(path: "r.part", default: 0))",
                      line: line)
    }

    /// The first answer of [script] that is not empty, or an empty one when it never gives any.
    private func awaitScript(_ web: FlowWebReaderView, _ script: String) async throws -> String {
        for _ in 0..<160 {
            let answer = try? await web.webView.callAsyncJavaScript(script, arguments: [:], in: nil, contentWorld: .page) as? String
            if let answer, !answer.isEmpty {
                // The page may still be on its way; what it answers at rest counts.
                try await Task.sleep(for: .milliseconds(300))
                let rest = try? await web.webView.callAsyncJavaScript(script, arguments: [:], in: nil, contentWorld: .page) as? String
                if rest == answer { return answer }
            }
            try await Task.sleep(for: .milliseconds(25))
        }
        return ""
    }

    /// Puts an underline on [quote] of chapter [page], the way the page's own selection does.
    private func mark(_ quote: String, page: Int32, bridge: FumihaIosBridge) async throws {
        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(),
            updates: ["r.page": page, "r.tool.mode": "selection", "r.tool.text": quote, "r.tool.flowOffset": Int32(-1)]
        ))
        bridge.controller.dispatch(action: "markSelection:underline")
        bridge.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: bridge.controller.currentState(), updates: ["r.page": Int32(2)]
        ))
        try await Task.sleep(for: .milliseconds(200))
    }

    /// Waits until the page has turned and stays: a view in no window can be sent back for a moment.
    private func settle(_ view: FlowWebReaderView) async throws {
        var still = 0
        for _ in 0..<100 where still < 5 {
            try await Task.sleep(for: .milliseconds(20))
            let at = try await view.webView.evaluateJavaScript("Math.abs(window.scrollX) / window.innerWidth") as? Double
            still = at == Double(view.pageIndex) && view.placeOffset != nil ? still + 1 : 0
        }
    }

    private func headOfPage(_ view: FlowWebReaderView) async throws -> String {
        let text = try await view.webView.callAsyncJavaScript("""
            const style = getComputedStyle(document.body);
            const caret = document.caretRangeFromPoint(parseFloat(style.paddingLeft) + 2, parseFloat(style.paddingTop) + 12);
            return caret.startContainer.data.substr(caret.startOffset, 40);
            """, arguments: [:], in: nil, contentWorld: .page)
        return try XCTUnwrap(text as? String)
    }

    private func epub(progression: String = "", language: String = "en", css: String = "", chapters: [String]) throws -> URL {
        let items = chapters.indices.map { "<item id=\"c\($0)\" href=\"c\($0).xhtml\" media-type=\"application/xhtml+xml\"/>" }.joined()
        let refs = chapters.indices.map { "<itemref idref=\"c\($0)\"/>" }.joined()
        let side = progression.isEmpty ? "" : " page-progression-direction=\"\(progression)\""
        let opf = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Deneme \(language)</dc:title><dc:language>\(language)</dc:language>
          </metadata>
          <manifest><item id="css" href="style.css" media-type="text/css"/>\(items)</manifest>
          <spine\(side)>\(refs)</spine>
        </package>
        """
        let container = """
        <?xml version="1.0"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>
        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>
        """
        var entries: [(String, Data)] = [
            ("mimetype", Data("application/epub+zip".utf8)),
            ("META-INF/container.xml", Data(container.utf8)),
            ("OEBPS/content.opf", Data(opf.utf8)),
            ("OEBPS/style.css", Data(css.utf8)),
        ]
        for (index, body) in chapters.enumerated() {
            let page = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>\(index + 1)</title>
            <link rel="stylesheet" type="text/css" href="style.css"/></head><body>\(body)</body></html>
            """
            entries.append(("OEBPS/c\(index).xhtml", Data(page.utf8)))
        }
        // The parser keeps an unpacked copy under the name of the folder the file lies in.
        let folder = tempRoot.appending(path: UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let url = folder.appending(path: "book-\(language).epub")
        try ZipArchive.createStoredArchive(entries: entries).write(to: url)
        return url
    }

    private func flow(_ url: URL) throws -> FlowBook {
        guard case let .flow(book) = try BookDocumentLoader.open(url: url, format: .epub) else {
            throw BookDocumentError.unreadable("not a flowing book")
        }
        return book
    }

    private func show(_ book: FlowBook, in view: FlowWebReaderView, chapter: Int = 0,
                      style: FlowTypographyStyle = .default,
                      startAt: Double? = nil, startOffset: Int? = nil) async throws {
        var reported = false
        let kept = view.onPages
        view.onPages = { index, count in reported = true; kept?(index, count) }
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: chapter, cacheKey: UUID().uuidString, style: style,
                  startAt: startAt, startOffset: startOffset)
        for _ in 0..<400 where !reported || view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertTrue(reported, "the chapter was not laid out")
        // The fallback layout is the last one a chapter makes on its own.
        try await Task.sleep(for: .milliseconds(500))
    }

    private func open(_ url: URL) async throws -> FumihaIosBridge {
        let book = try await store.importBook(from: url)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        let id = try await awaitBook(book.title, in: bridge.controller)
        bridge.controller.dispatch(action: "open:\(id)")
        XCTAssertEqual(bridge.controller.currentState().s(path: "screen", default: ""), "reader")
        return bridge
    }

    private func awaitBook(_ title: String, in controller: FumihaIosController) async throws -> Int32 {
        for _ in 0..<200 {
            if let found = controller.currentState().books.first(where: { $0.t == title }) { return found.id }
            try await Task.sleep(for: .milliseconds(20))
        }
        throw BookDocumentError.unreadable("\(title) did not reach the shelf")
    }
}
