import UIKit
import WebKit
@preconcurrency import FumihaKit

/// What the page's view shows of a book: the colour it is in, and the place, which a page turn changes.
struct PageLook: Equatable {
    let colour: String
    let place: String

    init(colour: String, place: String) {
        self.colour = colour
        self.place = place
    }

    init(state: UiState, region: Int) {
        self.init(colour: state.readingBackground(),
                  place: [state.i(path: "r.book", default: 0), state.i(path: "r.page", default: 1),
                          state.i(path: "r.turns", default: 0), Int32(region)].map(String.init).joined(separator: ":"))
    }
}

/// A picture of the page in its old colour, lying over the page that has the new one, which opens in a
/// growing circle. The system moves the circle by itself: work on the main thread cannot hold it up.
final class PageColourCover: UIView {
    /// The same time and curve as `Motion.LONG` and `Motion.Standard`, by which what is drawn around the page opens.
    static let duration: CFTimeInterval = 0.45
    static let curve = CAMediaTimingFunction(controlPoints: 0.2, 0, 0, 1)

    private let pictured: CGSize
    private(set) var opens = false
    /// Called when the picture is no use any more: it is open, the page was resized or has left the window.
    var onGone: (() -> Void)?

    init(picture: UIView, frame: CGRect) {
        pictured = frame.size
        super.init(frame: frame)
        isUserInteractionEnabled = false
        accessibilityElementsHidden = true
        autoresizingMask = [.flexibleWidth, .flexibleHeight]
        picture.frame = bounds
        addSubview(picture)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// All of the picture but a circle around [middle], which may lie outside of it.
    static func outside(_ middle: CGPoint, radius: CGFloat, of area: CGRect) -> CGPath {
        let path = CGMutablePath()
        path.addRect(area)
        path.addEllipse(in: CGRect(x: middle.x - radius, y: middle.y - radius, width: 2 * radius, height: 2 * radius))
        return path
    }

    func open(from middle: CGPoint, radius: CGFloat) {
        opens = true
        // Larger than the circle ever is: the part of a circle outside the rectangle would be painted.
        let area = CGRect(x: middle.x, y: middle.y, width: 0, height: 0).insetBy(dx: -radius - 1, dy: -radius - 1).union(bounds)
        let hole = CAShapeLayer()
        hole.fillRule = .evenOdd
        hole.path = Self.outside(middle, radius: radius, of: area)
        let growth = CABasicAnimation(keyPath: "path")
        growth.fromValue = Self.outside(middle, radius: 0.01, of: area)
        growth.toValue = hole.path
        growth.duration = Self.duration
        growth.timingFunction = Self.curve
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        CATransaction.setCompletionBlock { [weak self] in
            MainActor.assumeIsolated { self?.onGone?() }
        }
        layer.mask = hole
        hole.add(growth, forKey: "growth")
        CATransaction.commit()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        if bounds.size != pictured { onGone?() }
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        if window == nil { onGone?() }
    }
}

extension ReaderPageHostView {
    /// A page that has not taken its colour by then is shown as it is, without the circle.
    private static let colourLimit: TimeInterval = 1

    /// Told of what is about to be shown. Where only the colour changes, and by a touch, a picture of the
    /// page as it is on the screen is laid over it; true then, and `openColourCover` is to follow.
    /// A circle still opening is in that picture, and the new one opens over it.
    func coverOldColour(for look: PageLook, still: Bool) -> Bool {
        let before = shownLook
        shownLook = look
        guard let before, before != look else { return false }
        guard before.place == look.place, !still, leavingPage == nil, window != nil, !bounds.isEmpty,
              FumihaIosRootKt.pageColourCircle().count == 3,
              let picture = snapshotView(afterScreenUpdates: false) else {
            dropColourCover()
            return false
        }
        let earlier = colourCover
        let cover = PageColourCover(picture: picture, frame: bounds)
        cover.onGone = { [weak self, weak cover] in
            if let cover, cover === self?.colourCover { self?.dropColourCover() }
        }
        colourCover = cover
        addSubview(cover)
        earlier?.removeFromSuperview()
        FumihaIosRootKt.pageColourHeld()
        return true
    }

    /// Opens the picture once the page under it is drawn in its new colour.
    func openColourCover() {
        guard let cover = colourCover else { return }
        // Where the touch was, as it is now: another one may come while the page is being drawn.
        let circle = FumihaIosRootKt.pageColourCircle().map { CGFloat(truncating: $0) }
        guard circle.count == 3, let window else { return dropColourCover() }
        let scale = window.screen.scale
        let middle = convert(CGPoint(x: circle[0] / scale, y: circle[1] / scale), from: nil)
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.colourLimit) { [weak self, weak cover] in
            if let self, let cover, cover === self.colourCover, !cover.opens { self.dropColourCover() }
        }
        Task { @MainActor [weak self, weak cover] in
            await self?.newColourDrawn()
            guard let self, let cover, cover === self.colourCover else { return }
            cover.open(from: middle, radius: circle[2] / scale)
            FumihaIosRootKt.pageColourBegun()
        }
    }

    func dropColourCover() {
        guard let cover = colourCover else { return }
        colourCover = nil
        cover.removeFromSuperview()
        FumihaIosRootKt.pageColourGone()
    }

    private func newColourDrawn() async {
        if !flowWebView.isHidden {
            // Asked after the new style was sent, so the page answers once it has drawn itself with it.
            _ = try? await flowWebView.webView.callAsyncJavaScript(
                "await new Promise(done => { setTimeout(done, 300); requestAnimationFrame(() => requestAnimationFrame(done)); });",
                arguments: [:], in: nil, contentWorld: .page
            )
        } else if !pdfView.isHidden {
            // The system draws a PDF's page in its own time and does not say when.
            try? await Task.sleep(for: .milliseconds(100))
        }
        // A page drawn here is already the new one.
    }
}
