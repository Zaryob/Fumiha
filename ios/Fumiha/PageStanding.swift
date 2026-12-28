import UIKit
import WebKit

/// Tells when a book's page is drawn in a size its view has just been given, so that the picture of
/// the page as it was, which the shared code keeps over it, can give way to it.
@MainActor
enum PageStanding {
    static func wait(for view: UIView, done: @escaping () -> Void) {
        guard let page = view as? ReaderPageHostView else { return done() }
        Task { @MainActor in
            await page.stand()
            done()
        }
    }
}

private extension ReaderPageHostView {
    func stand() async {
        // The page's words are told their new width as the view is laid out.
        layoutIfNeeded()
        flowWebView.layoutIfNeeded()
        guard !flowWebView.isHidden else {
            // A fixed page is only drawn at another scale.
            try? await Task.sleep(for: .milliseconds(100))
            return
        }
        // Asked after that, the page answers when the lines it broke anew have been drawn.
        _ = try? await flowWebView.webView.callAsyncJavaScript(
            "await new Promise(done => { setTimeout(done, 200); requestAnimationFrame(() => requestAnimationFrame(done)); });",
            arguments: [:], in: nil, contentWorld: .page
        )
    }
}
