import UIKit
@preconcurrency import FumihaKit

/// How the page that was read gives way to the new one: it slides off it, or curls over as paper does.
/// The curl is drawn by the shared code, from a picture of the page; see `PagePull`.
enum PageTurnStyle: String {
    case slide, curl

    /// The turn an app starts with that has none written down. On a phone that is new to the app, one
    /// with no [settings] kept at all, the page curls under the finger from the first day. One that had
    /// the app before keeps the turn it had, which was none.
    static func first(settings: [String: Any], phone: Bool) -> String {
        phone && settings.isEmpty ? PageTurnStyle.curl.rawValue : "none"
    }
}

/// A picture of the page that was read, lying over the new one.
final class LeavingPage: UIView {
    private let picture: UIView
    private let opening = UIView()
    private let shade = UIView()
    private let gradient = CAGradientLayer()

    init(picture: UIView, frame: CGRect) {
        self.picture = picture
        super.init(frame: frame)
        clipsToBounds = true
        isUserInteractionEnabled = false
        opening.frame = bounds
        opening.clipsToBounds = true
        picture.frame = bounds
        opening.addSubview(picture)
        addSubview(opening)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func slide(toLeft: Bool, done: @escaping () -> Void) {
        let size = bounds.size
        // The shade the leaving page throws on the one under it, along the edge that moves.
        let band = size.width * 0.03
        let dark = UIColor.black.withAlphaComponent(0.18).cgColor
        shade.frame = CGRect(x: toLeft ? size.width : -band, y: 0, width: band, height: size.height)
        gradient.frame = shade.bounds
        gradient.startPoint = CGPoint(x: 0, y: 0.5)
        gradient.endPoint = CGPoint(x: 1, y: 0.5)
        gradient.colors = toLeft ? [dark, UIColor.clear.cgColor] : [UIColor.clear.cgColor, dark]
        shade.layer.addSublayer(gradient)
        addSubview(shade)
        UIView.animate(withDuration: 0.28, delay: 0, options: [.curveEaseInOut]) { [self] in
            // As far as takes the shade off the page too.
            let shift = toLeft ? -size.width - band : size.width + band
            shade.frame.origin.x += shift
            opening.frame.origin.x = shift
        } completion: { _ in done() }
    }
}

extension ReaderPageHostView {
    /// A picture of the page as it stands. The system lends one where it can; a page whose picture
    /// it will not lend (a large drawn page) is drawn into one, so a turn is never left without its effect.
    func pagePicture() -> UIView? {
        guard let source = subviews.first(where: { !$0.isHidden }), !source.bounds.isEmpty else {
            return nil
        }
        if let lent = source.snapshotView(afterScreenUpdates: false) {
            return lent
        }
        let target = CGRect(origin: .zero, size: bounds.size)
        let picture = UIGraphicsImageRenderer(size: bounds.size).image { _ in
            source.drawHierarchy(in: target, afterScreenUpdates: false)
        }
        return UIImageView(image: picture)
    }

    /// Lays a picture of the page over it, before it is turned.
    func holdPage() {
        dropHeldPage()
        dropColourCover()
        finishSweeps()
        // Of the page alone: one turned a moment ago may still be leaving it.
        guard window != nil, !bounds.isEmpty, let picture = pagePicture() else { return }
        // The handwriting is drawn over the page by the shared code, so the picture has none of it:
        // a picture of the writing is laid on it, and the writing itself waits until the page has left.
        let scale = window?.screen.scale ?? UIScreen.main.scale
        if let data = FumihaIosRootKt.pageInkTake(), let ink = UIImage(data: data, scale: scale) {
            let at = FumihaIosRootKt.pageInkFrame().map { CGFloat(truncating: $0) }
            if at.count == 4, at[2] > 0, at[3] > 0 {
                let inWindow = CGRect(x: at[0] / scale, y: at[1] / scale, width: at[2] / scale, height: at[3] / scale)
                let writing = UIImageView(image: ink)
                writing.frame = convert(inWindow, from: nil)
                picture.addSubview(writing)
            }
        }
        let page = LeavingPage(picture: picture, frame: bounds)
        addSubview(page)
        leavingPage = page
    }

    func dropHeldPage() {
        leavingPage?.removeFromSuperview()
        leavingPage = nil
        FumihaIosRootKt.pageInkRelease()
    }

    /// The page held leaves once the new one is drawn under it.
    func letPageLeave(back: Bool, rightToLeft: Bool) {
        guard let page = leavingPage else { return }
        Task { @MainActor [weak self, weak page] in
            await self?.newPageDrawn()
            guard let self, let page, page === self.leavingPage else { return }
            let gone = { [weak self, weak page] in
                if let page, page === self?.leavingPage { self?.dropHeldPage() }
            }
            page.slide(toLeft: back == rightToLeft, done: gone)
        }
    }

    /// A chapter that is slow to be laid out is waited for [frames] of the screen at most.
    func newPageDrawn(frames: Int = 50) async {
        if !scrollView.isHidden {
            // Custom-rendered pages (cropped PDF, CBZ, CBR, DJVU) update synchronously in update().
            try? await Task.sleep(for: .milliseconds(16))
            return
        }
        if flowWebView.isHidden {
            // Uncropped PDFView draws asynchronously after go(to:); wait until its page tiles cover the view.
            for _ in 0..<min(frames, 12) {
                if let page = pdfView.currentPage, pdfView.hasDrawn(page) { break }
                try? await Task.sleep(for: .milliseconds(16))
            }
            return
        }
        // Another chapter is laid out first; one that takes long is not waited for.
        for _ in 0..<frames where !flowWebView.placeSettled { try? await Task.sleep(for: .milliseconds(16)) }
        _ = try? await flowWebView.webView.callAsyncJavaScript(
            "await new Promise(done => { setTimeout(done, 100); requestAnimationFrame(() => requestAnimationFrame(done)); });",
            arguments: [:], in: nil, contentWorld: .page
        )
    }
}
