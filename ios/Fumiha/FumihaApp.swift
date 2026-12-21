import SwiftUI

@main
struct FumihaApp: App {
    @StateObject private var bridge = makeBridge()

    @MainActor private static func makeBridge() -> FumihaIosBridge {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-readerUITest") {
            let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            let store = BookStore(root: root.appending(path: "Books"))
            let prefs = UserDefaults(suiteName: "FumihaReaderUITests")!
            prefs.removePersistentDomain(forName: "FumihaReaderUITests")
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
        WindowGroup {
            FumihaComposeView(bridge: bridge)
                .background { DeviceTranslationHost(translator: bridge.translator) }
                .onOpenURL { url in bridge.handleIncomingURL(url) }
                .ignoresSafeArea()
                .preferredColorScheme(.light)
        }
    }
}

private struct FumihaComposeView: UIViewControllerRepresentable {
    let bridge: FumihaIosBridge

    func makeUIViewController(context: Context) -> UIViewController {
        bridge.makeViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
