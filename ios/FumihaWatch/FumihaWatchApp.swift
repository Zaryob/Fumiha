import SwiftUI
import WatchConnectivity
import WatchKit

struct WatchReaderState: Sendable, Equatable {
    let inReader: Bool
    let title: String
    let page: Int
    let pages: Int
    let progress: Int
    let canPrev: Bool
    let canNext: Bool

    static let empty = WatchReaderState(
        inReader: false,
        title: "",
        page: 1,
        pages: 0,
        progress: 0,
        canPrev: false,
        canNext: false
    )

    nonisolated static func parse(from dictionary: [String: Any]) -> WatchReaderState? {
        guard let inReader = dictionary["inReader"] as? Bool else { return nil }
        let title = (dictionary["title"] as? String) ?? ""
        let page = (dictionary["page"] as? Int) ?? 1
        let pages = (dictionary["pages"] as? Int) ?? 0
        let progress = (dictionary["progress"] as? Int) ?? 0
        let canPrev = (dictionary["canPrev"] as? Bool) ?? (inReader && page > 1)
        let canNext = (dictionary["canNext"] as? Bool) ?? (inReader && (pages <= 0 || page < pages))
        return WatchReaderState(
            inReader: inReader,
            title: title,
            page: page,
            pages: pages,
            progress: progress,
            canPrev: canPrev,
            canNext: canNext
        )
    }
}

@MainActor
final class WatchRemoteModel: NSObject, ObservableObject {
    @Published var state = WatchReaderState.empty
    @Published var isReachable = false
    @Published var isSending = false

    override init() {
        super.init()
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        session.delegate = self
        session.activate()
        if let cached = Self.parseInitialContext(from: session) {
            state = cached
        }
        isReachable = session.isReachable
    }

    func send(_ cmd: String) {
        if cmd == "next" || cmd == "prev" {
            WKInterfaceDevice.current().play(.click)
        }
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        guard session.isReachable else {
            if cmd != "sync" {
                WKInterfaceDevice.current().play(.failure)
            }
            return
        }
        isSending = true
        Self.sendCommand(cmd, on: session) { [weak self] nextState in
            Task { @MainActor [weak self] in
                guard let self else { return }
                self.isSending = false
                if let nextState {
                    self.state = nextState
                } else if cmd != "sync" {
                    WKInterfaceDevice.current().play(.failure)
                }
            }
        }
    }

    private nonisolated static func parseInitialContext(from session: WCSession) -> WatchReaderState? {
        WatchReaderState.parse(from: session.receivedApplicationContext)
    }

    private nonisolated static func sendCommand(
        _ cmd: String,
        on session: WCSession,
        completion: @escaping @Sendable (WatchReaderState?) -> Void
    ) {
        session.sendMessage(
            ["cmd": cmd],
            replyHandler: { reply in
                completion(WatchReaderState.parse(from: reply))
            },
            errorHandler: { _ in
                completion(nil)
            }
        )
    }
}

extension WatchRemoteModel: WCSessionDelegate {
    nonisolated func session(
        _ session: WCSession,
        activationDidCompleteWith activationState: WCSessionActivationState,
        error: Error?
    ) {
        let initial = WatchReaderState.parse(from: session.receivedApplicationContext)
        let reachable = session.isReachable
        Task { @MainActor [weak self] in
            guard let self else { return }
            if let initial { self.state = initial }
            self.isReachable = reachable
            if activationState == .activated && reachable {
                self.send("sync")
            }
        }
    }

    nonisolated func sessionReachabilityDidChange(_ session: WCSession) {
        let reachable = session.isReachable
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.isReachable = reachable
            if reachable {
                self.send("sync")
            }
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String: Any]) {
        guard let parsed = WatchReaderState.parse(from: applicationContext) else { return }
        Task { @MainActor [weak self] in
            self?.state = parsed
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveMessage message: [String: Any]) {
        guard let parsed = WatchReaderState.parse(from: message) else { return }
        Task { @MainActor [weak self] in
            self?.state = parsed
        }
    }
}

