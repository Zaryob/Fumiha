import Foundation
import FumihaKit
import Network
import SwiftUI
import Translation

enum IosTranslationResult: Sendable, Equatable {
    case ready(String)
    case sameLang
    case empty
    case needModel(String)
    /// A pack is missing, and there is no connection for it to come over.
    case offline
    case unsupportedLang(String)
    case error(String)
}

@MainActor
final class IosTranslator: ObservableObject {
    struct Request: Identifiable {
        let id = UUID()
        let text: String
        let source: Locale.Language
        let target: Locale.Language
        let prepareModel: Bool
    }

    @Published private(set) var request: Request?
    private var pending: CheckedContinuation<IosTranslationResult, Never>?

    func translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        allowDownload: Bool,
        wifiOnly: Bool = true,
        onWaitingForWifi: () -> Void = {},
        onFetching: () -> Void = {}
    ) async -> IosTranslationResult {
        let clean = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return .empty }
        guard sourceCode != targetCode else { return .sameLang }
        guard #available(iOS 18.0, *) else {
            return .error("On-device translation requires iOS 18 or newer.")
        }

        let source = Locale.Language(identifier: sourceCode)
        let target = Locale.Language(identifier: targetCode)
        let status = await LanguageAvailability().status(from: source, to: target)
        switch status {
        case .unsupported:
            return .unsupportedLang(sourceCode)
        case .supported:
            let missing = IosTranslationResult.needModel("\(sourceCode.uppercased()) / \(targetCode.uppercased())")
            guard allowDownload else { return missing }
            let monitor = NWPathMonitor()
            defer { monitor.cancel() }
            var paths = monitor.makeAsyncIterator()
            var waited = false
            waiting: while let path = await paths.next() {
                switch PackRoute.over(
                    wifiOnly: wifiOnly, online: path.status == .satisfied,
                    wifi: path.usesInterfaceType(.wifi) || path.usesInterfaceType(.wiredEthernet), waited: waited
                ) {
                case .open: break waiting
                case .offline: return .offline
                case .wifi:
                    waited = true
                    onWaitingForWifi()
                }
            }
            guard !Task.isCancelled else { return .empty }
            onFetching()
        case .installed:
            break
        @unknown default:
            return .error("On-device translation is unavailable.")
        }
        return await submit(Request(text: clean, source: source, target: target, prepareModel: status == .supported))
    }

    // The SwiftUI task owns the session and presents Apple's model consent sheet when needed.
    func submit(_ next: Request) async -> IosTranslationResult {
        guard !Task.isCancelled else { return .empty }
        return await withTaskCancellationHandler {
            await withCheckedContinuation { continuation in
                pending?.resume(returning: .empty)
                pending = continuation
                request = next
            }
        } onCancel: {
            Task { @MainActor [weak self] in self?.finish(next.id, result: .empty) }
        }
    }

    func finish(_ id: UUID, result: IosTranslationResult) {
        guard request?.id == id else { return }
        request = nil
        pending?.resume(returning: result)
        pending = nil
    }
}

/// What a language pack can do over the connection there is: one allowed over Wi-Fi alone waits for
/// it while the device is online some other way, and goes on waiting once it has begun to.
enum PackRoute: Equatable {
    case open, wifi, offline

    static func over(wifiOnly: Bool, online: Bool, wifi: Bool, waited: Bool) -> PackRoute {
        if online && (wifi || !wifiOnly) { return .open }
        return wifiOnly && (online || waited) ? .wifi : .offline
    }
}

extension IosTranslator {
    /// How the pack of every language is, as the list of languages says it. The system answers for two
    /// languages at a time, so each is asked about with English and with the one now chosen beside it.
    static func packStates(beside code: String) async -> [String: String] {
        guard #available(iOS 18.0, *) else { return [:] }
        let codes = TranslationLanguagesKt.TRANSLATION_LANGUAGES.map(\.code)
        let availability = LanguageAvailability()
        var here = Set<String>()
        for partner in Set(["en", code]) {
            for other in codes where other != partner && !(here.contains(other) && here.contains(partner)) {
                let status = await availability.status(from: Locale.Language(identifier: other), to: Locale.Language(identifier: partner))
                if status == .installed { here.formUnion([other, partner]) }
            }
        }
        return Dictionary(uniqueKeysWithValues: codes.map { ($0, here.contains($0) ? "here" : "none") })
    }
}

struct DeviceTranslationHost: View {
    @ObservedObject var translator: IosTranslator

    var body: some View {
        if #available(iOS 18.0, *), let request = translator.request {
            Color.clear
                .allowsHitTesting(false)
                .translationTask(source: request.source, target: request.target,
                                 action: Self.action(for: request, translator: translator))
                .id(request.id)
        }
    }

    // Use the session on the executor of the translation task. Only UI state goes to the main actor.
    @available(iOS 18.0, *)
    private nonisolated static func action(
        for request: IosTranslator.Request, translator: IosTranslator
    ) -> (TranslationSession) async -> Void {
        { session in
            do {
                if request.prepareModel { try await session.prepareTranslation() }
                try Task.checkCancellation()
                let response = try await session.translate(request.text)
                let text = response.targetText.trimmingCharacters(in: .whitespacesAndNewlines)
                await translator.finish(request.id, result: text.isEmpty ? .empty : .ready(text))
            } catch {
                await translator.finish(request.id, result: .error(error.localizedDescription))
            }
        }
    }
}
