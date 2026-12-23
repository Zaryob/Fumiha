import UIKit

/// Keeps the screen on while a book is open and, with a sleep timer set, lets it go once the reader
/// has not been touched for that long: one who falls asleep does not leave it lit. The device then
/// sleeps by its own setting. The rules are those of Android's `ReadingWakeTimer`; the light is left
/// to the system here. Its effects are given from outside, so this can be tested.
@MainActor
final class ReadingSleepTimer {
    private let clock: () -> TimeInterval
    private let keepScreenOn: (Bool) -> Void
    /// Something else keeps the reader going, such as reading aloud.
    var busy: () -> Bool = { false }

    private var keepsAwake = false
    private var sleepAfter: TimeInterval = 0
    private var lastActivity: TimeInterval = 0
    /// The screen has been let go, until the reader is touched again.
    private(set) var letGo = false
    private var check: Task<Void, Never>?

    init(
        clock: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime },
        keepScreenOn: @escaping (Bool) -> Void = { UIApplication.shared.isIdleTimerDisabled = $0 }
    ) {
        self.clock = clock
        self.keepScreenOn = keepScreenOn
    }

    /// Follows the settings: [awake] while a book is open and its screen is to stay on, and the
    /// minutes it may lie untouched, 0 for as long as it likes. Told the same again, it goes on counting.
    func follow(awake: Bool, minutes: Int) {
        let after = TimeInterval(max(0, minutes)) * 60
        guard awake != keepsAwake || after != sleepAfter else { return }
        keepsAwake = awake
        sleepAfter = after
        lastActivity = clock()
        letGo = false
        keepScreenOn(awake)
        watch()
    }

    /// A touch, a key or a page turn, or the app coming back to the front.
    func activity() {
        lastActivity = clock()
        guard letGo else { return }
        letGo = false
        keepScreenOn(keepsAwake)
        watch()
    }

    /// Lets the screen go if it has lain untouched long enough; the seconds until that can be so.
    @discardableResult
    func look() -> TimeInterval? {
        guard keepsAwake, sleepAfter > 0, !letGo else { return nil }
        if busy() { lastActivity = clock() }
        let left = sleepAfter - (clock() - lastActivity)
        guard left <= 0 else { return left }
        letGo = true
        keepScreenOn(false)
        return nil
    }

    private func watch() {
        check?.cancel()
        check = Task { [weak self] in
            while !Task.isCancelled {
                guard let left = self?.look() else { return }
                try? await Task.sleep(for: .seconds(min(30, max(0.05, left))))
            }
        }
    }
}

/// Sees every touch in a window and takes none of them.
final class TouchWatch: UIGestureRecognizer {
    private let touched: () -> Void

    init(touched: @escaping () -> Void) {
        self.touched = touched
        super.init(target: nil, action: nil)
        cancelsTouchesInView = false
        delaysTouchesBegan = false
        delaysTouchesEnded = false
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
        touched()
        state = .failed
    }

    override func canPrevent(_ other: UIGestureRecognizer) -> Bool { false }
    override func canBePrevented(by other: UIGestureRecognizer) -> Bool { false }
}
