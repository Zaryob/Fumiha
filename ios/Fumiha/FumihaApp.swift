import SwiftUI

@main
struct FumihaApp: App {
    @UIApplicationDelegateAdaptor(ScreenTurn.self) private var screenTurn
    @StateObject private var bridge = makeBridge()

    @MainActor private static func makeBridge() -> FumihaIosBridge {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-readerUITest") {
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaReaderUITests")!
            prefs.removePersistentDomain(forName: "FumihaReaderUITests")
            let widthTurns = ProcessInfo.processInfo.arguments.contains("-widthTurns")
            let plainTurns = widthTurns || ProcessInfo.processInfo.arguments.contains("-plainTurns")
            let turnTest = plainTurns || ProcessInfo.processInfo.arguments.contains("-croppedTurns")
            let quickTest = ProcessInfo.processInfo.arguments.contains("-quickCrop")
            if turnTest {
                let dock = ProcessInfo.processInfo.arguments.contains("-bottomPen") ? "bottom" : "side"
                prefs.set(["r.menuHint": false, "r.turnAnim": "curl", "r.pdf.layout": plainTurns ? "page" : "crop",
                           "r.pdf.zoom": widthTurns ? "width" : "fit", "r.pen.dock": dock, "r.fab.x": 0.0,
                           "r.quick": quickTest, "r.qbStyle": "h", "r.qb": ["pen", "eraser", "touchx", "menu", "toc", "notebook", "bm"]],
                          forKey: "fumiha.ui.prefs.v1")
            }
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                let file = root.appending(path: "Reader.pdf")
                try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: widthTurns ? 850 : 550)).writePDF(to: file) { ctx in
                    if turnTest {
                        for number in 1...8 {
                            ctx.beginPage()
                            let y = number.isMultiple(of: 2) ? 110 : 42
                            ("PAGE \(number)" as NSString).draw(at: CGPoint(x: 20, y: y),
                                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 25)])
                            for line in 1...(quickTest ? 11 + number % 3 : 14) {
                                ("Reading page \(number)    The morning ferry" as NSString)
                                    .draw(at: CGPoint(x: 20, y: y + 26 + line * 20),
                                          withAttributes: [.font: UIFont.systemFont(ofSize: 14)])
                            }
                        }
                        return
                    }
                    ctx.beginPage()
                    ("Ada yolunda" as NSString).draw(at: CGPoint(x: 24, y: 56),
                        withAttributes: [.font: UIFont.boldSystemFont(ofSize: 24)])
                    ("Sabahın ilk vapuru iskeleden ayrıldı.\nMartılar bir süre peşinden geldi." as NSString)
                        .draw(in: CGRect(x: 24, y: 115, width: 272, height: 250),
                              withAttributes: [.font: UIFont.systemFont(ofSize: 15)])
                }
                _ = try await store.importPDF(from: file)
                bridge.refreshCatalog()
                for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
                    try await Task.sleep(for: .milliseconds(30))
                }
                if let book = bridge.controller.currentState().books.first {
                    bridge.controller.dispatch(action: "open:\(book.id)")
                }
            }
            return bridge
        }
        if ProcessInfo.processInfo.arguments.contains("-readerUITestFixture"),
           let path = ProcessInfo.processInfo.environment["FUMIHA_FIXTURE_EPUB"] {
            // A real EPUB from the test fixtures, copied into the simulator's container by the test
            // host: the reader opens it as any imported book, not as a generated stand-in.
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaReaderUITests")!
            prefs.removePersistentDomain(forName: "FumihaReaderUITests")
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                guard FileManager.default.fileExists(atPath: path) else { return }
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                _ = try await store.importBook(from: URL(fileURLWithPath: path))
                bridge.refreshCatalog()
                for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
                    try await Task.sleep(for: .milliseconds(30))
                }
                if let book = bridge.controller.currentState().books.first {
                    bridge.controller.dispatch(action: "open:\(book.id)")
                }
            }
            return bridge
        }
        if ProcessInfo.processInfo.arguments.contains("-readerUITestFlow") {
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaReaderUITests")!
            prefs.removePersistentDomain(forName: "FumihaReaderUITests")
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                let file = root.appending(path: "Flow.epub")
                try Self.writeSampleEPUB(to: file)
                _ = try await store.importBook(from: file)
                bridge.refreshCatalog()
                for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
                    try await Task.sleep(for: .milliseconds(30))
                }
                if let book = bridge.controller.currentState().books.first {
                    bridge.controller.dispatch(action: "open:\(book.id)")
                    // The two-page test asks for two columns after the book is open, as the
                    // reader's setting does; the layout warning has no ink to guard here.
                    if ProcessInfo.processInfo.arguments.contains("-readerTwoPageSpread") {
                        bridge.controller.dispatch(action: "set:r.a.cols:2")
                    }
                }
            }
            return bridge
        }
        if ProcessInfo.processInfo.arguments.contains("-notebookWindowShot")
            || ProcessInfo.processInfo.arguments.contains("-notebookWindowUITest")
            || ProcessInfo.processInfo.arguments.contains("-f297BookShot")
            || ProcessInfo.processInfo.arguments.contains("-f297LibraryShot")
            || ProcessInfo.processInfo.arguments.contains("-f297AskedShot") {
            let args = ProcessInfo.processInfo.arguments
            let uiTest = args.contains("-notebookWindowUITest")
            let fromLibrary = args.contains("-f297LibraryShot") || args.contains("-f297AskedShot")
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaNotebookWindowShots")!
            prefs.removePersistentDomain(forName: "FumihaNotebookWindowShots")
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                let file = root.appending(path: "Reader.pdf")
                try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 550)).writePDF(to: file) { ctx in
                    ctx.beginPage()
                    ("Ada yolunda" as NSString).draw(at: CGPoint(x: 24, y: 56),
                        withAttributes: [.font: UIFont.boldSystemFont(ofSize: 24)])
                    ("Sabahın ilk vapuru iskeleden ayrıldı.\nMartılar bir süre peşinden geldi." as NSString)
                        .draw(in: CGRect(x: 24, y: 115, width: 272, height: 250),
                              withAttributes: [.font: UIFont.systemFont(ofSize: 15)])
                }
                _ = try await store.importPDF(from: file)
                bridge.refreshCatalog()
                for _ in 0..<100 where bridge.controller.currentState().books.isEmpty {
                    try await Task.sleep(for: .milliseconds(30))
                }
                if let book = bridge.controller.currentState().books.first {
                    bridge.controller.dispatch(action: "open:\(book.id)")
                    let notebookId: String
                    if fromLibrary {
                        // Opened from the library: the notebook list first, then the notebook.
                        notebookId = bridge.makeNotebookUITestFixture()
                        bridge.controller.dispatch(action: "notesIndex")
                        try await Task.sleep(for: .milliseconds(500))
                        bridge.controller.dispatch(action: "noteOpen:\(notebookId)")
                    } else {
                        // Opened from the book: its notebook, side by side with the page.
                        notebookId = ""
                        bridge.controller.dispatch(action: "split:text")
                    }
                    // The window is the real one: the same request the More menu sends.
                    try await Task.sleep(for: .milliseconds(900))
                    bridge.openNotebookWindowForUITest()
                    guard !uiTest else {
                        // A device brings the new window forward by itself; the simulator test host
                        // needs the same activation asked for, or the app falls to the home screen.
                        try await Task.sleep(for: .seconds(1))
                        (NotebookWindowCoordinator.shared.liveSessions().first as? NotebookWindowBridge)?.bringToFront()
                        return
                    }
                    if !fromLibrary, !args.contains("-f297BookShot") {
                        try await Task.sleep(for: .milliseconds(1_500))
                        NotebookWindowCoordinator.shared.drawInShotWindows()
                        try await Task.sleep(for: .milliseconds(2_000))
                        NotebookWindowCoordinator.shared.drawInShotWindows()
                    }
                    // Long enough to photograph the notebook window, then the main one.
                    try await Task.sleep(for: .milliseconds(1_500))
                    bridge.activateMainSceneForUITest()
                    if args.contains("-f297AskedShot") {
                        // Asking for the same notebook in this window again: the plain line.
                        try await Task.sleep(for: .milliseconds(1_200))
                        bridge.controller.dispatch(action: "noteOpen:\(notebookId)")
                    }
                }
            }
            return bridge
        }
        if ProcessInfo.processInfo.arguments.contains("-notebookChooserShot") {
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaNotebookWindowShots")!
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                _ = try await store.importPDF(from: try Self.makeShotPDF(at: root))
                bridge.refreshCatalog()
                _ = bridge.makeNotebookUITestFixture()
                try await Task.sleep(for: .milliseconds(600))
                if let book = bridge.controller.currentState().books.first {
                    bridge.controller.dispatch(action: "open:\(book.id)")
                }
                try await Task.sleep(for: .milliseconds(600))
                bridge.openEmptyNotebookWindowForUITest()
            }
            return bridge
        }
        if ProcessInfo.processInfo.arguments.contains("-notebookUITest") {
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaNotebookUITests")!
            prefs.removePersistentDomain(forName: "FumihaNotebookUITests")
            let bridge = FumihaIosBridge(store: store, defaults: prefs)
            Task { @MainActor in
                try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                let notebookId = bridge.makeNotebookUITestFixture()
                bridge.refreshCatalog()
                bridge.controller.dispatch(action: "noteOpen:\(notebookId)")
            }
            return bridge
        }
        #endif
        return FumihaIosBridge(enableWatchRemote: true)
    }

    #if DEBUG
    /// A short book for the multi-window screenshots.
    @MainActor private static func makeShotPDF(at root: URL) throws -> URL {
        let file = root.appending(path: "Reader.pdf")
        try UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 320, height: 550)).writePDF(to: file) { ctx in
            ctx.beginPage()
            ("Ada yolunda" as NSString).draw(at: CGPoint(x: 24, y: 56),
                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 24)])
            ("Sabahın ilk vapuru iskeleden ayrıldı.\nMartılar bir süre peşinden geldi." as NSString)
                .draw(in: CGRect(x: 24, y: 115, width: 272, height: 250),
                      withAttributes: [.font: UIFont.systemFont(ofSize: 15)])
        }
        return file
    }

    /// A flowing book for the gesture tests, laid out over several screens.
    @MainActor private static func writeSampleEPUB(to url: URL) throws {
        let container = """
        <?xml version="1.0" encoding="UTF-8"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
        </container>
        """
        let opf = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Flowing Sample</dc:title><dc:creator>Fumiha</dc:creator><dc:language>en</dc:language>
          </metadata>
          <manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
            <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/></manifest>
          <spine toc="ncx"><itemref idref="ch1"/></spine>
        </package>
        """
        let ncx = """
        <?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>
          <navPoint id="p1" playOrder="1"><navLabel><text>Chapter 1</text></navLabel><content src="ch1.xhtml"/></navPoint>
        </navMap></ncx>
        """
        let sentences = [
            "The morning ferry left the pier while the gulls followed it across the water.",
            "A small notebook waited on the bench beside the folded newspaper while the harbor slowly filled with light.",
            "The town woke slowly, one window at a time, and the harbor bells answered.",
            "She read the same line twice and then wrote a single word in the margin.",
        ]
        // Enough for several screens, and several spreads when two pages lie across.
        let paragraphs = (0..<160)
            .map { "<p>\(sentences[$0 % sentences.count])</p>" }
            .joined()
        // The XHTML namespace is what makes WebKit treat the chapter as a page, not as a
        // nameless XML document whose body the reader's script cannot find.
        let chapter = """
        <?xml version="1.0" encoding="utf-8"?>
        <!DOCTYPE html>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter 1</title></head>
        <body><h2>Chapter 1</h2>\(paragraphs)</body></html>
        """
        let entries: [(name: String, data: Data)] = [
            ("mimetype", Data("application/epub+zip".utf8)),
            ("META-INF/container.xml", Data(container.utf8)),
            ("OEBPS/content.opf", Data(opf.utf8)),
            ("OEBPS/toc.ncx", Data(ncx.utf8)),
            ("OEBPS/ch1.xhtml", Data(chapter.utf8)),
        ]
        try ZipArchive.createStoredArchive(entries: entries).write(to: url)
    }
    #endif

    var body: some Scene {
        // The first scene is the main one; every later scene is a notebook window that shows one
        // notebook and nothing else. Which is which is decided in SceneRoleRegistry, per scene.
        WindowGroup {
            FumihaSceneRoot(bridge: bridge)
                .ignoresSafeArea()
        }
    }
}

/// Holds the screen upright or on its side while a book of fixed pages asks for it.
final class ScreenTurn: NSObject, UIApplicationDelegate {
    private static var held = "system"

    private static var allowed: UIInterfaceOrientationMask {
        switch held {
        case "portrait": .portrait
        case "landscape": .landscape
        default: UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown
        }
    }

    static func hold(_ direction: String) {
        let wanted = ["portrait", "landscape"].contains(direction) ? direction : "system"
        let changed = wanted != held
        held = wanted
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes where scene.activationState != .unattached {
            // A turn the system put off, or took back while another app was in front, is asked for again.
            let astray = wanted == "portrait" && scene.interfaceOrientation.isLandscape
                || wanted == "landscape" && scene.interfaceOrientation.isPortrait
            guard changed || astray else { continue }
            for window in scene.windows { window.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations() }
            if wanted != "system" { scene.requestGeometryUpdate(.iOS(interfaceOrientations: allowed)) }
        }
    }

    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        Self.allowed
    }
}

struct FumihaComposeView: UIViewControllerRepresentable {
    let bridge: FumihaIosBridge

    func makeUIViewController(context: Context) -> UIViewController {
        let controller = bridge.makeViewController()
        // The app is drawn light whatever the scene is asked for; see `lightStatusText`.
        controller.overrideUserInterfaceStyle = .light
        return controller
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
