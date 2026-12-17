import SwiftUI
import WatchConnectivity
import WatchKit

@MainActor
final class WatchRemoteModel: NSObject, ObservableObject {
    @Published var state = WatchStatsStore.loadState()
    @Published var isReachable = false
    @Published var isSending = false
    private var requestSequence: UInt64 = 0
    private var appliedSequence: UInt64 = 0

    override init() {
        super.init()
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        session.delegate = self
        session.activate()
        if let cached = Self.parseInitialContext(from: session) {
            applyReceivedState(cached)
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
            if cmd != "sync" && !cmd.hasPrefix("setGoal:") {
                WKInterfaceDevice.current().play(.failure)
            }
            return
        }
        requestSequence += 1
        let seq = requestSequence
        isSending = true
        Self.sendCommand(cmd, on: session) { [weak self] nextState in
            Task { @MainActor [weak self] in
                guard let self else { return }
                if seq == self.requestSequence {
                    self.isSending = false
                }
                if let nextState {
                    if seq >= self.appliedSequence {
                        self.applyReceivedState(nextState)
                        self.appliedSequence = seq
                    }
                } else if cmd != "sync" && !cmd.hasPrefix("setGoal:") {
                    WKInterfaceDevice.current().play(.failure)
                }
            }
        }
    }

    func adjustDailyGoal(by delta: Int) {
        let next = min(240, max(5, state.dailyGoalMinutes + delta))
        WKInterfaceDevice.current().play(.click)
        state = WatchStatsStore.saveDailyGoalMinutes(next)
        if WCSession.isSupported(), WCSession.default.isReachable {
            send("setGoal:\(next)")
        }
    }

    private func applyReceivedState(_ parsed: WatchReaderState) {
        state = parsed
        WatchStatsStore.saveState(parsed, reloadWidgets: true)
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
            if let initial { self.applyReceivedState(initial) }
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
            self?.applyReceivedState(parsed)
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveMessage message: [String: Any]) {
        guard let parsed = WatchReaderState.parse(from: message) else { return }
        Task { @MainActor [weak self] in
            self?.applyReceivedState(parsed)
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveUserInfo userInfo: [String: Any] = [:]) {
        guard let parsed = WatchReaderState.parse(from: userInfo) else { return }
        Task { @MainActor [weak self] in
            self?.applyReceivedState(parsed)
        }
    }
}

private struct WatchRemoteButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1.0)
            .opacity(configuration.isPressed ? 0.82 : 1.0)
            .animation(.easeOut(duration: 0.08), value: configuration.isPressed)
    }
}

struct WatchRemoteView: View {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var model = WatchRemoteModel()
    @State private var crownAccumulated = 0.0
    @State private var crownValue = 0.0
    @State private var showStatsSheet = false

    var body: some View {
        let today = model.state.effectiveToday()
        let minUnit = String(localized: "m")
        let pageUnit = String(localized: "p.")

        VStack(spacing: 8) {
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

                Button {
                    showStatsSheet = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "flame.fill")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(.white)
                        Text("\(today.minutes)/\(model.state.dailyGoalMinutes) \(minUnit) · \(today.pages) \(pageUnit)")
                            .font(.system(.caption2, design: .monospaced))
                            .foregroundStyle(Color(white: 0.85))
                            .lineLimit(1)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(
                        Capsule()
                            .fill(Color(white: 0.14))
                    )
                }
                .buttonStyle(WatchRemoteButtonStyle())
                .accessibilityLabel(Text(String(localized: "Reading stats")))

                Spacer(minLength: 2)

                HStack(spacing: 10) {
                    Button {
                        model.send("prev")
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .semibold))
                            .frame(maxWidth: .infinity, minHeight: 50)
                            .background(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(model.state.canPrev && model.isReachable ? Color(white: 0.16) : Color(white: 0.08))
                            )
                            .foregroundStyle(model.state.canPrev && model.isReachable ? Color.white : Color(white: 0.42))
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .stroke(model.state.canPrev && model.isReachable ? Color(white: 0.65) : Color(white: 0.25), lineWidth: 1.5)
                            )
                            .contentShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    .buttonStyle(WatchRemoteButtonStyle())
                    .disabled(!model.state.canPrev || !model.isReachable)
                    .accessibilityLabel(Text(String(localized: "Previous page")))

