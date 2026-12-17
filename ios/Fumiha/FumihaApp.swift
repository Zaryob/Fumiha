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
        #endif
        return FumihaIosBridge(enableWatchRemote: true)
    }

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
