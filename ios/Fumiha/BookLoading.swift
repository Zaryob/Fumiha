import Foundation
import FumihaKit

/// Which of the books asked for is still wanted. Only the last one asked for is, and none after it
/// was given up: what was read for any other is dropped, whenever it is ready.
struct OpeningTurns: Equatable {
    private var last = 0
    private(set) var isOpen = false

    mutating func ask() -> Int {
        last += 1
        isOpen = true
        return last
    }

    /// Whether the book asked for in [turn] is still wanted; from then on nothing is waited for.
    mutating func take(_ turn: Int) -> Bool {
        guard isOpen, turn == last else { return false }
        isOpen = false
        return true
    }

    mutating func giveUp() { isOpen = false }
}

/// A book read away from the main thread, so that a large one leaves the screen alive meanwhile.
final class BookLoading: @unchecked Sendable {
    typealias Outcome = Result<OpenedBookDocument, Error>

    /// How long the screen waits for a book before it says that one is being opened. Most are read
    /// well within it and come up at once; a wait this short is not felt under the cover that grows.
    static let patience: TimeInterval = {
        #if DEBUG
        // The unit tests look at the book in the line after the one that opens it.
        if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil { return 60 }
        #endif
        return 0.1
    }()

    private let done = DispatchSemaphore(value: 0)
    // Written before [done] is signalled and the main queue is asked, and read only after.
    private var outcome: Outcome?
    private var delivered = false

    /// Reads a book with [read]. [finished] gets it before this returns when it is there within
    /// [patience], and later on the main thread otherwise, after [waiting] has been told.
    @MainActor
    static func start(
        patience: TimeInterval = BookLoading.patience,
        read: @escaping @Sendable () throws -> OpenedBookDocument,
        waiting: () -> Void,
        finished: @escaping @MainActor (Outcome) -> Void
    ) {
        let loading = BookLoading()
        DispatchQueue.global(qos: .userInitiated).async {
            loading.outcome = Outcome {
                let opened = try read()
                // Asked for now and kept by the book, so that the main thread does not wait for them.
                _ = opened.pageCount
                _ = opened.chapters()
                return opened
            }
            loading.done.signal()
            Task { @MainActor in loading.deliver(to: finished) }
        }
        if loading.done.wait(timeout: .now() + patience) == .success {
            loading.deliver(to: finished)
        } else {
            waiting()
        }
    }

    @MainActor
    private func deliver(to finished: @MainActor (Outcome) -> Void) {
        guard !delivered, let outcome else { return }
        delivered = true
        self.outcome = nil
        finished(outcome)
    }
}