                    nextPageButton
                }
            } else {
                Spacer(minLength: 2)
                Button {
                    showStatsSheet = true
                } label: {
                    VStack(spacing: 8) {
                        Gauge(value: model.state.goalFraction()) {
                            Image(systemName: "book.closed")
                                .font(.caption2)
                        } currentValueLabel: {
                            Text("\(today.minutes)")
                                .font(.system(.title3, design: .rounded).bold())
                        }
                        .gaugeStyle(.accessoryCircular)
                        .tint(.white)

                        Text("\(today.minutes)/\(model.state.dailyGoalMinutes) \(minUnit) · \(today.pages) \(pageUnit)")
                            .font(.system(.footnote, design: .monospaced))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .contentShape(Rectangle())
                }
                .buttonStyle(WatchRemoteButtonStyle())
                .accessibilityLabel(Text(String(localized: "Reading stats")))

                Text(model.state.title.isEmpty ? String(localized: "Open a book on iPhone") : model.state.title)
                    .font(.caption2)
                    .foregroundStyle(Color(white: 0.68))
                    .lineLimit(1)
                Spacer(minLength: 2)
            }

            if !model.isReachable && model.state.inReader {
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
        .sheet(isPresented: $showStatsSheet) {
            WatchStatsSheet(model: model)
        }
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
        .simultaneousGesture(
            DragGesture(minimumDistance: 32)
                .onEnded { value in
                    guard model.state.inReader, model.isReachable else { return }
                    guard abs(value.translation.width) > abs(value.translation.height) else { return }
                    if value.translation.width < -32, model.state.canNext {
                        model.send("next")
                    } else if value.translation.width > 32, model.state.canPrev {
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
                .contentShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .buttonStyle(WatchRemoteButtonStyle())
        .disabled(!model.state.canNext || !model.isReachable)
        .accessibilityLabel(Text(String(localized: "Next page")))

        if #available(watchOS 11.0, *) {
            baseButton.handGestureShortcut(.primaryAction)
        } else {
            baseButton
        }
    }
}

private struct WatchStatsSheet: View {
    @ObservedObject var model: WatchRemoteModel

    var body: some View {
        let today = model.state.effectiveToday()
        let minUnit = String(localized: "m")
        let pageUnit = String(localized: "p.")
        let dayUnit = String(localized: "d")

        ScrollView {
            VStack(spacing: 12) {
                Gauge(value: model.state.goalFraction()) {
                    Text("\(model.state.goalPercent())%")
                        .font(.system(.caption2, design: .monospaced))
                } currentValueLabel: {
                    Text("\(today.minutes)")
                        .font(.system(.title3, design: .rounded).bold())
                }
                .gaugeStyle(.accessoryCircular)
                .tint(.white)

                HStack(spacing: 8) {
                    VStack(spacing: 2) {
                        Text(String(localized: "Today"))
                            .font(.caption2)
                            .foregroundStyle(Color(white: 0.6))
                        Text("\(today.minutes) \(minUnit)")
                            .font(.system(.headline, design: .monospaced))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(white: 0.14)))

                    VStack(spacing: 2) {
                        Text(String(localized: "Pages"))
                            .font(.caption2)
                            .foregroundStyle(Color(white: 0.6))
                        Text("\(today.pages) \(pageUnit)")
                            .font(.system(.headline, design: .monospaced))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(white: 0.14)))
                }

                HStack(spacing: 8) {
                    VStack(spacing: 2) {
                        Text(String(localized: "Week"))
                            .font(.caption2)
                            .foregroundStyle(Color(white: 0.6))
                        Text("\(model.state.weekMinutes) \(minUnit)")
                            .font(.system(.subheadline, design: .monospaced))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(white: 0.12)))

                    VStack(spacing: 2) {
                        Text(String(localized: "Streak"))
                            .font(.caption2)
                            .foregroundStyle(Color(white: 0.6))
                        Text("\(model.state.streakDays) \(dayUnit)")
                            .font(.system(.subheadline, design: .monospaced))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color(white: 0.12)))
                }

                VStack(spacing: 6) {
                    Text(String(localized: "Daily goal"))
                        .font(.caption2)
                        .foregroundStyle(Color(white: 0.65))
                    HStack(spacing: 10) {
                        Button {
                            model.adjustDailyGoal(by: -5)
                        } label: {
                            Image(systemName: "minus")
                                .font(.system(size: 14, weight: .bold))
                                .frame(width: 40, height: 34)
                                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Color(white: 0.2)))
                                .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(WatchRemoteButtonStyle())
                        .disabled(model.state.dailyGoalMinutes <= 5)

                        Text("\(model.state.dailyGoalMinutes) \(minUnit)")
                            .font(.system(.headline, design: .monospaced))
                            .frame(minWidth: 54)

                        Button {
                            model.adjustDailyGoal(by: 5)
                        } label: {
                            Image(systemName: "plus")
                                .font(.system(size: 14, weight: .bold))
                                .frame(width: 40, height: 34)
                                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Color(white: 0.2)))
                                .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(WatchRemoteButtonStyle())
                        .disabled(model.state.dailyGoalMinutes >= 240)
                    }
                }
                .padding(.top, 2)
            }
            .padding(.horizontal, 6)
            .padding(.vertical, 4)
        }
        .navigationTitle(Text(String(localized: "Reading stats")))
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
