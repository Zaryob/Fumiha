import UIKit
@preconcurrency import FumihaKit

/// A finger that sets out sideways over the page and pulls it over. It is told from the page's other
/// touches as in the shared code: one finger, no Pencil, more sideways than up or down, and moving
/// before a long press is due. Anything else fails it at once, and means what it did.
final class PagePull: UIGestureRecognizer {
    /// What a finger that has come this far means.
    enum Way { case undecided, pull, other }

    /// Ten points tell a drag from a touch, and half a second a long press from both.
    nonisolated static func way(from: CGPoint, to: CGPoint, after time: TimeInterval) -> Way {
        let x = abs(to.x - from.x), y = abs(to.y - from.y)
        guard hypot(x, y) >= 10 else { return .undecided }
        return x > y && time < 0.5 ? .pull : .other
    }

    /// A finger has come down.
    var onTouch: (() -> Void)?
    /// Whether the page may be taken by a finger that went from one place to the other.
    var mayStart: ((CGPoint, CGPoint) -> Bool)?
    private(set) var from = CGPoint.zero
    private(set) var at = CGPoint.zero
    /// When the finger was last heard of, in seconds.
    private(set) var time: TimeInterval = 0
    private var downAt: TimeInterval = 0
    private var finger: UITouch?

    private var pulling: Bool { state == .began || state == .changed }

    override init(target: Any?, action: Selector?) {
        super.init(target: target, action: action)
        delaysTouchesEnded = false
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
        guard finger == nil, touches.count == 1, let touch = touches.first, touch.type != .pencil else {
            state = pulling ? .cancelled : .failed
            return
        }
        finger = touch
        from = touch.location(in: view)
        at = from
        downAt = touch.timestamp
        time = downAt
        onTouch?()
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) {
        guard let finger, touches.contains(finger) else { return }
        at = finger.location(in: view)
        time = finger.timestamp
        if pulling {
            state = .changed
            return
        }
        guard state == .possible else { return }
        switch Self.way(from: from, to: at, after: time - downAt) {
        case .undecided: break
        case .pull: state = mayStart?(from, at) == true ? .began : .failed
        case .other: state = .failed
        }
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) {
        guard let finger, touches.contains(finger) else { return }
        time = finger.timestamp
        state = pulling ? .ended : .failed
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent) {
        state = pulling ? .cancelled : .failed
    }

    override func reset() {
        super.reset()
        finger = nil
    }
}

extension FlowWebReaderView {
    /// Lets the page curl under the finger, as a sheet of the book [controller] reads.
    func followPulls(of controller: FumihaIosController) {
        pull.onTouch = { [weak self, weak controller] in
            guard self?.wordsPicked == false else { return }
            controller?.pageTouched()
        }
        pull.mayStart = { [weak self, weak controller] from, to in
            guard let self, let controller, !self.wordsPicked else { return false }
            let scale = self.traitCollection.displayScale
            return controller.pageMayBePulled(fromX: Float(from.x * scale), fromY: Float(from.y * scale),
                                              x: Float(to.x * scale), y: Float(to.y * scale))
        }
        onPull = { [weak self, weak controller] pull in
            guard let self, let controller else { return }
            let scale = self.traitCollection.displayScale
            let x = Float(pull.at.x * scale), y = Float(pull.at.y * scale)
            let time = Int64(pull.time * 1000)
            switch pull.state {
            case .began:
                controller.pagePulled(fromX: Float(pull.from.x * scale), fromY: Float(pull.from.y * scale), x: x, y: y,
                                      height: Float(self.bounds.height * scale), at: time)
            case .changed: controller.pagePullMoved(x: x, y: y, at: time)
            case .ended: controller.pagePullReleased(at: time)
            default: controller.pagePullDropped()
            }
        }
    }
}

extension ReaderPageHostView {
    /// Holds the page that was read in sight while the book turns under it, until the shared code has
    /// laid its own picture over both: the view may show the new page a frame before that.
    func coverPage() {
        uncoverPage()
        // The old colour still leaving the page would be taken for the page itself.
        dropColourCover()
        guard window != nil, !bounds.isEmpty, let cover = pagePicture() else { return }
        cover.frame = bounds
        cover.isUserInteractionEnabled = false
        addSubview(cover)
        pageCover = cover
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { [weak self, weak cover] in
            guard let self, let cover, cover === self.pageCover else { return }
            self.uncoverPage()
        }
    }

    func uncoverPage() {
        pageCover?.removeFromSuperview()
        pageCover = nil
    }

    /// Calls [done] once the page the book was turned to can be seen and pictured.
    func whenPageDrawn(_ done: @escaping () -> Void) {
        Task { @MainActor [weak self] in
            if self?.flowWebView.isHidden == false {
                // The sheet over it waits for a chapter that is slow to be laid out: one still being laid
                // out could not be turned back from, and would come out blank from under the sheet.
                // It hears of another chapter with the next frame, and until then takes itself for settled.
                try? await Task.sleep(for: .milliseconds(20))
                await self?.newPageDrawn(frames: 180)
            } else if self?.scrollView.isHidden == false {
                // Custom-rendered pages (cropped PDF, CBZ, CBR, DJVU) update synchronously in update().
                try? await Task.sleep(for: .milliseconds(16))
            } else {
                // Give UIKitView.update one frame to commit the new PDF page, then ensure it is drawn.
                try? await Task.sleep(for: .milliseconds(16))
                await self?.newPageDrawn(frames: 12)
            }
            self?.uncoverPage()
            done()
        }
    }
}