struct WatchRemoteView: View {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var model = WatchRemoteModel()
    @State private var crownAccumulated = 0.0
    @State private var crownValue = 0.0

    var body: some View {
        VStack(spacing: 10) {
            if model.state.inReader {
                Text(model.state.title.isEmpty ? "Fumiha" : model.state.title)
                    .font(.system(.headline, design: .serif))
                    .foregroundStyle(.white)
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)

                Text(pageCounterLabel)
                    .font(.system(.footnote, design: .monospaced))
                    .foregroundStyle(Color(white: 0.72))

                Spacer(minLength: 2)

                HStack(spacing: 10) {
                    Button {
                        model.send("prev")
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .semibold))
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .foregroundStyle(model.state.canPrev ? Color.white : Color(white: 0.42))
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .stroke(model.state.canPrev ? Color(white: 0.65) : Color(white: 0.25), lineWidth: 1.5)
                            )
                    }
                    .buttonStyle(.plain)
                    .disabled(!model.state.canPrev || !model.isReachable)
                    .accessibilityLabel(Text(String(localized: "Previous page")))

                    nextPageButton
                }
            } else {
                Spacer(minLength: 4)
                Text("Fumiha")
                    .font(.system(.title3, design: .serif).bold())
                    .foregroundStyle(.white)
                Text(String(localized: "Open a book on iPhone"))
                    .font(.footnote)
                    .foregroundStyle(Color(white: 0.72))
                    .multilineTextAlignment(.center)
                Spacer(minLength: 4)
            }

            if !model.isReachable {
                Text(String(localized: "iPhone not reachable"))
                    .font(.caption2)
                    .foregroundStyle(Color(white: 0.55))
                    .lineLimit(1)
            }
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 6)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color.black)
        .focusable(true)
        .digitalCrownRotation(
            $crownValue,
            from: -1000,
            through: 1000,
            sensitivity: .low,
            isContinuous: true,
            isHapticFeedbackEnabled: false
        )
        .onChange(of: crownValue) { oldVal, newVal in
            let delta = newVal - oldVal
            guard model.state.inReader, model.isReachable else {
                crownAccumulated = 0
                return
            }
            crownAccumulated += delta
            if crownAccumulated >= 1.0 {
                crownAccumulated = 0
                if model.state.canNext { model.send("next") }
            } else if crownAccumulated <= -1.0 {
                crownAccumulated = 0
                if model.state.canPrev { model.send("prev") }
            }
        }
        .gesture(
            DragGesture(minimumDistance: 24)
                .onEnded { value in
                    guard model.state.inReader, model.isReachable else { return }
                    guard abs(value.translation.width) > abs(value.translation.height) else { return }
                    if value.translation.width < -24, model.state.canNext {
                        model.send("next")
                    } else if value.translation.width > 24, model.state.canPrev {
                        model.send("prev")
                    }
                }
        )
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                model.send("sync")
            }
        }
    }

    private var pageCounterLabel: String {
        if model.state.pages > 0 {
            return String(
                format: NSLocalizedString("Page %lld / %lld", comment: ""),
                Int64(model.state.page),
                Int64(model.state.pages)
            )
        }
        return "\(model.state.progress)%"
    }

    @ViewBuilder
    private var nextPageButton: some View {
        let baseButton = Button {
            model.send("next")
        } label: {
            Image(systemName: "chevron.right")
                .font(.system(size: 20, weight: .bold))
                .frame(maxWidth: .infinity, minHeight: 50)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(model.state.canNext && model.isReachable ? Color.white : Color(white: 0.2))
                )
                .foregroundStyle(model.state.canNext && model.isReachable ? Color.black : Color(white: 0.48))
        }
        .buttonStyle(.plain)
        .disabled(!model.state.canNext || !model.isReachable)
        .accessibilityLabel(Text(String(localized: "Next page")))

        if #available(watchOS 11.0, *) {
            baseButton.handGestureShortcut(.primaryAction)
        } else {
            baseButton
        }
    }
}

@main
struct FumihaWatchApp: App {
    var body: some Scene {
        WindowGroup {
            WatchRemoteView()
        }
    }
}
