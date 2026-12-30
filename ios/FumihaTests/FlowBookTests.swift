import FumihaKit
import JavaScriptCore
import PDFKit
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

    // MARK: - Text layout

    private static let publisherCss = """
        p { text-align: justify; text-indent: 3em; margin: 0; } .mid { text-align: center; }
        h1 { text-align: center; } .verse p { text-align: right; }
        """

    private func laidOut(_ choice: TextLayoutChoice, language: String = "tr", css: String = publisherCss, width: Double = 360,
                         rows fromRight: Bool = false) async throws -> [String: String] {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi ve geri döndü."
        let body = "<h1>Bir</h1><p class='mid'>* * *</p><p id='plain'>\(line) \(line)</p><div class='verse'><p id='verse'>Dize</p></div>"
        let state = FumihaIosRootKt.updateFieldsInState(state: FumihaIosRootKt.initialIosState(), updates: choice.fields)
        let book = try flow(epub(progression: fromRight ? "rtl" : "", language: language, css: css, chapters: [body]))
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: width, height: 640))
        let style = FlowTypographyStyle(state: state, verticalRTL: false, language: language, rowsFromRight: fromRight)
        try await show(book, in: view, style: style)
        // A change made while the chapter is open comes to the same as one made before.
        view.load(book: book, chapterIndex: 0, cacheKey: "same", style: style)
        return try await view.webView.callAsyncJavaScript("""
            const of = (q, name) => getComputedStyle(document.querySelector(q))[name];
            return {plain: of('#plain', 'textAlign'), mid: of('.mid', 'textAlign'), title: of('h1', 'textAlign'),
                    verse: of('#verse', 'textAlign'), indent: of('#plain', 'textIndent'), top: of('#plain', 'marginTop'),
                    hyphens: of('#plain', 'webkitHyphens'), letter: of('#plain', 'letterSpacing'),
                    rem: getComputedStyle(document.documentElement).fontSize};
            """, arguments: [:], in: nil, contentWorld: .page) as? [String: String] ?? [:]
    }

    func testTheReadersTextLayoutGoesOverThePublishers() async throws {
        let left = try await laidOut(.init(align: "left", hyphenate: false))
        XCTAssertEqual(left["plain"], "start")
        XCTAssertEqual(left["hyphens"], "none")
        // Lines the publisher set apart keep their place.
        XCTAssertEqual(left["mid"], "center")
        XCTAssertEqual(left["title"], "center")
        XCTAssertEqual(left["verse"], "right")
        // What has not been set is the publisher's.
        XCTAssertEqual(left["top"], "0px")
        XCTAssertNotEqual(left["indent"], "0px")

        let plainCss = "p { text-align: left; }"
        let set = try await laidOut(.init(align: "justify", indent: 1, paragraphSpacing: 1.5, letterSpacing: 0.1), css: plainCss)
        let rem = try XCTUnwrap(Double(set["rem"]?.dropLast(2) ?? ""))
        XCTAssertEqual(set["plain"], "justify")
        XCTAssertEqual(set["hyphens"], "auto")
        XCTAssertEqual(try XCTUnwrap(Double(set["indent"]?.dropLast(2) ?? "")), rem, accuracy: 0.1)
        XCTAssertEqual(try XCTUnwrap(Double(set["top"]?.dropLast(2) ?? "")), rem * 1.5, accuracy: 0.1)
        XCTAssertEqual(try XCTUnwrap(Double(set["letter"]?.dropLast(2) ?? "")), rem * 0.1, accuracy: 0.1)

        // The publisher's style, asked for, is left alone.
        let publisher = try await laidOut(.init(align: "left", ignorePublisher: false))
        XCTAssertEqual(publisher["plain"], "justify")
    }

    /// Justified where it stays even, as on Android: broken words, a long line, or no word gaps.
    func testAutomaticAlignmentJustifiesOnlyEvenLines() async throws {
        let short = try await laidOut(.init(hyphenate: false), width: 280)
        XCTAssertEqual(short["plain"], "start")
        XCTAssertEqual(short["mid"], "center")
        let wide = try await laidOut(.init(hyphenate: false), width: 900)
        XCTAssertEqual(wide["plain"], "justify")
        let broken = try await laidOut(.init(), language: "en")
        XCTAssertEqual(broken["plain"], "justify")
        let japanese = try await laidOut(.init(hyphenate: false), language: "ja")
        XCTAssertEqual(japanese["plain"], "justify")
        let arabic = try await laidOut(.init(align: "left"), language: "ar", rows: true)
        XCTAssertEqual(arabic["plain"], "start")
    }

    /// The same breaks as Android's `TurkishHyphensTest` has.
    func testTurkishWordsAreBrokenBySyllable() throws {
        let context = try XCTUnwrap(JSContext())
        context.evaluateScript(FlowWebReaderView.turkishScript)
        func split(_ text: String) -> String? {
            context.setObject(text, forKeyedSubscript: "text" as NSString)
            return context.evaluateScript("""
                var from = 0; fumihaTurkishCuts(text).concat([text.length]).map(function (at) {
                    var part = text.slice(from, at); from = at; return part; }).join('-')
                """)?.toString()
        }
        for word in ["bi-çim-de", "ta-ra-fın-dan", "ge-liş-me-le-ri", "dal-gın", "an-ne-mi", "kork-tu", "Türk-çe-nin",
                     "İs-tan-bul", "İS-TAN-BUL", "ya-ğı-şın", "IR-MAK-LAR", "Ar-ra-kis'e", "ara-ba", "oku-la", "ki-tap",
                     "ata", "anne", "ağaç", "1234567", "https://example.com/kitaplar", "ornek@posta.com", "dosya.txt", "Kitap2"] {
            let whole = word.replacingOccurrences(of: "-", with: "")
            XCTAssertEqual(split(whole), word)
        }
    }

    /// The breaks change how a line ends and nothing else: the text, its letters' numbers, a mark on it.
    func testBrokenTurkishWordsLeaveTheTextAsItIs() async throws {
        let line = "Kasabanın feneri rüzgârda titrerken büyükannesinin defterindeki tarihleri birer birer okumuştu."
        let book = try flow(epub(language: "tr", chapters: ["<p>\(line)</p>"]))
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 220, height: 640))
        var state = FumihaIosRootKt.initialIosState()
        func style() -> FlowTypographyStyle { .init(state: state, verticalRTL: false, language: "tr") }
        state = FumihaIosRootKt.updateFieldsInState(state: state, updates: TextLayoutChoice(ignorePublisher: false).fields)
        try await show(book, in: view, style: style())
        view.setMarks([.init(CatalogAnnotationRecord(id: "m", fields: ["text": "büyükannesinin", "flowOffset": 36, "style": "underline"]))])
        let asked = """
            const mark = Array.from(CSS.highlights.get('fumiha-underline') || [])[0], p = document.querySelector('p');
            return [p.textContent, mark ? mark.toString() : '', document.querySelectorAll('.fumiha-cut').length > 0,
                    p.offsetHeight].join('|');
            """
        let whole = try await awaitScript(view, asked).split(separator: "|").map(String.init)
        XCTAssertEqual(Array(whole.prefix(3)), [line, "büyükannesinin", "false"])
        // Hyphenation comes in while the chapter is open and marked.
        state = FumihaIosRootKt.updateFieldsInState(state: state, updates: TextLayoutChoice().fields)
        view.applyStyle(style())
        let broken = try await awaitScript(view, asked).split(separator: "|").map(String.init)
        XCTAssertEqual(Array(broken.prefix(3)), [line, "büyükannesinin", "true"])
        XCTAssertLessThan(try XCTUnwrap(Int(broken[3])), try XCTUnwrap(Int(whole[3])))
    }

    func testKeptTextLayoutIsBroughtToWhereItWorks() async throws {
        let stored = "fumiha.ui.prefs.v1"
        func start(_ saved: [String: Any]) -> TextLayoutChoice {
            prefs.removePersistentDomain(forName: suite)
            if !saved.isEmpty { prefs.set(saved, forKey: stored) }
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            defer { withExtendedLifetime(bridge) {} }
            return TextLayoutChoice(state: bridge.controller.currentState())
        }
        XCTAssertEqual(start([:]), .standard)
        // Never touched: what everyone starts with.
        XCTAssertEqual(start(["hand": "right"].merging(TextLayoutChoice.unusedBefore.fields) { $1 }), .standard)
        // Chosen while it did nothing: kept, and it works now.
        var chosen = TextLayoutChoice.unusedBefore
        chosen.align = "left"
        XCTAssertEqual(start(chosen.fields), TextLayoutChoice(align: "left", hyphenate: false, paragraphSpacing: 0.6))

        // The publisher's style asked for from now on stays asked for.
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        bridge.controller.dispatch(action: "set:r.a.nopub:false")
        bridge.controller.dispatch(action: "set:r.a.indent:true")
        bridge.persistPreferences()
        let again = FumihaIosBridge(store: store, defaults: prefs)
        let kept = TextLayoutChoice(state: again.controller.currentState())
        XCTAssertFalse(kept.ignorePublisher)
        XCTAssertEqual(kept.indent, 1)
    }

    /// Handwriting in an EPUB lies on the layout it was written on. Bringing the settings forward
    /// must not take it off the page; choosing another text layout may, as it always did.
    func testABookWithHandwritingKeepsItsLayoutUntilAnotherIsChosen() async throws {
        var before = TextLayoutChoice.unusedBefore
        before.align = "left"
        prefs.set(before.fields, forKey: "fumiha.ui.prefs.v1")
        let url = try epub(language: "tr", css: Self.publisherCss, chapters: ["<p id='plain'>Bir satır yazı.</p>"])
        let written = try await store.importBook(from: url)
        try store.database().saveReaderAttachment(
            bookId: written.id, kind: "ink", slot: "50200001",
            payload: "[{\"w\":3,\"c\":\"#1E1D1B\",\"pts\":\"11,22 33,44\"}]"
        )
        let bridge = try await open(url)
        let controller = bridge.controller
        try await inWindow(bridge) { web in
            @MainActor func align() async throws -> String {
                try await self.awaitScript(web, "return document.querySelector('#plain') ? getComputedStyle(document.querySelector('#plain')).textAlign : ''")
            }
            let old = FlowTypographyStyle(state: controller.currentState(), verticalRTL: false, oldLayout: before)
            XCTAssertFalse(old.layoutSignature.contains("rules"))
            XCTAssertEqual(web.layoutSignature, old.layoutSignature(size: web.bounds.size))
            let kept = try await align()
            XCTAssertEqual(kept, "justify")
            // The panel showed "left" all along; tapping it is a choice all the same.
            controller.dispatch(action: "set:r.a.align:left")
            let chosen = try await align()
            XCTAssertEqual(chosen, "start")
            XCTAssertTrue(web.layoutSignature.contains("rules"))
        }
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

    // MARK: - Two books

    /// The tools are the front book's. The first words picked in the other book brought none: the
    /// page tells its reader of them itself, and nothing had said that the hand had moved over.
    func testWordsPickedInTheOtherBookBringItsToolsAtOnce() async throws {
        let bridge = try await open(epub(language: "tr", chapters: ["<p>Birinci kitap.</p>"]))
        _ = try await store.importBook(from: epub(language: "en", chapters: ["<p>The second book.</p>"]))
        bridge.refreshCatalog()
        let controller = bridge.controller
        let id = try await awaitBook("Deneme en", in: controller)
        controller.dispatch(action: "compare:\(id)")
        let second = try XCTUnwrap(controller.beside)
        try await inWindow(bridge) { web in
            let window = try XCTUnwrap(web.window)
            func pages(in view: UIView) -> [FlowWebReaderView] {
                (view as? FlowWebReaderView).map { [$0] } ?? view.subviews.flatMap { pages(in: $0) }
            }
            for _ in 0..<200 where pages(in: window).filter({ $0.placeSettled }).count < 2 {
                try await Task.sleep(for: .milliseconds(25))
            }
            let shown = pages(in: window)
            XCTAssertEqual(shown.count, 2)
            for (words, reader) in [("second book", second), ("Birinci kitap", controller), ("The second", second)] {
                for page in shown {
                    let found = try? await page.webView.callAsyncJavaScript("""
                        const node = document.querySelector('p') && document.querySelector('p').firstChild;
                        const text = document.body.textContent, at = text.indexOf(words);
                        if (at < 0) return false;
                        const all = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
                        const range = document.createRange(); let from = 0, piece, begun = false;
                        while ((piece = all.nextNode())) {
                            if (!begun && at < from + piece.length) { range.setStart(piece, at - from); begun = true; }
                            if (begun && at + words.length <= from + piece.length) { range.setEnd(piece, at + words.length - from); break; }
                            from += piece.length;
                        }
                        getSelection().removeAllRanges(); getSelection().addRange(range); return true;
                        """, arguments: ["words": words], in: nil, contentWorld: .page) as? Bool
                    if found == true { break }
                }
                try await self.awaitState(reader) { $0.s(path: "r.tool.text", default: "") == words }
                XCTAssertTrue(controller.front === reader, "\(words) was picked in the other book")
                XCTAssertEqual(controller.frontState().s(path: "r.tool.mode", default: ""), "selection")
            }
        }
    }

    // MARK: - Words picked

    /// Turning the device lets go of the words that were picked, and their tools close with them.
    func testTurningTheDeviceLetsGoOfTheWordsPicked() async throws {
        let book = try flow(epub(language: "tr", chapters: ["<p id='p'>Kasabanın eski feneri.</p>"]))
        let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 640, height: 360))
        var picked: [String] = []
        view.onSelectionChange = { text, _, _ in picked.append(text) }
        try await show(book, in: view)
        _ = try await view.webView.callAsyncJavaScript("""
            const range = document.createRange(); range.selectNodeContents(document.querySelector('#p'));
            getSelection().addRange(range);
            """, arguments: [:], in: nil, contentWorld: .page)
        for _ in 0..<100 where picked.isEmpty { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(picked.last, "Kasabanın eski feneri.")
        // A bar that opens under the page changes its height alone, and the words stay picked.
        view.frame.size.height = 300
        view.layoutIfNeeded()
        XCTAssertEqual(picked.last, "Kasabanın eski feneri.")
        view.frame.size = CGSize(width: 360, height: 640)
        view.layoutIfNeeded()
        XCTAssertEqual(picked.last, "")
        let left = try await view.webView.evaluateJavaScript("getSelection().toString()") as? String
        XCTAssertEqual(left, "")
    }

    // MARK: - Words of the app

    /// What the app says is said in each of its languages: a text missing from one shows its English key.
    func testEveryTextIsInAllThreeLanguages() throws {
        func texts(_ language: String) throws -> [String: String] {
            let path = try XCTUnwrap(Bundle.main.path(forResource: "Localizable", ofType: "strings", inDirectory: nil, forLocalization: language))
            return try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
        }
        let english = try texts("en")
        XCTAssertNotNil(english["Dictionary removed."])
        func gaps(_ text: String) -> [String] {
            text.matches(of: /%(?:lld|d|@)/).map { String($0.output) }.sorted()
        }
        for language in ["tr", "ja"] {
            let other = try texts(language)
            XCTAssertEqual(Set(other.keys).symmetricDifference(english.keys), [], language)
            for (key, text) in other { XCTAssertEqual(gaps(text), gaps(key), "\(language): \(key)") }
        }
    }

    // MARK: - Marks

    /// A mark over a word with a reading above it colours the word, not only the small letters.
    func testAMarkColoursTheWordUnderItsReading() async throws {
        for vertical in [true, false] {
            let page = "<p>東の<ruby>灯台<rt>とうだい</rt></ruby>の回廊から見た。</p>"
            let book = try flow(epub(progression: vertical ? "rtl" : "", language: "ja", chapters: [page]))
            let view = FlowWebReaderView(frame: CGRect(x: 0, y: 0, width: 360, height: 400))
            let state = FumihaIosRootKt.initialIosState()
            try await show(book, in: view, style: .init(state: state, verticalRTL: vertical, language: "ja"))
            view.setMarks([.init(CatalogAnnotationRecord(id: "m", fields: ["text": "東の灯台とうだいの回廊", "flowOffset": 0, "hlc": 0]))])
            // Between the word's two letters, at their edge: paper or colour, and no ink.
            let box = try await view.webView.callAsyncJavaScript("""
                const text = document.querySelector('ruby').firstChild.firstChild, range = document.createRange();
                range.setStart(text, 0); range.setEnd(text, 1);
                const r = range.getBoundingClientRect();
                return document.body.textContent.startsWith('東の灯台とうだいの回廊') ? [r.left + 1.5, r.top + 1.5] : [];
                """, arguments: [:], in: nil, contentWorld: .page) as? [Double]
            let point = try XCTUnwrap(box)
            XCTAssertEqual(point.count, 2)
            var blue = 255
            for _ in 0..<40 where blue > 180 {
                try await Task.sleep(for: .milliseconds(50))
                blue = try self.pixel(await view.webView.takeSnapshot(configuration: nil), at: CGPoint(x: point[0], y: point[1])).blue
            }
            XCTAssertLessThan(blue, 180, vertical ? "vertical" : "in rows")
        }
    }

    private func pixel(_ image: UIImage, at point: CGPoint) throws -> (red: Int, green: Int, blue: Int) {
        var bytes = [UInt8](repeating: 0, count: 4)
        let context = try XCTUnwrap(CGContext(data: &bytes, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
                                              space: CGColorSpaceCreateDeviceRGB(),
                                              bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue))
        let whole = try XCTUnwrap(image.cgImage), scale = CGFloat(whole.width) / image.size.width
        let one = try XCTUnwrap(whole.cropping(to: CGRect(x: (point.x * scale).rounded(), y: (point.y * scale).rounded(), width: 1, height: 1)))
        context.draw(one, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return (Int(bytes[0]), Int(bytes[1]), Int(bytes[2]))
    }

    /// A page marked from end to end is still turned at its sides, and its menu is a second tap away.
    func testAPageMarkedFromEndToEndCanBeTurnedAndItsMenuOpened() async throws {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi ve geri döndü."
        let body = "<p>" + Array(repeating: line, count: 60).joined(separator: " ") + "</p>"
        let bridge = try await open(epub(language: "tr", chapters: [body]))
        let controller = bridge.controller
        try await inWindow(bridge) { web in
            try await self.awaitLaidOut(web)
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.tool.mode": "selection", "r.tool.flowOffset": Int32(0),
                "r.tool.text": Array(repeating: line, count: 60).joined(separator: " "),
            ]))
            controller.dispatch(action: "markSelection:highlight")
            _ = try await self.awaitScript(web, "return (window.__fumihaMarkRanges || []).length ? 'marked' : ''")
            func click(_ x: Double) -> String {
                """
                document.elementFromPoint(innerWidth * \(x), innerHeight / 2).dispatchEvent(new MouseEvent('click',
                    {bubbles: true, clientX: innerWidth * \(x), clientY: innerHeight / 2})); 0
                """
            }
            // At the side the page turns; no tools open.
            _ = try await web.webView.evaluateJavaScript(click(0.9))
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == 2 }
            XCTAssertEqual(controller.currentState().s(path: "r.tool.mode", default: ""), "")
            // In the middle the mark's tools open, and a second tap changes them for the menu.
            _ = try await web.webView.evaluateJavaScript(click(0.5))
            try await self.awaitState(controller) { $0.s(path: "r.tool.mode", default: "") == "annotation" }
            _ = try await web.webView.evaluateJavaScript(click(0.5))
            try await self.awaitState(controller) { $0.b(path: "r.menu", default: false) }
            XCTAssertEqual(controller.currentState().s(path: "r.tool.mode", default: ""), "")
        }
    }

    // MARK: - Positions

    func testPositionsAreCountedAsAndroidCountsThem() throws {
        XCTAssertEqual([0, 1, 1024, 1025, 3000].map(BookPositions.count(bytes:)), [1, 1, 1, 2, 3])
        XCTAssertNil(BookPositions(counts: []))
        // The second chapter stands outside the reading order.
        let book = try XCTUnwrap(BookPositions(counts: [3, 0, 1, 5]))
        XCTAssertEqual(book.total, 9)
        XCTAssertEqual(book.starts, [1, 4, 4, 5])
        XCTAssertEqual([0, 0.1, 0.5, 0.6, 0.99].map { book.number(page: 1, at: $0) }, [1, 2, 2, 3, 3])
        XCTAssertEqual(book.number(page: 4, at: 1), 9)
        for number in 1...9 {
            let place = book.place(of: number)
            XCTAssertEqual(book.number(page: place.page, at: place.at), number)
        }
        XCTAssertEqual(book.place(of: 4).page, 3)
        XCTAssertEqual(book.place(share: 1).page, 4)
        XCTAssertEqual(book.share(page: 4, through: 0.5), 6.5 / 9, accuracy: 0.0001)
    }

    func testAnEpubShowsAndTakesPositionsAndKeepsItsChapters() async throws {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi ve geri döndü."
        func chapter(_ count: Int) -> String { (1...count).map { "<p>\($0). \(line)</p>" }.joined() }
        let url = try epub(language: "tr", chapters: [chapter(12), chapter(90), chapter(40)])
        // Stored whole, so what a chapter takes in the file is its own length.
        let archive = try ZipArchive(url: url)
        let counts = try (0..<3).map { index in
            BookPositions.count(bytes: try XCTUnwrap(archive.entry(named: "OEBPS/c\(index).xhtml")).compressedSize)
        }
        let bridge = try await open(url)
        let controller = bridge.controller
        let key = try XCTUnwrap(try store.database().books().first).id
        XCTAssertEqual(Int(controller.currentState().shownPages), counts.reduce(0, +))
        XCTAssertGreaterThan(counts[1], 5)
        try await inWindow(bridge) { web in
            // A typed number opens the screen it stands for, not a chapter of that number.
            let wanted = counts[0] + counts[1] / 2
            controller.dispatch(action: "epubPage:\(wanted)")
            try await self.awaitLaidOut(web)
            try await self.awaitState(controller) { abs(Int($0.shownPage) - wanted) <= 1 }
            XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
            XCTAssertGreaterThan(controller.currentState().i(path: "r.part", default: 0), 1)
            let screen = controller.currentState().i(path: "r.part", default: 0)
            let screens = controller.currentState().i(path: "r.parts", default: 0)

            // What is kept, and goes to other devices, is the place as Android keeps it.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(),
                updates: ["r.tool.mode": "selection", "r.tool.text": "80. Sabahın", "r.tool.flowOffset": Int32(-1)]
            ))
            controller.dispatch(action: "markSelection:underline")
            let row = try XCTUnwrap(try self.store.database().annotations(bookId: key).first)
            XCTAssertGreaterThan(row.page, 0)
            controller.dispatch(action: "bm")
            let number = Int(controller.currentState().shownPage)
            XCTAssertEqual(controller.currentState().ints(path: "r.bms").map(\.intValue), [number])
            let kept = try XCTUnwrap(BookLocator(try self.store.database().readingPosition(bookId: key)))
            XCTAssertEqual(kept.file, "OEBPS/c1.xhtml")
            XCTAssertEqual(kept.number, Int(controller.currentState().shownPage))

            // Leaving for the last position and going back returns to the same screen.
            controller.dispatch(action: "epubPage:\(counts.reduce(0, +))")
            try await self.awaitState(controller) { $0.i(path: "r.page", default: 0) == 3 }
            try await self.awaitLaidOut(web)
            XCTAssertTrue(controller.currentState().b(path: "r.canReturn", default: false))
            controller.dispatch(action: "backpos")
            try await self.awaitState(controller) {
                $0.i(path: "r.page", default: 0) == 2 && $0.i(path: "r.part", default: 0) == screen
                    && $0.i(path: "r.parts", default: 0) == screens
            }
            try await self.awaitLaidOut(web)
            // A jump inside the chapter can be undone too.
            controller.dispatch(action: "epubPage:\(counts[0] + 1)")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == 1 }
            controller.dispatch(action: "backpos")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == screen }
        }
    }

    // MARK: - Places kept on another device

    func testAPlaceIsReadAndWrittenAsAndroidDoes() throws {
        let android = #"{"href":"OEBPS/B%C3%B6l%C3%BCm%201.xhtml#a","type":"application/xhtml+xml","title":"Bir","# +
            #""locations":{"position":7,"progression":0.25,"totalProgression":0.5,"cssSelector":"p"},"# +
            #""text":{"before":"önce ","highlight":"söz","after":" sonra"}}"#
        let place = try XCTUnwrap(BookLocator(android))
        XCTAssertEqual(place.file, "OEBPS/Bölüm 1.xhtml")
        XCTAssertEqual(place.number, 7)
        XCTAssertEqual(place.share, 0.25)
        XCTAssertEqual([place.before, place.words, place.after], ["önce ", "söz", " sonra"])
        XCTAssertEqual(BookLocator(place.json), place)
        XCTAssertTrue(place.json.contains(#""href":"OEBPS/B%C3%B6l%C3%BCm%201.xhtml""#), place.json)
        // A notebook keeps the place inside the record of its quote.
        XCTAssertEqual(BookLocator(place.citation(text: "söz")), place)
        for other in [nil, "", "pdf2:3:page:fit:100:0:0:0", "txt1:40:2", "{}", "[]"] { XCTAssertNil(BookLocator(other)) }
    }

    func testAnEpubReadOnAndroidGoesOnWhereItWasLeft() async throws {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi."
        func chapter(_ name: String) -> String { (1...80).map { "<p>\(name) \($0). \(line)</p>" }.joined() }
        let url = try epub(language: "tr", chapters: [chapter("Bir"), chapter("İki"), chapter("Üç")])
        let title = try await store.importBook(from: url).title
        let db = try store.database()
        let key = try XCTUnwrap(try db.books().first).id
        func place(_ share: Double, words: String = "", before: String = "", after: String = "") -> String {
            var place = BookLocator(file: "OEBPS/c1.xhtml", share: share, number: 14, bookShare: 0.5)
            place.words = words; place.before = before; place.after = after
            return place.json
        }
        let flow = try flow(url)
        XCTAssertEqual(flow.place(of: BookLocator(place(0.62)))?.at, 0.62)
        XCTAssertEqual(flow.place(of: BookLocator(place(1)))?.at, 0)
        XCTAssertNil(flow.place(of: nil))
        let left = place(0.62)
        try db.saveReadingPosition(bookId: key, location: left, progress: 54)
        let mark: [String: Any] = [
            "v": 1, "page": 14, "text": "martılar bir süre", "style": "highlight", "hlc": 1, "note": "", "createdAt": 5,
            "locator": place(0.3, words: "martılar bir süre", before: "İki 24. Sabahın ilk vapuru iskeleden ayrıldı, ", after: " peşinden geldi."),
        ]
        let raw = String(decoding: try JSONSerialization.data(withJSONObject: mark), as: UTF8.self)
        try db.saveReaderAttachment(bookId: key, kind: "annotation", slot: "m1", payload: raw)
        try db.saveReaderAttachment(bookId: key, kind: "bookmark", slot: "13", payload: place(0.4))

        let bridge = try await openKept(title)
        let controller = bridge.controller
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertEqual(controller.currentState().ints(path: "r.bms").map(\.intValue), [13])
        try await inWindow(bridge) { web in
            try await self.awaitLaidOut(web)
            try await self.awaitState(controller) { $0.i(path: "r.parts", default: 0) > 3 }
            let state = controller.currentState()
            let part = Double(state.i(path: "r.part", default: 0) - 1), parts = Double(state.i(path: "r.parts", default: 1))
            XCTAssertLessThanOrEqual(abs(part / parts - 0.62), 1.01 / parts)
            // Opening the book moves nothing the other device kept.
            XCTAssertEqual(try db.readingPosition(bookId: key), left)
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "bookmark"), ["13": place(0.4)])
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "annotation"), ["m1": raw])
            // Of the same words the ones marked are coloured.
            let marked = try await self.awaitScript(web, """
                const r = (window.__fumihaMarkRanges || [])[0];
                return r ? r.range.startContainer.parentElement.closest('p').textContent.slice(0, 7) + '|' + r.range.toString() : ''
                """)
            XCTAssertEqual(marked, "İki 24.|martılar bir süre")

            // A page turned is a new place, in the same form.
            controller.dispatch(action: "turn:1")
            try await self.awaitState(controller) { Double($0.i(path: "r.part", default: 0)) == part + 2 }
            let now = try XCTUnwrap(BookLocator(try db.readingPosition(bookId: key)))
            XCTAssertEqual(now.file, "OEBPS/c1.xhtml")
            XCTAssertGreaterThan(now.share, 0.6)
            XCTAssertNotEqual(now.json, left)
        }
    }

    /// A keyboard lays the page out in more screens for a while; the pages are not counted by those.
    func testPagesAreNotCountedByWhatTheKeyboardLeaves() async throws {
        let line = "<p>Sabahın ilk vapuru iskeleden ayrıldı, martılar peşinden geldi, kaptan düdüğü iki kez çaldı.</p>"
        let chapter = String(repeating: line, count: 90)
        let bridge = try await open(epub(language: "tr", chapters: [chapter, chapter, chapter]))
        let controller = bridge.controller
        try await inWindow(bridge) { web in
            controller.dispatch(action: "jump:2")
            try await self.awaitLaidOut(web)
            let window = try XCTUnwrap(web.window)
            let whole = window.frame
            let layout = web.layoutSignature
            let page = controller.currentState().screenPage
            let pages = controller.currentState().screenPages
            let laid = web.pageCount
            NotificationCenter.default.post(name: UIResponder.keyboardWillShowNotification, object: nil)
            window.frame.size.height = whole.height * 0.55
            for _ in 0..<120 where web.pageCount <= laid { try await Task.sleep(for: .milliseconds(25)) }
            XCTAssertGreaterThan(web.pageCount, laid)
            try await Task.sleep(for: .milliseconds(300))
            XCTAssertEqual(controller.currentState().screenPages, pages)
            XCTAssertEqual(controller.currentState().screenPage, page)
            window.frame = whole
            for _ in 0..<120 where web.pageCount != laid || web.layoutSignature != layout { try await Task.sleep(for: .milliseconds(25)) }
            NotificationCenter.default.post(name: UIResponder.keyboardDidHideNotification, object: nil)
            try await Task.sleep(for: .milliseconds(300))
            XCTAssertEqual(controller.currentState().screenPages, pages)
            controller.dispatch(action: "turn:1")
            try await self.awaitState(controller) { $0.screenPage == page + 1 }
        }
    }

    /// The words under a bookmark are told apart where the page tells them apart, and carry no readings.
    func testABookmarksWordsAreNotRunTogether() async throws {
        let rest = String(repeating: "<p>Sabahın ilk vapuru iskeleden ayrıldı, martılar peşinden geldi.</p>", count: 120)
        let bridge = try await open(epub(language: "tr", chapters: [
            "<h1>Mektup</h1><p>Defter <i>ondan</i> yaşlıydı.<br/>İlk sayfa <ruby>漢字<rt>かんじ</rt></ruby> doluydu.</p>" + rest,
        ]))
        let controller = bridge.controller
        let key = try XCTUnwrap(try store.database().books().first).id
        try await inWindow(bridge) { web in
            try await self.awaitLaidOut(web)
            controller.dispatch(action: "bm")
            try await self.awaitState(controller) { !(($0.value(path: "r.bmWords") as? [String: Any]) ?? [:]).isEmpty }
            let place = try XCTUnwrap(try self.store.database().readerAttachments(bookId: key, kind: "bookmark").values.first)
            let words = BookmarkWordsKt.wordsOfBookmark(place: place)
            XCTAssertTrue(words.hasPrefix("Mektup Defter ondan yaşlıydı. İlk sayfa 漢字 doluydu. Sabahın ilk"), words)
        }
    }

    func testABookmarkOpensTheScreenItWasPutOn() async throws {
        // Words that do not repeat, so that a chapter packed in the file still has several positions.
        func chapter(_ seed: UInt64) -> String {
            var value = seed
            return (1...120).map { _ in
                let words = (0..<12).map { _ -> String in
                    value = value &* 6364136223846793005 &+ 1442695040888963407
                    return String(value >> 24, radix: 36)
                }
                return "<p>\(words.joined(separator: " "))</p>"
            }.joined()
        }
        let url = try epub(language: "tr", chapters: [chapter(1), chapter(2), chapter(3)])
        let bridge = try await open(url)
        let controller = bridge.controller
        let db = try store.database()
        let key = try XCTUnwrap(try db.books().first).id
        let positions = try XCTUnwrap(try flow(url).positions)
        XCTAssertGreaterThan(positions.counts[1], 6)
        func marks() -> [Int] { controller.currentState().ints(path: "r.bms").map(\.intValue) }
        func here() -> Int { controller.currentState().bookmarksHere.count }
        func part() -> Int32 { controller.currentState().i(path: "r.part", default: 0) }
        func go(_ number: Int) async throws {
            // A typed page is one of the pages shown; without a count of the screens it is the position itself.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["r.scr.counts": [Int32]()]))
            controller.dispatch(action: "epubPage:\(number)")
            try await self.awaitState(controller) { $0.i(path: "r.page", default: 0) == 2 && abs(Int($0.shownPage) - number) <= 1 }
        }
        try await inWindow(bridge) { web in
            try await go(positions.starts[1] + 1)
            try await self.awaitLaidOut(web)
            // Two in one chapter, each with its own place.
            controller.dispatch(action: "bm")
            let first = (number: Int(controller.currentState().shownPage), part: part())
            try await go(positions.starts[1] + positions.counts[1] - 2)
            XCTAssertEqual(here(), 0)
            controller.dispatch(action: "bm")
            let second = (number: Int(controller.currentState().shownPage), part: part())
            XCTAssertGreaterThan(second.part, first.part)
            XCTAssertEqual(marks(), [first.number, second.number])
            XCTAssertEqual(here(), 1)
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "bookmark").keys.sorted(), marks().map(String.init).sorted())

            controller.dispatch(action: "bookmarkGo:\(first.number)")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == first.part }
            XCTAssertEqual(here(), 1)
            // From another chapter too.
            controller.dispatch(action: "jump:3")
            try await self.awaitState(controller) { $0.i(path: "r.page", default: 0) == 3 }
            try await self.awaitLaidOut(web)
            XCTAssertEqual(here(), 0)
            controller.dispatch(action: "bookmarkGo:\(second.number)")
            try await self.awaitState(controller) {
                $0.i(path: "r.page", default: 0) == 2 && $0.i(path: "r.part", default: 0) == second.part
            }
            // The book's map leads to the same screens.
            controller.dispatch(action: "bookMap")
            let map = try XCTUnwrap(controller.currentBookMap())
            let rows = map.entries.indices.filter { map.entries[$0].kind == SharedMapMark.bookmark }
            XCTAssertEqual(rows.count, 2)
            XCTAssertLessThan(map.entries[rows[0]].progress, map.entries[rows[1]].progress)
            controller.dispatch(action: "bookMapEntry:\(rows[0])")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == first.part }
            controller.dispatch(action: "bookmarkGo:\(second.number)")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == second.part }
            // One that comes from another device while the book is open is shown and kept, with its place.
            let third = positions.starts[2] + 1
            let brought = try XCTUnwrap(try self.flow(url).locator(page: 3, at: 0.3)).json
            try db.saveReaderAttachment(bookId: key, kind: "bookmark", slot: "\(third)", payload: brought)
            controller.dispatch(action: "turn:1")
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "bookmark")["\(third)"], brought)
            bridge.refreshCatalog()
            try await self.awaitState(controller) { _ in marks() == [first.number, second.number, third] }
            controller.dispatch(action: "turn:-1")
            try await self.awaitState(controller) { $0.i(path: "r.part", default: 0) == second.part }
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "bookmark")["\(third)"], brought)
            controller.dispatch(action: "bmdel:\(third)")
            XCTAssertEqual(marks(), [first.number, second.number])
            // The button takes away the one shown and leaves the other; a deleted one comes back in its place.
            controller.dispatch(action: "bm")
            XCTAssertEqual(marks(), [first.number])
            let kept = try db.readerAttachments(bookId: key, kind: "bookmark")
            controller.dispatch(action: "bmdel:\(first.number)")
            XCTAssertEqual(marks(), [])
            controller.dispatch(action: "removedRestore")
            XCTAssertEqual(marks(), [first.number])
            XCTAssertEqual(try db.readerAttachments(bookId: key, kind: "bookmark"), kept)
        }
    }

    /// Handwriting stands by its words: told so when written, shown by them once the page is laid out
    /// anew, and brought from Android, whose sheets are numbered by positions, by them too.
    func testHandwritingStaysByItsWordsAcrossLayoutsAndDevices() async throws {
        let words = "Deniz kıyısında rüzgâr hafifçe esiyor, martılar feneri dolaşıyordu."
        func chapter(_ name: String) -> String { (1...60).map { "<p>\(name)\($0)x \(words)</p>" }.joined() }
        let url = try epub(language: "tr", chapters: [chapter("bir"), chapter("iki"), chapter("uc")])
        _ = try await open(url)
        let db = try store.database()
        let key = try XCTUnwrap(try db.books().first).id
        let file = try flow(url).inkFile(page: 2)
        // As a tablet running Android wrote it: over "iki30x", which stood at 100, 200 of a page 800 by 1000.
        let text = (1...60).map { "iki\($0)x \(words)" }.joined()
        let at = (text as NSString).range(of: "iki30x").location
        let anchor = "1|\(at)|1000,2000,120,200|200|8000,10000|400,7600||\(file)|iki30x "
        let sheet = "\(77 * 10_000_000 + 300_000 + 9)"
        let sent: [[String: Any]] = [["w": 3, "c": "#1E1D1B", "pts": "120,260 190,262 200,280", "kind": "pen",
                                      "id": "and1", "g": "and1", "a": anchor]]
        try db.saveReaderAttachment(bookId: key, kind: "ink", slot: sheet,
                                    payload: String(decoding: JSONSerialization.data(withJSONObject: sent), as: UTF8.self))
        let bridge = try await openKept("Deneme tr")
        let controller = bridge.controller
        func saved() throws -> [String: [[String: Any]]] { try store.ink(of: XCTUnwrap(try db.books().first)) }
        func carried() -> [DemoStroke] { controller.currentState().carriedInk() }
        func left(_ stroke: DemoStroke) -> Double {
            Double(stroke.pts.split(separator: " ")[0].split(separator: ",")[0])! / 1000
        }
        /// Where a word is on the page in view, from 0 to 1; nil when it is on another screen.
        func word(_ word: String, in web: FlowWebReaderView) async throws -> (x: Double, y: Double)? {
            let said = try await self.awaitScript(web, """
                return (() => { const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
                for (let n = w.nextNode(); n; n = w.nextNode()) { const i = n.data.indexOf('\(word)'); if (i < 0) continue;
                const r = document.createRange(); r.setStart(n, i); r.setEnd(n, i + 1); const b = r.getBoundingClientRect();
                return [b.left / innerWidth, (b.top + b.height / 2) / innerHeight].join(','); } return 'none'; })()
                """)
            let parts = said.split(separator: ",").compactMap { Double($0) }
            return parts.count == 2 && (0..<1).contains(parts[0]) && (0..<1).contains(parts[1]) ? (parts[0], parts[1]) : nil
        }
        try await inWindow(bridge) { web in
            controller.dispatch(action: "jump:2")
            try await self.awaitState(controller) { $0.i(path: "r.page", default: 0) == 2 }
            try await self.awaitLaidOut(web)
            // The tablet's note is not on the chapter's first screen, and is on the one with its word.
            XCTAssertTrue(carried().isEmpty)
            for _ in 0..<40 where try await word("iki30x", in: web) == nil {
                controller.dispatch(action: "turn:1")
                try await self.settle(web)
                XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
            }
            try await self.awaitState(controller) { _ in carried().count == 1 }
            let placed = try await word("iki30x", in: web)
            let home = try XCTUnwrap(placed)
            XCTAssertEqual(left(try XCTUnwrap(carried().first)), home.x, accuracy: 0.08)

            // One written here, over the same word, is told it.
            let x = Int(home.x * 1000), y = Int(home.y * 1333)
            controller.dispatch(action: "ink:3:#1E1D1B:\(x + 2),\(y - 6) \(x + 60),\(y + 6):pen:0:")
            try await self.awaitState(controller) { _ in
                ((try? saved()) ?? [:]).values.joined().contains { ($0["a"] as? String)?.contains("iki30x") == true && $0["id"] as? String != "and1" }
            }
            let own = try XCTUnwrap(try saved().first { $0.key != sheet })
            XCTAssertEqual(own.value.count, 1)
            XCTAssertTrue((own.value[0]["a"] as? String)?.contains("|\(file)|iki30x") == true)

            // In larger type both go with the word.
            controller.dispatch(action: "set:r.f.size:26")
            try await self.settle(web)
            for _ in 0..<40 where try await word("iki30x", in: web) == nil {
                controller.dispatch(action: "turn:1")
                try await self.settle(web)
            }
            try await self.awaitState(controller) { _ in carried().count == 2 }
            let moved = try await word("iki30x", in: web)
            let now = try XCTUnwrap(moved)
            for stroke in carried() { XCTAssertEqual(left(stroke), now.x, accuracy: 0.1) }

            // The eraser takes a carried stroke from the sheet it is saved on, and undo gives it back.
            controller.dispatch(action: "eraseInkCarried:page:and1")
            XCTAssertEqual(carried().count, 1)
            XCTAssertNil(try saved()[sheet])
            controller.dispatch(action: "undo:page")
            XCTAssertEqual(carried().count, 2)
            XCTAssertEqual(try saved()[sheet]?.first?["a"] as? String, anchor)

            // What a sync takes away or brings is seen at once.
            try db.saveReaderAttachment(bookId: key, kind: "ink", slot: sheet, payload: nil)
            bridge.refreshCatalog()
            try await self.awaitState(controller) { _ in carried().count == 1 }
        }
    }

    /// Android reads an FB2 book as an EPUB it makes from it, and names the files its own way: a place
    /// kept there is found by its words, and one kept here names the words it lies on.
    func testAPlaceKeptOnAndroidInAnFb2BookIsFoundByItsWords() async throws {
        let sections = (1...12).map { part in
            "<section><title><p>Kısım \(part)</p></title>" + (1...20).map { "<p>Kısım \(part), satır \($0): deniz fenere vuruyordu.</p>" }.joined() + "</section>"
        }.joined()
        let url = try XCTUnwrap(tempRoot).appending(path: "fener.fb2")
        try """
        <?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
        <description><title-info><book-title>Fener</book-title><lang>tr</lang></title-info></description><body>\(sections)</body></FictionBook>
        """.write(to: url, atomically: true, encoding: .utf8)
        let book = try await store.importBook(from: url)
        guard case let .flow(flow) = try BookDocumentLoader.open(url: try XCTUnwrap(store.bookFile(book)), format: .fb2) else { return XCTFail("no flow") }
        let ninth = try XCTUnwrap(flow.chapters.firstIndex { $0.plainText.contains("Kısım 9,") }) + 1
        var kept = BookLocator(file: "text/part0011.xhtml", share: 0.2, number: 4, bookShare: 0.7)
        (kept.before, kept.words) = ("Kısım 9, satır 4: ", "deniz fenere vuruyordu")
        let place = try XCTUnwrap(flow.place(of: BookLocator(kept.json)))
        XCTAssertEqual(place.page, ninth)
        XCTAssertEqual(place.at, 0.18, accuracy: 0.06)
        XCTAssertEqual(flow.own(kept)?.file, flow.chapters[ninth - 1].path)
        XCTAssertEqual(flow.own(kept)?.words, kept.words)
        let half = try XCTUnwrap(flow.place(of: BookLocator(file: "text/part0002.xhtml", share: 0, number: 2, bookShare: 0.5)))
        XCTAssertEqual(try XCTUnwrap(flow.positions).share(page: half.page, through: half.at), 0.5, accuracy: 0.03)

        // A mark made on the tablet is on its words here.
        let db = try store.database()
        let mark: [String: Any] = ["v": 1, "page": 4, "text": kept.words, "locator": kept.json, "style": "highlight", "createdAt": 5]
        try db.saveReaderAttachment(bookId: book.id, kind: "annotation", slot: "m1",
                                    payload: String(decoding: JSONSerialization.data(withJSONObject: mark), as: UTF8.self))
        let bridge = try await openKept("Fener")
        try await inWindow(bridge) { web in
            bridge.controller.dispatch(action: "annotationGo:m1")
            try await self.awaitState(bridge.controller) { Int($0.i(path: "r.page", default: 0)) == ninth }
            let shown = try await self.awaitScript(web, "return String((window.__fumihaMarkRanges || []).length)")
            XCTAssertEqual(shown, "1")
        }
    }

    /// A Japanese book can be read in vertical lines or in rows, whatever it says of itself.
    func testAJapaneseBookIsLaidOutTheWayTheReaderChooses() async throws {
        let text = (1...60).map { "<p><ruby>灯台<rt>とうだい</rt></ruby>の\($0)番目の行です。海は静かでした。</p>" }.joined()
        let url = try epub(progression: "rtl", language: "ja", css: "html { writing-mode: vertical-rl; }", chapters: [text, text])
        let bridge = try await open(url)
        let controller = bridge.controller
        func mode(_ web: FlowWebReaderView) async throws -> String {
            try await self.awaitScript(web, "return getComputedStyle(document.body).writingMode")
        }
        XCTAssertTrue(controller.currentState().b(path: "r.flowChoice", default: false))
        try await inWindow(bridge) { web in
            let first = try await mode(web)
            XCTAssertEqual(first, "vertical-rl")
            XCTAssertTrue(controller.currentState().rightToLeft)
            controller.dispatch(action: "set:r.flow:horizontal")
            XCTAssertFalse(controller.currentState().rightToLeft)
            for _ in 0..<80 where try await mode(web) != "horizontal-tb" { try await Task.sleep(for: .milliseconds(50)) }
            let rows = try await mode(web)
            XCTAssertEqual(rows, "horizontal-tb")
            controller.dispatch(action: "set:r.a.noruby:true")
            try await self.settle(web)
            let ruby = try await self.awaitScript(web, "return getComputedStyle(document.querySelector('rt')).display")
            XCTAssertEqual(ruby, "none")
        }
        let again = try await openKept("Deneme ja")
        XCTAssertEqual(again.controller.currentState().s(path: "r.flow", default: ""), "horizontal")
        XCTAssertFalse(again.controller.currentState().rightToLeft)
    }

    /// Books put in a watched folder come with the next scan; one removed from the library does not come back.
    func testAWatchedFolderBringsWhatIsPutInItLater() async throws {
        let folder = try XCTUnwrap(tempRoot).appending(path: "Kitaplar", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try "Birinci kitap.".write(to: folder.appending(path: "bir.txt"), atomically: true, encoding: .utf8)
        let first = try await store.importFolder(folder)
        XCTAssertEqual(first, 1)
        XCTAssertEqual(store.folders.map(\.name), ["Kitaplar"])
        let none = await store.scanFolders()
        XCTAssertEqual(none, 0)
        let before = try await store.books()
        try store.remove(XCTUnwrap(before.first))
        try "İkinci kitap.".write(to: folder.appending(path: "iki.txt"), atomically: true, encoding: .utf8)
        let added = await store.scanFolders()
        XCTAssertEqual(added, 1)
        let books = try await store.books()
        XCTAssertEqual(books.count, 1)
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        _ = try await awaitBook(XCTUnwrap(books.first).title, in: bridge.controller)
        XCTAssertEqual(bridge.controller.currentState().catalog?.sources.map(\.bookCount), [1])
        bridge.controller.dispatch(action: "catalog:removeSource:\(try XCTUnwrap(store.folders.first).id)")
        XCTAssertTrue(store.folders.isEmpty)
        // Chosen again, it brings back what was removed.
        let back = try await store.importFolder(folder)
        XCTAssertEqual(back, 2)
    }

    /// A page scanned as two is shown a half at a time, from the side the reader picks, and the pages
    /// of one book can be turned from the right.
    func testAPdfScannedAsTwoPagesIsSplitAndTurnedTheWayChosen() throws {
        func page(_ size: CGSize) throws -> PDFPage {
            let data = UIGraphicsPDFRenderer(bounds: CGRect(origin: .zero, size: size)).pdfData { $0.beginPage() }
            return try XCTUnwrap(PDFDocument(data: data)?.page(at: 0))
        }
        let wide = try page(CGSize(width: 800, height: 500)), single = try page(CGSize(width: 400, height: 600))
        func options(_ fields: [String: Any]) -> PdfRenderOptions {
            PdfRenderOptions(state: FumihaIosRootKt.updateFieldsInState(state: FumihaIosRootKt.initialIosState(), updates: fields))
        }
        func halves(_ page: PDFPage, _ fields: [String: Any]) -> [CGFloat] {
            PdfPageRenderer.regionRects(for: page, pageNumber: 1, options: options(["r.pdf.layout": "split"].merging(fields) { $1 })).map(\.minX)
        }
        XCTAssertEqual(halves(wide, [:]), [0, 0.5])
        XCTAssertEqual(halves(wide, ["r.pdf.splitRtl": true]), [0.5, 0])
        XCTAssertEqual(halves(single, [:]), [0])
        XCTAssertEqual(options(["r.rtl": true]).direction, "rtl")
        XCTAssertEqual(options([:]).direction, "ltr")
    }

    /// What a notebook quotes from a book is listed with the book's notes, under the chapter it is from.
    func testANotebooksQuotesAreListedWithTheBooksNotes() async throws {
        func chapter(_ name: String) -> String { (1...40).map { "<p>\(name) \($0). satır.</p>" }.joined() }
        let url = try epub(language: "tr", chapters: [chapter("Bir"), chapter("İki"), chapter("Üç")])
        _ = try await open(url)
        let db = try store.database()
        let key = try XCTUnwrap(try db.books().first).id
        let place = try XCTUnwrap(try flow(url).locator(page: 3, at: 0.4))
        try db.saveStudyNotebook(CatalogStudyNotebook(id: "nb", title: "Fener", template: "dot", bookId: nil, updatedAt: 5, cover: "", deletedAt: 0))
        let page: [String: Any] = ["items": [
            ["id": "q1", "kind": "quote", "x": 10, "y": 10, "w": 300, "text": "Üç 16. satır.", "bookKey": key, "bookTitle": "Deneme",
             "page": 9, "location": place.citation(text: "Üç 16. satır.")],
            ["id": "t1", "kind": "text", "x": 10, "y": 90, "w": 300, "text": "kendi notum"],
        ], "strokes": [Any]()]
        try db.saveStudyPages(notebookId: "nb", pages: [(1, String(decoding: JSONSerialization.data(withJSONObject: page), as: UTF8.self))], updatedAt: 6)
        let bridge = try await openKept("Deneme tr")
        let quotes = bridge.controller.currentState().list(path: "r.bookScrapQuotes").compactMap { $0 as? [String: Any] }
        XCTAssertEqual(quotes.count, 1)
        XCTAssertEqual(quotes.first?["text"] as? String, "Üç 16. satır.")
        XCTAssertEqual(quotes.first?["noteTitle"] as? String, "Fener")
        XCTAssertEqual((quotes.first?["page"] as? NSNumber)?.intValue, 3)
    }

    func testPlacesKeptByChapterTakeTheSharedForm() async throws {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi."
        func chapter(_ name: String) -> String { (1...80).map { "<p>\(name) \($0). \(line)</p>" }.joined() }
        let url = try epub(language: "tr", chapters: [chapter("Bir"), chapter("İki"), chapter("Üç")])
        let title = try await store.importBook(from: url).title
        let db = try store.database()
        let key = try XCTUnwrap(try db.books().first).id
        try db.saveReadingPosition(bookId: key, location: "pdf2:2:page:fit:100:0:0:0", progress: 40)
        for slot in [2, 3] {
            try db.saveReaderAttachment(bookId: key, kind: "bookmark", slot: "\(slot)", payload: "pdf2:\(slot):page:fit:100:0:0:0")
        }
        try db.saveReaderAttachment(bookId: key, kind: "annotation", slot: "m1",
                                    payload: #"{"v":1,"page":3,"text":"Üç 40. Sabahın","style":"highlight","hlc":0,"flowOffset":3300,"note":"not"}"#)
        let bridge = try await openKept(title)
        XCTAssertEqual(bridge.controller.currentState().i(path: "r.page", default: 0), 2)
        XCTAssertEqual(bridge.controller.currentState().ints(path: "r.bms").map(\.intValue),
                       try flow(url).positions.map { [$0.starts[1], $0.starts[2]] })
        XCTAssertEqual(BookLocator(try db.readingPosition(bookId: key))?.file, "OEBPS/c1.xhtml")
        let marks = try db.readerAttachments(bookId: key, kind: "bookmark")
        XCTAssertEqual(Set(marks.values.compactMap { BookLocator($0)?.file }), ["OEBPS/c1.xhtml", "OEBPS/c2.xhtml"])
        for (slot, raw) in marks { XCTAssertEqual(BookLocator(raw)?.number, Int(slot)) }
        var row = try XCTUnwrap(try db.annotations(bookId: key).first)
        for _ in 0..<60 where row.locator == nil {
            try await Task.sleep(for: .milliseconds(50))
            row = try XCTUnwrap(try db.annotations(bookId: key).first)
        }
        let place = try XCTUnwrap(row.locator)
        XCTAssertEqual(place.file, "OEBPS/c2.xhtml")
        XCTAssertEqual(place.words, "Üç 40. Sabahın")
        XCTAssertTrue(place.after.hasPrefix(" ilk vapuru"), place.after)
        XCTAssertEqual(place.share, 0.49, accuracy: 0.03)
        XCTAssertEqual(Int(row.page), place.number)
        XCTAssertEqual(row.note, "not")
    }

    // MARK: - What the reader keeps between runs

    func testTheTabsAndTheEraserComeBackWithTheNextRun() async throws {
        let body = "<p>" + Array(repeating: "Vapur geldi.", count: 60).joined(separator: " ") + "</p>"
        let first = try await open(epub(language: "tr", chapters: [body, body]))
        let second = try await store.importBook(from: epub(language: "en", chapters: [body])).title
        first.refreshCatalog()
        let id = try await awaitBook(second, in: first.controller)
        first.controller.dispatch(action: "open:\(id)")
        XCTAssertEqual(first.controller.currentState().ints(path: "r.tabs").count, 2)
        first.controller.dispatch(action: "set:r.pen.erase:partial")
        first.persistPreferences()

        let again = FumihaIosBridge(store: store, defaults: prefs)
        _ = try await awaitBook(second, in: again.controller)
        try await awaitState(again.controller) { $0.ints(path: "r.tabs").count == 2 }
        let state = again.controller.currentState()
        let titles = state.ints(path: "r.tabs").compactMap { tab in state.books.first { $0.id == tab.int32Value }?.t }
        XCTAssertEqual(titles, ["Deneme tr", "Deneme en"])
        XCTAssertEqual(state.s(path: "r.pen.erase", default: ""), "partial")
        // A tab closed stays closed.
        let kept = try XCTUnwrap(state.ints(path: "r.tabs").first)
        again.controller.dispatch(action: "open:\(kept.int32Value)")
        again.controller.dispatch(action: "tabclose:\(kept.int32Value)")
        let third = FumihaIosBridge(store: store, defaults: prefs)
        _ = try await awaitBook(second, in: third.controller)
        try await awaitState(third.controller) { $0.ints(path: "r.tabs").count == 1 }
    }

    func testAnEpubSaysHowLongItStillTakes() async throws {
        let line = "Sabahın ilk vapuru iskeleden ayrıldı, martılar bir süre peşinden geldi."
        let body = (1...80).map { "<p>\($0). \(line)</p>" }.joined()
        let bridge = try await open(epub(language: "tr", chapters: [body, body, body]))
        let state = bridge.controller.currentState()
        // Nothing of it has been read: every position takes the usual time, and that is said to be a guess.
        XCTAssertEqual((state.value(path: "r.paceMs") as? NSNumber)?.int64Value,
                       Int64(state.shownPages) * ReadingPaceKt.POSITION_READING_MILLIS)
        XCTAssertTrue(state.b(path: "r.paceGuess", default: false))
        let book = try XCTUnwrap(state.minutesLeftInBook(page: state.shownPage)?.intValue)
        let chapter = try XCTUnwrap(state.minutesLeftInChapter(page: state.shownPage)?.intValue)
        XCTAssertGreaterThan(chapter, 0)
        XCTAssertGreaterThan(book, chapter * 2)
    }

    func testAPartIsReadOnceItHasStayedOnTheScreen() {
        var seen = ReadingCoverage(data: Data())
        XCTAssertFalse(seen.show(3, now: 10))
        XCTAssertFalse(seen.show(4, now: 11))
        XCTAssertTrue(seen.show(900, now: 14))
        XCTAssertFalse(seen.rest(now: 15))
        XCTAssertTrue(seen.rest(now: 16))
        XCTAssertFalse(seen.rest(now: 30))
        XCTAssertEqual(seen.visited, [4, 900])
        XCTAssertEqual(ReadingCoverage(data: seen.data).visited, [4, 900])
        XCTAssertEqual(ReadingCoverage(data: Data()).data, Data([0]))
    }

    func testASearchInAPdfLightsTheWordsItFound() async throws {
        let url = tempRoot.appending(path: "arama.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 400, height: 600)).writePDF(to: url) { context in
            for text in ["Birinci sayfada deniz var.", "Ikinci sayfada bir fener yandi.", "Son sayfa."] {
                context.beginPage()
                (text as NSString).draw(at: CGPoint(x: 40, y: 80), withAttributes: [.font: UIFont.systemFont(ofSize: 18)])
            }
        }
        let bridge = try await openKept(store.importBook(from: url).title)
        let controller = bridge.controller
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: ["r.find": "fener"]))
        controller.dispatch(action: "searchBook")
        try await awaitState(controller) { $0.s(path: "r.search.status", default: "") == "ready" }
        XCTAssertNil(bridge.litTarget)
        controller.dispatch(action: "searchHit:2")
        XCTAssertEqual(controller.currentState().i(path: "r.page", default: 0), 2)
        let lit = try XCTUnwrap(bridge.litTarget)
        XCTAssertEqual(lit.page, 2)
        XCTAssertEqual(lit.text, "fener")
        XCTAssertFalse(lit.bounds.isEmpty)
        // It goes with the page.
        controller.dispatch(action: "turn:1")
        XCTAssertNil(bridge.litTarget)
    }

    // MARK: - The sleep timer

    func testTheScreenIsLetGoOnceTheReaderHasLainUntouched() {
        var now = 1_000.0, reading = false
        var screen: [Bool] = []
        let timer = ReadingSleepTimer(clock: { now }, keepScreenOn: { screen.append($0) })
        timer.busy = { reading }
        timer.follow(awake: true, minutes: 15)
        XCTAssertEqual(screen, [true])
        now += 14 * 60
        XCTAssertEqual(try XCTUnwrap(timer.look()), 60, accuracy: 0.01)
        // Every action asks for the same again; that is not what counts as a touch.
        timer.follow(awake: true, minutes: 15)
        now += 59
        XCTAssertNotNil(timer.look())
        // A touch or a page turn starts it over.
        timer.activity()
        now += 14 * 60
        XCTAssertNotNil(timer.look())
        now += 61
        XCTAssertNil(timer.look())
        XCTAssertEqual(screen, [true, false])
        XCTAssertTrue(timer.letGo)
        // Taken up again, by a touch or by unlocking the device, the screen stays on for as long again.
        timer.activity()
        XCTAssertEqual(screen, [true, false, true])
        XCTAssertNotNil(timer.look())
        // While the book is read aloud nothing is let go, and the time runs from its end.
        reading = true
        now += 3_600
        XCTAssertNotNil(timer.look())
        reading = false
        now += 14 * 60
        XCTAssertNotNil(timer.look())
        // Off, it never lets go; out of the book, the screen is the system's.
        timer.follow(awake: true, minutes: 0)
        now += 100_000
        XCTAssertNil(timer.look())
        XCTAssertEqual(screen.last, true)
        timer.follow(awake: false, minutes: 15)
        XCTAssertEqual(screen.last, false)
    }

    func testTheReadersSleepTimerFollowsItsSetting() async throws {
        let bridge = try await open(epub(chapters: ["<p>a</p>"]))
        defer {
            bridge.controller.dispatch(action: "libDirect")
            withExtendedLifetime(bridge) {}
        }
        XCTAssertEqual(bridge.controller.currentState().i(path: "opt.sleep", default: 0), 30)
        XCTAssertTrue(UIApplication.shared.isIdleTimerDisabled)
        bridge.controller.dispatch(action: "set:opt.awake:false")
        bridge.persistPreferences()
        XCTAssertFalse(UIApplication.shared.isIdleTimerDisabled)
    }

    // MARK: - Helpers

    /// Runs the reader itself in a window, as the app does, and hands over the page it shows.
    private func inWindow(_ bridge: FumihaIosBridge, _ check: @MainActor (FlowWebReaderView) async throws -> Void) async throws {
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
        for _ in 0..<1200 where !reported || view.webView.isLoading { try await Task.sleep(for: .milliseconds(25)) }
        XCTAssertTrue(reported, "the chapter was not laid out")
        // The fallback layout is the last one a chapter makes on its own.
        try await Task.sleep(for: .milliseconds(500))
    }

    private func open(_ url: URL) async throws -> FumihaIosBridge {
        try await openKept(store.importBook(from: url).title)
    }

    /// Opens a book that is on the shelf already, with whatever has been kept of it.
    private func openKept(_ title: String) async throws -> FumihaIosBridge {
        let bridge = FumihaIosBridge(store: store, defaults: prefs)
        let id = try await awaitBook(title, in: bridge.controller)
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

/// The turn of the page an app starts with.
final class FirstPageTurnTests: XCTestCase {
    func testThePageCurlsOnAPhoneThatIsNewToTheApp() {
        XCTAssertEqual(PageTurnStyle.first(settings: [:], phone: true), "curl")
        XCTAssertEqual(PageTurnStyle.first(settings: ["r.f.size": 19.0], phone: true), "none")
        XCTAssertEqual(PageTurnStyle.first(settings: [:], phone: false), "none")
    }

    @MainActor
    func testTheFirstTurnIsWrittenDownOnce() throws {
        let suite = "first-turn-\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        let root = FileManager.default.temporaryDirectory.appending(path: suite, directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        defer {
            defaults.removePersistentDomain(forName: suite)
            try? FileManager.default.removeItem(at: root)
        }
        defaults.set(["r.f.size": 21.0], forKey: "fumiha.ui.prefs.v1")
        _ = FumihaIosBridge(store: BookStore(root: root), defaults: defaults)
        let kept = try XCTUnwrap(defaults.dictionary(forKey: "fumiha.ui.prefs.v1"))
        XCTAssertEqual(kept["r.turnAnim"] as? String, "none")
        XCTAssertEqual(kept["r.f.size"] as? Double, 21)
    }
}

