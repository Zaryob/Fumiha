import UIKit
@preconcurrency import FumihaKit

/// Whether a PDF's type stays small on an iPhone, and whether its book has been asked about it.
/// The answer is kept for the book, so the offer to cut the margins is made once.
enum PdfSmallType {
    /// The books the offer was made in since the app started; one sent away with a pull back is not made again.
    @MainActor static var offered = Set<String>()

    static func askedKey(_ bookId: String) -> String { "fumiha.pdf.smallType.asked.\(bookId)" }

    /// Whether the lines of [layout]'s page are small to read when the whole page is fitted into [screen].
    /// The rule and its numbers are the shared ones, so both phones judge a page alike.
    nonisolated static func isSmall(_ layout: IosPdfTextLayoutSnapshot, in screen: CGSize) -> Bool {
        guard layout.pageWidth > 0, layout.pageHeight > 0, screen.width > 0, screen.height > 0 else { return false }
        let pointsPerUnit = min(screen.width / CGFloat(layout.pageWidth), screen.height / CGFloat(layout.pageHeight))
        let heights = layout.lines.map { KotlinFloat(value: $0.bounds.bottom - $0.bounds.top) }
        return PdfTextOfferKt.pdfTypeIsSmall(lineHeights: heights, dpPerUnit: Float(pointsPerUnit))
    }
}
