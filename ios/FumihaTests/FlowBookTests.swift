import FumihaKit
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

    // MARK: - Helpers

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
                      style: FlowTypographyStyle = .default) async throws {
        var reported = false
        let kept = view.onPages
        view.onPages = { index, count in reported = true; kept?(index, count) }
        view.layoutIfNeeded()
        view.load(book: book, chapterIndex: chapter, cacheKey: UUID().uuidString, style: style)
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
