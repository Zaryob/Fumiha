import Foundation
@preconcurrency import FumihaKit

/// How long a deleted notebook can still be brought back. The days are the shared ones, so a
/// notebook leaves for good on an iPhone on the day it does on any other device.
enum NotebookBin {
    /// Whether a notebook deleted at [deletedAt] has been in the bin its full time by [now], both in milliseconds.
    nonisolated static func isOver(deletedAt: Int64, now: Int64) -> Bool {
        deletedAt > 0 && deletedAt < now - Int64(LibraryModelsKt.NOTEBOOK_BIN_DAYS) * 86_400_000
    }

    /// The notebooks of [binned] that can still be brought back at [now].
    static func kept(_ binned: [CatalogStudyNotebook], now: Int64) -> [CatalogStudyNotebook] {
        binned.filter { !isOver(deletedAt: $0.deletedAt, now: now) }
    }
}
