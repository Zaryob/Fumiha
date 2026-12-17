import Foundation
import WatchConnectivity

struct WatchReaderState: Sendable, Equatable {
    let inReader: Bool
    let title: String
    let page: Int
    let pages: Int
    let progress: Int
    let canPrev: Bool
    let canNext: Bool
    let todayMinutes: Int
    let todayPages: Int
    let dailyGoalMinutes: Int
    let weekMinutes: Int
    let streakDays: Int
    let updatedAt: TimeInterval

    init(
        inReader: Bool,
        title: String,
        page: Int,
        pages: Int,
        progress: Int,
        canPrev: Bool,
        canNext: Bool,
        todayMinutes: Int = 0,
        todayPages: Int = 0,
        dailyGoalMinutes: Int = 30,
        weekMinutes: Int = 0,
        streakDays: Int = 0,
        updatedAt: TimeInterval = 0
    ) {
        self.inReader = inReader
        self.title = title
        self.page = page
        self.pages = pages
        self.progress = progress
        self.canPrev = canPrev
        self.canNext = canNext
        self.todayMinutes = todayMinutes
        self.todayPages = todayPages
        self.dailyGoalMinutes = dailyGoalMinutes
        self.weekMinutes = weekMinutes
        self.streakDays = streakDays
        self.updatedAt = updatedAt
    }

    static let empty = WatchReaderState(
        inReader: false,
        title: "",
        page: 1,
        pages: 0,
        progress: 0,
        canPrev: false,
        canNext: false
    )

    nonisolated var dictionary: [String: Any] {
        [
            "inReader": inReader,
            "title": title,
            "page": page,
            "pages": pages,
            "progress": progress,
            "canPrev": canPrev,
            "canNext": canNext,
            "todayMinutes": todayMinutes,
            "todayPages": todayPages,
            "dailyGoalMinutes": dailyGoalMinutes,
            "weekMinutes": weekMinutes,
            "streakDays": streakDays,
            "updatedAt": updatedAt,
        ]
    }
}

@MainActor
final class WatchRemoteBridge: NSObject {
    static let shared = WatchRemoteBridge()

    private struct ComplicationDigest: Equatable {
        let todayMinutes: Int
        let todayPages: Int
        let dailyGoalMinutes: Int
        let title: String
        let page: Int
    }

    private var onCommand: ((String) -> WatchReaderState)?
    private var lastPublished: WatchReaderState?
    private var didActivate = false
    private var suppressInteractivePush = false
    private var lastComplicationDigest: ComplicationDigest?
    private var lastComplicationTransferAt: Date?

    private override init() {
        super.init()
    }

    func activate(handler: @escaping (String) -> WatchReaderState) {
        onCommand = handler
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        if session.delegate !== self {
            session.delegate = self
        }
        if !didActivate || session.activationState == .notActivated {
            didActivate = true
            session.activate()
        }
    }

    func publishState(_ state: WatchReaderState, allowComplicationTransfer: Bool = false) {
        guard WCSession.isSupported() else { return }
        let digest = ComplicationDigest(
            todayMinutes: state.todayMinutes,
            todayPages: state.todayPages,
            dailyGoalMinutes: state.dailyGoalMinutes,
            title: state.title,
            page: state.page
        )
        let session = WCSession.default
        let now = Date()
        let throttleElapsed = lastComplicationTransferAt == nil || now.timeIntervalSince(lastComplicationTransferAt!) >= 300
        let wantsComplicationTransfer = allowComplicationTransfer && digest != lastComplicationDigest && throttleElapsed
        let stateChanged = lastPublished != state
        guard stateChanged || wantsComplicationTransfer else { return }
        lastPublished = state
        guard session.activationState == .activated, session.isPaired, session.isWatchAppInstalled else {
            return
        }
        let willTransferComplication = wantsComplicationTransfer
            && session.isComplicationEnabled
            && session.remainingComplicationUserInfoTransfers > 0
        if willTransferComplication {
            lastComplicationDigest = digest
            lastComplicationTransferAt = now
        }
        Self.pushState(
            state,
            on: session,
            sendInteractiveMessage: stateChanged && !suppressInteractivePush,
            transferComplication: willTransferComplication
        )
    }

    private nonisolated static func pushState(
        _ state: WatchReaderState,
        on session: WCSession,
        sendInteractiveMessage: Bool,
        transferComplication: Bool
    ) {
        let payload = state.dictionary
        try? session.updateApplicationContext(payload)
        if sendInteractiveMessage && session.isReachable {
            session.sendMessage(payload, replyHandler: nil, errorHandler: nil)
        }
        if transferComplication {
            session.transferCurrentComplicationUserInfo(payload)
        }
    }

    private nonisolated func dispatchCommand(_ cmd: String, suppressInteractivePush: Bool) async -> WatchReaderState {
        await MainActor.run { [weak self] in
            guard let self else { return .empty }
            let previous = self.suppressInteractivePush
            if suppressInteractivePush {
                self.suppressInteractivePush = true
            }
            defer {
                self.suppressInteractivePush = previous
            }
            let state = self.onCommand?(cmd) ?? .empty
            self.lastPublished = state
            return state
        }
    }
}

extension WatchRemoteBridge: WCSessionDelegate {
    nonisolated func session(
        _ session: WCSession,
        activationDidCompleteWith activationState: WCSessionActivationState,
        error: Error?
    ) {
        guard activationState == .activated else { return }
        let ready = session.isPaired && session.isWatchAppInstalled
        Task { @MainActor [weak self] in
            guard let self else { return }
            let state = self.onCommand?("sync") ?? .empty
            if ready {
                self.lastPublished = nil
                self.publishState(state)
            } else {
                self.lastPublished = state
            }
        }
    }

    nonisolated func sessionDidBecomeInactive(_ session: WCSession) {}

    nonisolated func sessionDidDeactivate(_ session: WCSession) {
        session.activate()
    }

    nonisolated func session(_ session: WCSession, didReceiveMessage message: [String: Any]) {
        let cmd = (message["cmd"] as? String) ?? "sync"
        Task {
            _ = await dispatchCommand(cmd, suppressInteractivePush: false)
        }
    }

    nonisolated func session(
        _ session: WCSession,
        didReceiveMessage message: [String: Any],
        replyHandler: @escaping ([String: Any]) -> Void
    ) {
        let cmd = (message["cmd"] as? String) ?? "sync"
        nonisolatedReply(cmd: cmd, replyHandler: replyHandler)
    }

    private nonisolated func nonisolatedReply(
        cmd: String,
        replyHandler: @escaping ([String: Any]) -> Void
    ) {
        let box = SendableReplyBox(replyHandler)
        Task {
            let state = await dispatchCommand(cmd, suppressInteractivePush: true)
            box.send(state.dictionary)
        }
    }
}

private final class SendableReplyBox: @unchecked Sendable {
    private let handler: ([String: Any]) -> Void

    nonisolated init(_ handler: @escaping ([String: Any]) -> Void) {
        self.handler = handler
    }

    nonisolated func send(_ payload: [String: Any]) {
        handler(payload)
    }
}