/// How a finger that pulls the page over is told from the page's other touches.
final class PagePullTests: XCTestCase {
    private func way(_ x: CGFloat, _ y: CGFloat, after time: TimeInterval = 0.1) -> PagePull.Way {
        PagePull.way(from: CGPoint(x: 200, y: 300), to: CGPoint(x: 200 + x, y: 300 + y), after: time)
    }

    func testAFingerPullsThePageOnceItHasSetOutSideways() {
        XCTAssertEqual(way(4, 2), .undecided)
        XCTAssertEqual(way(-12, 3), .pull)
        XCTAssertEqual(way(12, -3), .pull)
    }

    func testADragUpOrDownAndALongPressLeaveThePageAlone() {
        XCTAssertEqual(way(5, 14), .other)
        XCTAssertEqual(way(-12, 3, after: 0.6), .other)
        XCTAssertEqual(way(2, 0, after: 2), .undecided)
    }
}

/// Where a finger that picks words turns the page, and how often.
final class SelectionEdgeTests: XCTestCase {
    private let size = CGSize(width: 390, height: 700)

    func testTheEdgesAPageIsTurnedAt() {
        func edge(_ x: CGFloat, _ y: CGFloat, fromRight: Bool = false) -> Int? {
            EdgeDwell.edge(at: CGPoint(x: x, y: y), in: size, fromRight: fromRight)
        }
        XCTAssertEqual(edge(200, 690), 1)
        XCTAssertEqual(edge(200, 10), -1)
        XCTAssertNil(edge(200, 350))
        // A line's first word lies beside the edge the page goes back at: only the upper half counts.
        XCTAssertNil(edge(8, 500))
        XCTAssertEqual(edge(8, 200), -1)
        XCTAssertEqual(edge(385, 500), 1)
        XCTAssertNil(edge(385, 200))
        // A book read from the right goes on at its left side.
        XCTAssertEqual(edge(8, 500, fromRight: true), 1)
        XCTAssertEqual(edge(385, 200, fromRight: true), -1)
        XCTAssertNil(EdgeDwell.edge(at: .zero, in: .zero, fromRight: false))
    }

    @MainActor
    func testAFingerRestingAtAnEdgeTurnsOnePageOnly() async throws {
        let dwell = EdgeDwell()
        var turns: [Int] = []
        dwell.onTurn = { turns.append($0) }
        dwell.moved(to: 1)
        try await Task.sleep(for: .milliseconds(500))
        dwell.moved(to: nil)
        try await Task.sleep(for: .milliseconds(700))
        XCTAssertEqual(turns, [], "passing the edge turned the page")
        dwell.moved(to: 1)
        for _ in 0..<5 {
            try await Task.sleep(for: .milliseconds(450))
            dwell.moved(to: 1)
        }
        XCTAssertEqual(turns, [1])
        dwell.moved(to: nil)
        dwell.moved(to: 1)
        try await Task.sleep(for: .milliseconds(1_200))
        XCTAssertEqual(turns, [1, 1])
    }
}
