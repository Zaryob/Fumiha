import SwiftUI

@main
struct FumihaApp: App {
    @StateObject private var bridge = FumihaIosBridge()

    var body: some Scene {
        WindowGroup {
            FumihaComposeView(bridge: bridge)
                .background { DeviceTranslationHost(translator: bridge.translator) }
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
