import CoreImage
import CoreImage.CIFilterBuiltins
import Foundation
import FumihaKit
import PDFKit
import UIKit

struct PdfRenderOptions: Equatable {
    let layout: String
    let zoom: String
    let manualZoom: Int32
    let spread: Bool
    let direction: String
    let background: String
    let cropMode: String
    let cropOdd: Bool
    let cropRect: String
    let cropRectOdd: String
    let regions: [String]
    let contrast: Int32
    let enhance: Int32
    let bleach: Int32
    let sharpen: Int32
    let watermark: Int32
    /// The right half of a page scanned as two is read first.
    var splitRtl = false

    static let standard = PdfRenderOptions(
        layout: "page",
        zoom: "fit",
        manualZoom: 100,
        spread: false,
        direction: "ltr",
        background: "doc",
        cropMode: "auto",
        cropOdd: false,
        cropRect: "",
        cropRectOdd: "",
        regions: [],
        contrast: 0,
        enhance: 0,
        bleach: 0,
        sharpen: 0,
        watermark: 0
    )

    init(
        layout: String,
        zoom: String,
        manualZoom: Int32,
        spread: Bool,
        direction: String,
        background: String,
        cropMode: String,
        cropOdd: Bool,
        cropRect: String,
        cropRectOdd: String,
        regions: [String],
        contrast: Int32,
        enhance: Int32,
        bleach: Int32,
        sharpen: Int32,
        watermark: Int32
    ) {
        self.layout = layout
        self.zoom = zoom
        self.manualZoom = manualZoom
        self.spread = spread
        self.direction = direction
        self.background = background
        self.cropMode = cropMode
        self.cropOdd = cropOdd
        self.cropRect = cropRect
        self.cropRectOdd = cropRectOdd
        self.regions = regions
        self.contrast = contrast
        self.enhance = enhance
        self.bleach = bleach
        self.sharpen = sharpen
        self.watermark = watermark
    }

    init(state: UiState, page: Int32? = nil) {
        self.layout = state.s(path: "r.pdf.layout", default: "page")
        self.zoom = state.s(path: "r.pdf.zoom", default: "fit")
        self.manualZoom = state.i(path: "r.pdf.manual", default: 100)
        self.spread = state.pdfSpread() && (page ?? state.i(path: "r.page", default: 1)) < state.document.pages
            && !state.b(path: "r.pdf.cropSelect", default: false) && !state.b(path: "r.pdf.regionSelect", default: false)
        self.direction = state.rightToLeft ? "rtl" : "ltr"
        self.splitRtl = state.b(path: "r.pdf.splitRtl", default: false)
        self.background = state.readingBackground()
        self.cropMode = state.s(path: "r.pdf.crop", default: "auto")
        self.cropOdd = state.b(path: "r.pdf.odd", default: false)
        self.cropRect = state.s(path: "r.pdf.cropRect", default: "")
        self.cropRectOdd = state.s(path: "r.pdf.cropRectOdd", default: "")
        self.regions = state.strings(path: "r.pdf.regions")
        self.contrast = state.i(path: "r.tonePreview.contrast", default: state.i(path: "r.pdf.contrast", default: 0))
        self.enhance = state.i(path: "r.tonePreview.enh", default: state.i(path: "r.pdf.enh", default: 0))
        self.bleach = state.i(path: "r.tonePreview.bleach", default: state.i(path: "r.pdf.bleach", default: 0))
        self.sharpen = state.i(path: "r.pdf.sharpen", default: 0)
        self.watermark = state.i(path: "r.pdf.watermark", default: 0)
    }

    var needsCustomRender: Bool {
        layout != "page" ||
            spread ||
            zoom != "fit" ||
            contrast > 0 ||
            enhance > 0 ||
            bleach > 0 ||
            sharpen > 0 ||
            watermark > 0 ||
            background == "night" ||
            background == "sepia"
    }
}

/// Keep selection geometry in PDF coordinates. It survives a layout change or a hidden PDFView.
struct PDFTextTarget {
    let page: Int
    let text: String
    let bounds: [CGRect]
    let offset: Int?
    let textRange: NSRange?
    let scan: PageWords?

    init(page: Int, text: String, bounds: [CGRect], offset: Int?, textRange: NSRange? = nil, scan: PageWords? = nil) {
        self.page = page
        self.text = text
        self.bounds = bounds
        self.offset = offset
        self.textRange = textRange
        self.scan = scan
    }

    init?(selection: PDFSelection, on page: PDFPage, number: Int) {
        guard let text = selection.string?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else { return nil }
        let crop = page.bounds(for: .cropBox)
        let rects = selection.selectionsByLine().compactMap { line -> CGRect? in
            guard line.pages.contains(page) else { return nil }
            let box = line.bounds(for: page).intersection(crop)
            return box.isEmpty ? nil : box
        }
        guard !rects.isEmpty else { return nil }
        let count = selection.numberOfTextRanges(on: page)
        let range = count > 0 ? NSUnionRange(selection.range(at: 0, on: page), selection.range(at: count - 1, on: page)) : nil
        self.init(page: number, text: text, bounds: rects, offset: range?.location, textRange: range)
    }

    func movingHandle(start: Bool, to point: CGPoint, on pdf: PDFPage) -> PDFTextTarget? {
        if let scan, let fixed = start ? bounds.last : bounds.first {
            return scan.selection(on: pdf, number: page, start: CGPoint(x: fixed.midX, y: fixed.midY), end: point)
        }
        guard let textRange, textRange.length > 0, let text = pdf.string as NSString? else { return nil }
        let index = pdf.characterIndex(at: point)
        guard index >= 0, index < text.length else { return nil }
        let character = text.rangeOfComposedCharacterSequence(at: index)
        let lower = start ? min(character.location, NSMaxRange(textRange) - 1) : textRange.location
        let upper = start ? NSMaxRange(textRange) : max(NSMaxRange(character), lower + 1)
        let range = text.rangeOfComposedCharacterSequences(for: NSRange(location: lower, length: upper - lower))
        guard let selected = pdf.selection(for: range) else { return nil }
        return PDFTextTarget(selection: selected, on: pdf, number: page)
    }

    /// Joins the pieces of one line. PDFKit gives a justified line back word by word, and a mark
    /// drawn on each word looks like many marks. Pieces join only when they stand on the same line
    /// with no more than a short word's gap between them, so two columns stay apart, and so do lines that
    /// run downwards, which are far taller than they are wide.
    static func joinedByLine(_ pieces: [CGRect]) -> [CGRect] {
        var lines: [CGRect] = []
        for piece in pieces where !piece.isEmpty {
            if let last = lines.last, last.height <= last.width * 4 || piece.height <= piece.width * 4 {
                let shared = min(last.maxY, piece.maxY) - max(last.minY, piece.minY)
                let gap = max(last.minX, piece.minX) - min(last.maxX, piece.maxX)
                if shared >= min(last.height, piece.height) / 2, gap <= max(last.height, piece.height) * 2.5 {
                    lines[lines.count - 1] = last.union(piece)
                    continue
                }
            }
            lines.append(piece)
        }
        return lines
    }

    func boxes(in page: PDFPage) -> [[Double]] {
        let crop = page.bounds(for: .cropBox)
        return Self.joinedByLine(bounds).map { box in
            [box.minX - crop.minX, crop.maxY - box.maxY, box.maxX - crop.minX, crop.maxY - box.minY]
        }
    }
}

enum PdfPageRenderer {
    private nonisolated(unsafe) static let ciContext = CIContext(options: [.useSoftwareRenderer: false])
    private static let cropLock = NSLock()
    // A preview can still be finishing after the reader has opened another document.
    private struct CropKey: Hashable {
        let url: URL?
        let number: Int
    }
    private nonisolated(unsafe) static var autoCropCache: [CropKey: CGRect] = [:]

    static func parseNormalizedRect(_ raw: String) -> CGRect? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let parts = trimmed.split { $0 == "," || $0 == ":" }.compactMap { Double($0) }
        guard parts.count == 4 else { return nil }
        let l = max(0.0, min(1.0, parts[0]))
        let t = max(0.0, min(1.0, parts[1]))
        let r = max(0.0, min(1.0, parts[2]))
        let b = max(0.0, min(1.0, parts[3]))
        guard r - l >= 0.05, b - t >= 0.05 else { return nil }
        return CGRect(x: l, y: t, width: r - l, height: b - t)
    }

    static func autoCropRect(for page: PDFPage, cacheKey: Int? = nil) -> CGRect {
        let key = cacheKey.map { CropKey(url: page.document?.documentURL, number: $0) }
        if let key {
            cropLock.lock()
            let hit = autoCropCache[key]
            cropLock.unlock()
            if let hit { return hit }
        }

        let bounds = page.bounds(for: .cropBox).applying(page.transform(for: .cropBox))
        let full = CGRect(x: 0, y: 0, width: 1, height: 1)
        guard bounds.width > 1, bounds.height > 1 else { return full }

        let maxDim: CGFloat = 240
        let scale = min(maxDim / bounds.width, maxDim / bounds.height)
        let width = max(16, Int((bounds.width * scale).rounded()))
        let height = max(16, Int((bounds.height * scale).rounded()))
        var pixels = [UInt8](repeating: 255, count: width * height)

        guard let ctx = CGContext(
            data: &pixels,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: width,
            space: CGColorSpaceCreateDeviceGray(),
            bitmapInfo: CGImageAlphaInfo.none.rawValue
        ) else {
            return full
        }

        ctx.setFillColor(gray: 1.0, alpha: 1.0)
        ctx.fill(CGRect(x: 0, y: 0, width: width, height: height))
        ctx.saveGState()
        ctx.scaleBy(x: CGFloat(width) / bounds.width, y: CGFloat(height) / bounds.height)
        page.draw(with: .cropBox, to: ctx)
        ctx.restoreGState()

        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for y in 0..<height {
            let row = y * width
            for x in 0..<width {
                if pixels[row + x] < 242 {
                    if x < minX { minX = x }
                    if x > maxX { maxX = x }
                    if y < minY { minY = y }
                    if y > maxY { maxY = y }
                }
            }
        }

        let result: CGRect
        if maxX >= minX && maxY >= minY {
            let pad = 0.025
            let l = max(0.0, Double(minX) / Double(width) - pad)
            let t = max(0.0, Double(minY) / Double(height) - pad)
            let r = min(1.0, Double(maxX + 1) / Double(width) + pad)
            let b = min(1.0, Double(maxY + 1) / Double(height) + pad)
            if r - l >= 0.08 && b - t >= 0.08 {
                result = CGRect(x: l, y: t, width: r - l, height: b - t)
            } else {
                result = full
            }
        } else {
            result = full
        }

        if let key {
            cropLock.lock()
            autoCropCache[key] = result
            cropLock.unlock()
        }
        return result
    }

    static func clearAutoCropCache() {
        cropLock.lock()
        autoCropCache.removeAll()
        cropLock.unlock()
    }

    static func regionRects(for page: PDFPage?, pageNumber: Int, options: PdfRenderOptions) -> [CGRect] {
        let full = CGRect(x: 0, y: 0, width: 1, height: 1)
        switch options.layout {
        case "crop":
            if options.cropMode == "manual" {
                let raw = (options.cropOdd && pageNumber % 2 == 1)
                    ? (options.cropRectOdd.isEmpty ? options.cropRect : options.cropRectOdd)
                    : options.cropRect
                return [parseNormalizedRect(raw) ?? full]
            }
            if let page {
                return [autoCropRect(for: page, cacheKey: pageNumber)]
            }
            return [full]

        case "columns":
            let left = CGRect(x: 0, y: 0, width: 0.52, height: 1)
            let right = CGRect(x: 0.48, y: 0, width: 0.52, height: 1)
            return options.direction == "rtl" ? [right, left] : [left, right]

        case "split":
            // Two pages scanned as one are shown one after the other; a page on its own stays whole.
            guard let page, isTwoPages(page) else { return [full] }
            let left = CGRect(x: 0, y: 0, width: 0.5, height: 1)
            let right = CGRect(x: 0.5, y: 0, width: 0.5, height: 1)
            return options.splitRtl ? [right, left] : [left, right]

        case "comic":
            let tl = CGRect(x: 0, y: 0, width: 0.52, height: 0.52)
            let tr = CGRect(x: 0.48, y: 0, width: 0.52, height: 0.52)
            let bl = CGRect(x: 0, y: 0.48, width: 0.52, height: 0.52)
            let br = CGRect(x: 0.48, y: 0.48, width: 0.52, height: 0.52)
            // Comics are read from the right, as the layout's own line says.
            return [tr, tl, br, bl]

        case "custom":
            let parsed = options.regions.compactMap { parseNormalizedRect($0) }
            return parsed.isEmpty ? [full] : parsed

        default:
            return [full]
        }
    }

    /// Frame is the entire displayed crop box, even if only one column is in the image.
    /// Keep the same transform for the renderer, selection hit testing and ink projection.
    struct Placement {
        let page: PDFPage
        let number: Int
        let frame: CGRect

        var drawingTransform: CGAffineTransform {
            let size = displayedSize(page)
            return CGAffineTransform(translationX: frame.minX, y: frame.maxY)
                .scaledBy(x: frame.width / size.width, y: -frame.height / size.height)
        }

        var pageToImage: CGAffineTransform {
            page.transform(for: .cropBox).concatenating(drawingTransform)
        }
    }

    struct Layout {
        let size: CGSize
        let placements: [Placement]

        func render(options: PdfRenderOptions, scale: CGFloat) -> UIImage {
            let format = UIGraphicsImageRendererFormat()
            format.scale = min(scale, placements.count > 1 ? 2 : 2.5)
            format.opaque = true
            let base = UIGraphicsImageRenderer(size: size, format: format).image { renderer in
                let context = renderer.cgContext
                context.setFillColor(UIColor.white.cgColor)
                context.fill(CGRect(origin: .zero, size: size).insetBy(dx: -1, dy: -1))
                for placement in placements {
                    context.saveGState()
                    context.clip(to: placement.frame)
                    // PDFKit already applies the crop box origin and rotation when drawing.
                    context.concatenate(placement.drawingTransform)
                    placement.page.draw(with: .cropBox, to: context)
                    context.restoreGState()
                }
            }
            return applyFilters(to: base, options: options)
        }
    }

    /// Whether a page is as wide as two standing side by side.
    static func isTwoPages(_ page: PDFPage) -> Bool {
        let size = displayedSize(page)
        return size.width > size.height * 1.05
    }

    static func displayedSize(_ page: PDFPage) -> CGSize {
        page.bounds(for: .cropBox).applying(page.transform(for: .cropBox)).size
    }

    static func layout(
        document: PDFDocument, pageOneBased: Int, regionIndex: Int,
        options: PdfRenderOptions, viewportSize: CGSize
    ) -> Layout? {
        guard viewportSize.width > 4, viewportSize.height > 4 else { return nil }
        let idx = max(0, min(document.pageCount - 1, pageOneBased - 1))
        guard let primary = document.page(at: idx) else { return nil }
        let zoom = options.zoom == "manual" ? max(0.5, min(4.0, CGFloat(options.manualZoom) / 100)) : 1
        let first = displayedSize(primary)
        guard first.width > 0, first.height > 0 else { return nil }
        if options.spread, idx + 1 < document.pageCount, let partner = document.page(at: idx + 1) {
            let second = displayedSize(partner)
            guard second.width > 0, second.height > 0 else { return nil }
            let width = first.width + second.width
            let height = max(first.height, second.height)
            let fit = min(viewportSize.width / width, viewportSize.height / height) * zoom
            let size = CGSize(width: max(1, (width * fit).rounded()), height: max(1, (height * fit).rounded()))
            var x: CGFloat = 0
            let pages = options.direction == "rtl" ? [partner, primary] : [primary, partner]
            let placements = pages.map { page in
                let dims = displayedSize(page)
                let frame = CGRect(x: x, y: (size.height - dims.height * fit) / 2,
                                   width: dims.width * fit, height: dims.height * fit)
                x = frame.maxX
                return Placement(page: page, number: document.index(for: page) + 1, frame: frame)
            }
            return Layout(size: size, placements: placements)
        }
        let regions = regionRects(for: primary, pageNumber: idx + 1, options: options)
        let region = regions[max(0, min(regions.count - 1, regionIndex))]
        let w = first.width * region.width
        let h = first.height * region.height
        let sx = viewportSize.width / w
        let fit = (options.zoom == "width" ? sx : min(sx, viewportSize.height / h)) * zoom
        let size = CGSize(width: max(1, (w * fit).rounded()), height: max(1, (h * fit).rounded()))
        let frame = fullFrame(region: region, size: size)
        return Layout(size: size, placements: [Placement(page: primary, number: idx + 1, frame: frame)])
    }

    static func fullFrame(region: CGRect, size: CGSize) -> CGRect {
        let width = size.width / region.width
        let height = size.height / region.height
        return CGRect(x: -region.minX * width, y: -region.minY * height, width: width, height: height)
    }

    static func render(
        document: PDFDocument, pageOneBased: Int, regionIndex: Int,
        options: PdfRenderOptions, viewportSize: CGSize, scale: CGFloat = 2
    ) -> UIImage? {
        layout(document: document, pageOneBased: pageOneBased, regionIndex: regionIndex,
               options: options, viewportSize: viewportSize)?.render(options: options, scale: scale)
    }

    static func render(
        rasterImage: UIImage,
        pageOneBased: Int,
        regionIndex: Int,
        options: PdfRenderOptions,
        viewportSize: CGSize,
        scale: CGFloat = 2.0
    ) -> UIImage? {
        guard viewportSize.width > 4, viewportSize.height > 4 else { return nil }
        guard let cg = rasterImage.cgImage else { return applyFilters(to: rasterImage, options: options) }
        let zoomFactor: CGFloat = switch options.zoom {
        case "manual": max(0.5, min(4.0, CGFloat(options.manualZoom) / 100.0))
        default: 1.0
        }
        let regions = regionRects(for: nil, pageNumber: pageOneBased, options: options)
        let safeIdx = max(0, min(regions.count - 1, regionIndex))
        let region = regions[safeIdx]
        let srcW = CGFloat(cg.width)
        let srcH = CGFloat(cg.height)
        let cropRect = CGRect(
            x: (region.minX * srcW).rounded(),
            y: (region.minY * srcH).rounded(),
            width: max(1, (region.width * srcW).rounded()),
            height: max(1, (region.height * srcH).rounded())
        )
        guard let croppedCg = cg.cropping(to: cropRect) else { return applyFilters(to: rasterImage, options: options) }
        let regW = CGFloat(croppedCg.width)
        let regH = CGFloat(croppedCg.height)
        let baseW: CGFloat
        let baseH: CGFloat
        if options.zoom == "width" {
            baseW = viewportSize.width * zoomFactor
            baseH = baseW * (regH / max(1, regW))
        } else {
            let fitScale = min(viewportSize.width / max(1, regW), viewportSize.height / max(1, regH))
            baseW = regW * fitScale * zoomFactor
            baseH = regH * fitScale * zoomFactor
        }
        let outSize = CGSize(width: max(1, baseW.rounded()), height: max(1, baseH.rounded()))
        let format = UIGraphicsImageRendererFormat()
        format.scale = min(scale, 2.5)
        format.opaque = true
        let fullRect = CGRect(
            origin: .zero,
            size: CGSize(
                width: ceil(outSize.width * format.scale) / format.scale,
                height: ceil(outSize.height * format.scale) / format.scale
            )
        )
        let scaled = UIGraphicsImageRenderer(size: outSize, format: format).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: outSize).insetBy(dx: -1, dy: -1))
            UIImage(cgImage: croppedCg).draw(in: fullRect)
        }
        return applyFilters(to: scaled, options: options)
    }

    private static func applyFilters(to image: UIImage, options: PdfRenderOptions) -> UIImage {
        let needsCI = options.contrast > 0 || options.enhance > 0 || options.bleach > 0 ||
            options.sharpen > 0 || options.watermark > 0 ||
            options.background == "night" || options.background == "sepia"
        guard needsCI, let cgInput = image.cgImage else { return image }

        var output = CIImage(cgImage: cgInput)

        if options.bleach > 0 || options.watermark > 0 {
            let lift = Float(max(options.bleach, options.watermark)) / 100.0 * 0.28
            let controls = CIFilter.colorControls()
            controls.inputImage = output
            controls.brightness = lift
            controls.contrast = 1.0 + lift * 0.65
            if let filtered = controls.outputImage { output = filtered }
        }

        if options.enhance > 0 {
            let gamma = CIFilter.gammaAdjust()
            gamma.inputImage = output
            gamma.power = 1.0 + Float(options.enhance) / 100.0 * 0.8
            if let filtered = gamma.outputImage { output = filtered }
        }

        if options.contrast > 0 {
            let controls = CIFilter.colorControls()
            controls.inputImage = output
            controls.contrast = 1.0 + Float(options.contrast) / 100.0 * 0.7
            if let filtered = controls.outputImage { output = filtered }
        }

        if options.sharpen > 0 {
            let sharp = CIFilter.sharpenLuminance()
            sharp.inputImage = output
            sharp.sharpness = Float(options.sharpen) / 100.0 * 1.2
            if let filtered = sharp.outputImage { output = filtered }
        }

        if options.background == "sepia" {
            // The page is washed to the app's own sepia paper (#F6EFE2), as the phone of the other kind
            // washes it, so that the white of a scanned page no longer shows through on the sheet.
            let matrix = CIFilter(name: "CIColorMatrix")
            matrix?.setValue(output, forKey: "inputImage")
            matrix?.setValue(CIVector(x: 0.965, y: 0, z: 0, w: 0), forKey: "inputRVector")
            matrix?.setValue(CIVector(x: 0, y: 0.937, z: 0, w: 0), forKey: "inputGVector")
            matrix?.setValue(CIVector(x: 0, y: 0, z: 0.886, w: 0), forKey: "inputBVector")
            matrix?.setValue(CIVector(x: 0, y: 0, z: 0, w: 1), forKey: "inputAVector")
            if let filtered = matrix?.outputImage { output = filtered }
        } else if options.background == "night" {
            let invert = CIFilter.colorInvert()
            invert.inputImage = output
            if let filtered = invert.outputImage { output = filtered }
        }

        guard let finalCg = ciContext.createCGImage(output, from: output.extent) else { return image }
        return UIImage(cgImage: finalCg, scale: image.scale, orientation: image.imageOrientation)
    }
}

final class ReaderPDFView: PDFView {
    var onLayout: () -> Void = {}
    private var pending = false

    override func layoutSubviews() {
        super.layoutSubviews()
        guard !pending else { return }
        pending = true
        DispatchQueue.main.async { [weak self] in
            self?.pending = false
            self?.onLayout()
        }
    }
}

extension PDFView {
    /// Whether what is seen of [page] has been drawn. PDFKit gives a page its place at once and its
    /// picture later, in a layer over the whole page or in tiles; neither is told of, so the layers
    /// are looked at: the page is there once those that hold a picture cover it.
    func hasDrawn(_ page: PDFPage) -> Bool {
        let seen = convert(page.bounds(for: displayBox), from: page).intersection(bounds)
        guard !seen.isEmpty else { return false }
        var covered: CGFloat = 0
        func look(_ one: CALayer) {
            guard !one.isHidden, one.opacity > 0 else { return }
            if one.contents != nil {
                let part = layer.convert(one.bounds, from: one).intersection(seen)
                if !part.isEmpty { covered += part.width * part.height }
            }
            one.sublayers?.forEach(look)
        }
        look(layer)
        return covered >= seen.width * seen.height * 0.9
    }
}

/// Leads something on the page from 0 to 1, evenly. However it ends, its last step is 1.
final class SweepClock: NSObject {
    private let duration: CFTimeInterval
    private let step: (Double) -> Void
    private var link: CADisplayLink?
    private var start: CFTimeInterval?

    init(milliseconds: Int, step: @escaping (Double) -> Void) {
        duration = CFTimeInterval(milliseconds) / 1000
        self.step = step
        super.init()
        let link = CADisplayLink(target: self, selector: #selector(tick(_:)))
        link.add(to: .main, forMode: .common)
        self.link = link
        step(0)
    }

    @objc private func tick(_ link: CADisplayLink) {
        let began = start ?? link.timestamp
        start = began
        let at = (link.timestamp - began) / duration
        if at >= 1 { finish() } else { step(at) }
    }

    func finish() {
        guard let link else { return }
        link.invalidate()
        self.link = nil
        step(1)
    }

    /// Whether the words in [now] come after those in [before] on a page: further down, or in a column to the right.
    static func comesAfter(_ before: [CGRect], now: [CGRect]) -> Bool {
        guard let a = before.first, let b = now.first else { return true }
        if b.midY >= a.minY, b.midY <= a.maxY { return b.minX >= a.minX }
        return b.midY > a.maxY || b.minX >= (before.map(\.maxX).max() ?? a.maxX)
    }

    /// The part of the lines between two shares of their whole length, laid end to end.
    static func pieces(of lines: [CGRect], from: Double, to: Double) -> [CGRect] {
        let whole = lines.reduce(0) { $0 + $1.width }
        let first = whole * max(0, from), last = to >= 1 ? CGFloat.greatestFiniteMagnitude : whole * max(0, to)
        var before: CGFloat = 0
        return lines.compactMap { line in
            defer { before += line.width }
            let start = max(0, first - before), end = min(line.width, last - before)
            guard end > start else { return nil }
            return CGRect(x: line.minX + start, y: line.minY, width: end - start, height: line.height)
        }
    }
}

final class ReaderPageHostView: UIView, UIScrollViewDelegate {
    let pdfView = ReaderPDFView()
    let scrollView = UIScrollView()
    private let imageView = UIImageView()
    private let selectionLayer = CAShapeLayer()
    private let speechLayer = CAShapeLayer()
    private let litLayer = CAShapeLayer()
    private var lighting: DispatchWorkItem?
    /// The page as it was before a mark was made, over the words the mark has not come to yet.
    private let coverLayer = CALayer()
    private var covering: SweepClock?
    /// The sentence read aloud whose line is shown, the one its line comes from, and how far it has come.
    private var speechShown: PDFTextTarget?
    private var speechBefore: PDFTextTarget?
    private var speechFlowed = false
    /// The words lit are the sentence being read aloud, which is underlined; words a search led to keep their ground.
    private var speechSpoken = false
    private var speechAt = 1.0
    private var flowing: SweepClock?
    private let touchWatch = PageTouchWatch()
    private var refreshImage = false
    let flowWebView = FlowWebReaderView()

    var onTap: ((CGPoint, CGSize) -> Void)? {
        didSet {
            flowWebView.onTap = onTap
        }
    }
    var onFlowSelection: ((String, Int32, CGFloat) -> Void)? {
        didSet {
            flowWebView.onSelectionChange = onFlowSelection
        }
    }
    var onProjectPage: ((Int, CGRect) -> Void)?
    var onSelectionEdges: ((CGRect, CGRect) -> Void)?

    /// The page that was read, over the new one, until it has left; see `ReadingPageTurn`.
    var leavingPage: LeavingPage?
    /// The page in its old colour, over the new one, until the new colour has spread; see `PageColourCover`.
    var colourCover: PageColourCover?
    var shownLook: PageLook?
    /// The same page while the shared code gets its own picture up; see `PagePull`.
    var pageCover: UIView?

    private(set) var currentBookId: Int32 = 0
    private var currentPage: Int32 = 1
    private var currentRegion: Int = 0
    private var currentOptions: PdfRenderOptions = .standard
    private var currentFlowStyle: FlowTypographyStyle = .default
    private var currentOpenedDocument: OpenedBookDocument?
    private weak var currentPdfDocument: PDFDocument? {
        didSet {
            if oldValue !== currentPdfDocument {
                previewTask?.cancel()
                previewTask = nil
                preview = nil
            }
        }
    }
    private var preview: (page: Int32, size: CGSize, options: PdfRenderOptions, image: UIImage)?
    private var previewTask: Task<UIImage?, Never>?
    private var lastRenderSignature: String = ""
    private(set) var pdfLayout: PdfPageRenderer.Layout?
    private var fullPageFrame: CGRect = .zero

    override init(frame: CGRect) {
        super.init(frame: frame)
        setup()
    }

    required init?(coder: NSCoder) {
        super.init(coder: coder)
        setup()
    }

    private func setup() {
        // The page keeps to the band it is given: beside a notebook, a page scrolled past its edge was
        // drawn on under the divider and into the notebook's page.
        clipsToBounds = true
        pdfView.displayMode = .singlePage
        pdfView.displayDirection = .horizontal
        pdfView.usePageViewController(true)
        pdfView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(pdfView)

        scrollView.delegate = self
        scrollView.contentInsetAdjustmentBehavior = .never
        scrollView.minimumZoomScale = 1.0
        scrollView.maximumZoomScale = 4.0
        scrollView.showsVerticalScrollIndicator = true
        scrollView.showsHorizontalScrollIndicator = true
        scrollView.bouncesZoom = true
        scrollView.isHidden = true
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(scrollView)

        imageView.contentMode = .scaleAspectFit
        imageView.clipsToBounds = true
        selectionLayer.fillColor = UIColor.systemBlue.withAlphaComponent(0.28).cgColor
        speechLayer.fillColor = Self.foundGround
        litLayer.fillColor = UIColor.gray.withAlphaComponent(0.5).cgColor
        scrollView.addSubview(imageView)

        flowWebView.isHidden = true
        flowWebView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(flowWebView)

        NSLayoutConstraint.activate([
            pdfView.leadingAnchor.constraint(equalTo: leadingAnchor),
            pdfView.trailingAnchor.constraint(equalTo: trailingAnchor),
            pdfView.topAnchor.constraint(equalTo: topAnchor),
            pdfView.bottomAnchor.constraint(equalTo: bottomAnchor),

            scrollView.leadingAnchor.constraint(equalTo: leadingAnchor),
            scrollView.trailingAnchor.constraint(equalTo: trailingAnchor),
            scrollView.topAnchor.constraint(equalTo: topAnchor),
            scrollView.bottomAnchor.constraint(equalTo: bottomAnchor),

            flowWebView.leadingAnchor.constraint(equalTo: leadingAnchor),
            flowWebView.trailingAnchor.constraint(equalTo: trailingAnchor),
            flowWebView.topAnchor.constraint(equalTo: topAnchor),
            flowWebView.bottomAnchor.constraint(equalTo: bottomAnchor),
        ])

        let tap = UITapGestureRecognizer(target: self, action: #selector(handleTap(_:)))
        tap.cancelsTouchesInView = false
        addGestureRecognizer(tap)
        touchWatch.onTouch = { [weak self] in if $0 != nil { self?.finishMarks() } }
        addGestureRecognizer(touchWatch)
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard let opened = currentOpenedDocument, !bounds.isEmpty else { return }
        // A book's first update can come before the view has a size and so show nothing. A page
        // this view draws itself (cropped, toned, a comic) is then drawn here, at its first layout.
        if scrollView.isHidden {
            let drawnHere: Bool = switch opened {
            case .pdf: currentOptions.needsCustomRender
            case .cbz, .cbr, .djvu: true
            case .flow: false
            }
            if drawnHere {
                pdfView.isHidden = true
                scrollView.isHidden = false
            }
        }
        if !scrollView.isHidden {
            renderCustomIfNeeded(document: opened)
            // Recheck each axis independently. Rounding can leave a width-fitted page
            // a fraction wider than the viewport while its height still needs centering.
            if scrollView.zoomScale == 1 { positionImage(reset: false) }
        }
    }

    func update(
        openedDocument: OpenedBookDocument?,
        bookId: Int32,
        page: Int32,
        regionIndex: Int,
        options: PdfRenderOptions,
        flowStyle: FlowTypographyStyle,
        flowStart: ChapterPlace? = nil,
        flowTarget: FlowWebReaderView.Target? = nil,
        isSyncingPage: inout Bool
    ) {
        if currentPage != page || currentBookId != bookId || currentRegion != regionIndex || currentOptions != options {
            covering?.finish()
        }
        currentOpenedDocument = openedDocument
        if case let .pdf(document) = openedDocument { currentPdfDocument = document }
        else { currentPdfDocument = nil }
        currentBookId = bookId
        currentPage = page
        currentRegion = regionIndex
        currentOptions = options
        currentFlowStyle = flowStyle

        if case let .flow(flowBook) = openedDocument {
            pdfView.isHidden = true
            scrollView.isHidden = true
            flowWebView.isHidden = false
            flowWebView.onTap = onTap
            flowWebView.onSelectionChange = onFlowSelection
            flowWebView.load(
                book: flowBook,
                chapterIndex: max(0, Int(page) - 1),
                cacheKey: "book-\(bookId)",
                style: flowStyle,
                startAt: flowStart?.at,
                startOffset: flowStart?.offset,
                target: flowTarget
            )
            backgroundColor = flowWebView.backgroundColor
            return
        }

        flowWebView.isHidden = true

        let bgColor: UIColor = switch options.background {
        case "night": UIColor(red: 0.09, green: 0.09, blue: 0.09, alpha: 1)
        case "sepia": UIColor(red: 0.96, green: 0.93, blue: 0.86, alpha: 1)
        default: UIColor.white
        }
        backgroundColor = bgColor
        pdfView.backgroundColor = bgColor
        scrollView.backgroundColor = bgColor

        guard !bounds.isEmpty, let openedDocument else { return }

        switch openedDocument {
        case let .pdf(pdfDoc):
            let useCustom = options.needsCustomRender
            pdfView.isHidden = useCustom
            scrollView.isHidden = !useCustom
            if useCustom {
                if pdfLayout?.placements.first?.page.document !== pdfDoc { lastRenderSignature = "" }
                renderCustomIfNeeded(document: openedDocument)
                return
            }
            if pdfView.document !== pdfDoc {
                isSyncingPage = true
                pdfView.autoScales = true
                pdfView.document = pdfDoc
                isSyncingPage = false
            }
            let clamped = max(0, min(pdfDoc.pageCount - 1, Int(page) - 1))
            if let targetPage = pdfDoc.page(at: clamped) {
                let currentIdx = pdfView.currentPage.map { pdfDoc.index(for: $0) } ?? -1
                if currentIdx != clamped {
                    isSyncingPage = true
                    pdfView.go(to: targetPage)
                    pdfView.setNeedsLayout()
                    isSyncingPage = false
                }
            }
        case .cbz, .cbr, .djvu:
            pdfView.isHidden = true
            scrollView.isHidden = false
            renderCustomIfNeeded(document: openedDocument)
        case .flow:
            break
        }
    }

    /// Draw the other side of a pull independently of the live PDFKit view. The main thread
    /// remains free to track the finger even when the page needs cropping and filtering.
    func previewPDF(page: Int32, options: PdfRenderOptions, done: @escaping (UIImage?) -> Void) {
        guard let document = currentPdfDocument, let url = document.documentURL,
              page > 0, page <= document.pageCount, !bounds.isEmpty else { return done(nil) }
        let size = bounds.size, scale = traitCollection.displayScale
        let from = currentPage, originalOptions = currentOptions
        if let preview, preview.page == page, preview.size == size, preview.options == options {
            return done(preview.image)
        }
        previewTask?.cancel()
        let task = Task.detached(priority: .userInitiated) { () -> UIImage? in
            guard !Task.isCancelled, let copy = PDFDocument(url: url),
                  let layout = PdfPageRenderer.layout(document: copy, pageOneBased: Int(page),
                      regionIndex: 0, options: options, viewportSize: size), !Task.isCancelled else { return nil }
            return layout.render(options: options, scale: scale)
        }
        previewTask = task
        Task { @MainActor [weak self] in
            let image = await task.value
            guard let self, !task.isCancelled else { return done(nil) }
            self.previewTask = nil
            guard let image, self.currentPdfDocument === document,
                  self.currentPage == from, self.bounds.size == size, self.currentOptions == originalOptions else {
                return done(nil)
            }
            if options.needsCustomRender { self.preview = (page, size, options, image) }
            done(image)
        }
    }

    private func renderCustomIfNeeded(document: OpenedBookDocument) {
        let size = bounds.size
        guard size.width > 4, size.height > 4 else { return }
        let sig = "\(currentBookId):\(currentPage):\(currentRegion):\(Int(size.width))x\(Int(size.height)):\(currentOptions)"
        if sig == lastRenderSignature, imageView.image != nil, !refreshImage {
            projectCustomFrame()
            return
        }
        pdfLayout = nil
        let rendered: UIImage?
        switch document {
        case let .pdf(pdfDoc):
            pdfLayout = PdfPageRenderer.layout(document: pdfDoc, pageOneBased: Int(currentPage),
                                               regionIndex: currentRegion, options: currentOptions, viewportSize: size)
            // A completed pull can reuse its preview unless the live document adds marks.
            if let preview, preview.page == currentPage, preview.size == size,
               preview.options == currentOptions, currentRegion == 0,
               pdfLayout?.placements.allSatisfy({ $0.page.annotations.isEmpty }) == true {
                rendered = preview.image
            } else {
                rendered = pdfLayout?.render(options: currentOptions, scale: traitCollection.displayScale)
            }
            preview = nil
        case let .cbz(cbz):
            let idx = max(0, min(cbz.pageCount - 1, Int(currentPage) - 1))
            rendered = cbz.image(at: idx).flatMap {
                PdfPageRenderer.render(
                    rasterImage: $0,
                    pageOneBased: Int(currentPage),
                    regionIndex: currentRegion,
                    options: currentOptions,
                    viewportSize: size,
                    scale: traitCollection.displayScale
                )
            }
        case let .cbr(cbr):
            let idx = max(0, min(cbr.pageCount - 1, Int(currentPage) - 1))
            rendered = cbr.image(at: idx).flatMap {
                PdfPageRenderer.render(
                    rasterImage: $0,
                    pageOneBased: Int(currentPage),
                    regionIndex: currentRegion,
                    options: currentOptions,
                    viewportSize: size,
                    scale: traitCollection.displayScale
                )
            }
        case let .djvu(djvu):
            let idx = max(0, min(djvu.pageCount - 1, Int(currentPage) - 1))
            let maxSide = max(size.width, size.height) * traitCollection.displayScale
            rendered = djvu.renderImage(at: idx, maxDimension: max(1400, maxSide)).flatMap {
                PdfPageRenderer.render(
                    rasterImage: $0,
                    pageOneBased: Int(currentPage),
                    regionIndex: currentRegion,
                    options: currentOptions,
                    viewportSize: size,
                    scale: traitCollection.displayScale
                )
            }
        case .flow:
            rendered = nil
        }
        guard let rendered else {
            imageView.image = nil
            fullPageFrame = .zero
            lastRenderSignature = ""
            return
        }

        refreshImage = false
        if lastRenderSignature == sig && rendered.size == imageView.image?.size {
            // A saved mark changed. Keep the reader's scroll position and pinch zoom.
            imageView.image = rendered
            return
        }
        lastRenderSignature = sig
        // Commit the new image and its final viewport together. A curl may snapshot
        // this view before the next layout pass.
        UIView.performWithoutAnimation {
            scrollView.setZoomScale(1, animated: false)
            imageView.image = rendered
            imageView.frame = CGRect(origin: .zero, size: rendered.size)
            scrollView.contentSize = rendered.size
            if let layout = pdfLayout {
                fullPageFrame = layout.placements.first(where: { $0.number == currentPage })?.frame ?? .zero
            } else {
                let regions = PdfPageRenderer.regionRects(for: nil, pageNumber: Int(currentPage), options: currentOptions)
                fullPageFrame = PdfPageRenderer.fullFrame(region: regions[max(0, min(currentRegion, regions.count - 1))],
                                                           size: rendered.size)
            }
            scrollView.layoutIfNeeded()
            positionImage(reset: true)
        }
        projectCustomFrame()
    }

    func invalidateMarks() {
        refreshImage = true
    }

    /// Convert from the visible viewport, including centering, pinch zoom and scrolling.
    func pdfPoints(from start: CGPoint, to end: CGPoint?) -> (page: PDFPage, start: CGPoint, end: CGPoint?)? {
        guard bounds.contains(start) else { return nil }
        if !pdfView.isHidden, let page = pdfView.currentPage {
            let point = pdfView.convert(start, to: page)
            guard page.bounds(for: .cropBox).contains(point) else { return nil }
            return (page, point, end.map { pdfView.convert($0, to: page) })
        }
        let local = imageView.convert(start, from: self)
        guard !scrollView.isHidden, imageView.bounds.contains(local),
              let placement = pdfLayout?.placements.first(where: { $0.frame.contains(local) }) else { return nil }
        let transform = placement.pageToImage.inverted()
        return (placement.page, local.applying(transform), end.map {
            imageView.convert($0, from: self).applying(transform)
        })
    }

    /// What the page is drawn on, and the layers over it with it.
    private var highlightSurface: UIView { scrollView.isHidden ? self : imageView }

    /// Where the words at [target] stand on it now; none when their page is not shown.
    private func project(_ target: PDFTextTarget) -> [CGRect] {
        if !scrollView.isHidden, let placement = pdfLayout?.placements.first(where: { $0.number == target.page }) {
            return target.bounds.map { $0.applying(placement.pageToImage) }
        }
        if !pdfView.isHidden, let page = pdfView.document?.page(at: target.page - 1), page === pdfView.currentPage {
            return target.bounds.map { pdfView.convert($0, from: page) }
        }
        return []
    }

    private func update(_ layer: CAShapeLayer, _ rects: [CGRect]) {
        guard !rects.isEmpty else {
            layer.removeFromSuperlayer()
            layer.path = nil
            return
        }
        let surface = highlightSurface
        let path = CGMutablePath()
        for rect in rects { path.addRect(rect) }
        if layer.superlayer !== surface.layer { surface.layer.addSublayer(layer) }
        layer.frame = surface.bounds
        layer.path = path
    }

    /// Lights the words at [target] up for a moment once their page is at rest: two soft blinks, or one
    /// still wash. It is a layer of its own over the page, so a highlight on them is after it as it was.
    func lightUp(_ target: PDFTextTarget, still: Bool) {
        lighting?.cancel()
        update(litLayer, [])
        let start = DispatchWorkItem { [weak self] in
            guard let self else { return }
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            self.update(self.litLayer, self.project(target))
            self.litLayer.opacity = still ? 1 : 0
            CATransaction.commit()
            if !still {
                let blinks = CAKeyframeAnimation(keyPath: "opacity")
                blinks.values = [0, 1, 0, 1, 0]
                blinks.keyTimes = [0, 0.2, 0.5, 0.7, 1]
                blinks.duration = 1.5
                self.litLayer.add(blinks, forKey: "lit")
            }
            let end = DispatchWorkItem { [weak self] in
                guard let self else { return }
                self.update(self.litLayer, [])
            }
            self.lighting = end
            DispatchQueue.main.asyncAfter(deadline: .now() + (still ? 2 : 1.5), execute: end)
        }
        lighting = start
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35, execute: start)
    }

    /// Draws the mark about to be made on [target] over its words. Asked for before the mark is on the
    /// page: a picture of the page as it is lies over it and is taken away from the first word to the
    /// last, so the mark under it is from the start what it stays.
    func sweepMark(on target: PDFTextTarget) {
        covering?.finish()
        let whole = PDFTextTarget(page: target.page, text: target.text, bounds: PDFTextTarget.joinedByLine(target.bounds), offset: nil)
        let lines = project(whole)
        guard !lines.isEmpty else { return }
        let picture: CGImage?, frame: CGRect
        if scrollView.isHidden {
            frame = lines.reduce(CGRect.null) { $0.union($1) }.insetBy(dx: -16, dy: -16).integral.intersection(bounds)
            picture = pagePicture(of: target.page, in: frame)
        } else {
            frame = imageView.bounds
            picture = imageView.image?.cgImage
        }
        guard let picture, !frame.isEmpty else { return }
        let mask = CAShapeLayer()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        coverLayer.frame = frame
        coverLayer.contents = picture
        coverLayer.mask = mask
        mask.frame = coverLayer.bounds
        highlightSurface.layer.addSublayer(coverLayer)
        CATransaction.commit()
        covering = SweepClock(milliseconds: Int(EpubSweepScriptKt.MARK_SWEEP_MS)) { [weak self] at in
            guard let self else { return }
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            defer { CATransaction.commit() }
            guard at < 1 else {
                self.coverLayer.removeFromSuperlayer()
                self.coverLayer.contents = nil
                self.coverLayer.mask = nil
                self.covering = nil
                return
            }
            let path = CGMutablePath()
            for piece in SweepClock.pieces(of: lines, from: FumihaIosRootKt.markSweptShare(at: at), to: 1) {
                // A mark reaches a little past its words: at their foot, at a line's end, and at a line's
                // start as long as nothing of that line is drawn.
                let past = piece.height * 0.25
                let untouched = lines.contains { $0.minX == piece.minX && $0.minY == piece.minY }
                let top = untouched && piece.minY == lines[0].minY ? past : 0
                path.addRect(CGRect(x: piece.minX - (untouched ? past : 0), y: piece.minY - top,
                                    width: piece.width + past * (untouched ? 2 : 1), height: piece.height + past + top)
                    .offsetBy(dx: -frame.minX, dy: -frame.minY))
            }
            mask.path = path
        }
    }

    /// Makes whatever is being drawn on the page whole.
    func finishSweeps() {
        finishMarks()
        if !flowWebView.isHidden { flowWebView.finishSweeps() }
    }

    private func finishMarks() {
        covering?.finish()
        flowing?.finish()
    }

    /// The line under [speech]. With [flows], as while a book is read aloud, it passes over from the
    /// sentence before; asked for again for the same sentence, it goes on as it is.
    private func showSpeech(_ speech: PDFTextTarget?, flows: Bool, spoken: Bool) {
        let same = speech?.page == speechShown?.page && speech?.text == speechShown?.text && speech?.bounds == speechShown?.bounds
        speechSpoken = spoken
        if !same {
            flowing?.finish()
            let before = speechFlowed ? speechShown : nil
            speechShown = speech
            if flows, let speech, let before {
                speechBefore = before.page == speech.page ? before : nil
                flowing = SweepClock(milliseconds: Int(EpubSweepScriptKt.LINE_FLOW_MS)) { [weak self] at in
                    guard let self else { return }
                    self.speechAt = at
                    if at >= 1 {
                        self.speechBefore = nil
                        self.flowing = nil
                    }
                    CATransaction.begin()
                    CATransaction.setDisableActions(true)
                    self.drawSpeech()
                    CATransaction.commit()
                }
            }
        }
        speechFlowed = flows
        drawSpeech()
    }

    private func drawSpeech() {
        // The sentence read aloud is washed behind its words, as in a flowing book; a place found keeps its ground.
        // The wash is kept dark on a night page, where the words are light.
        var white: CGFloat = 1
        backgroundColor?.getWhite(&white, alpha: nil)
        speechLayer.fillColor = speechSpoken
            ? (UIColor(hexString: SpokenMarkKt.spokenWashHex(night: white < 0.5)) ?? .black).cgColor
            : Self.foundGround
        let now = speechShown.map(project) ?? []
        guard speechAt < 1, !now.isEmpty else { return update(speechLayer, now) }
        let before = speechBefore.map(project) ?? []
        let shares = FumihaIosRootKt.spokenLineShares(at: speechAt, both: !before.isEmpty, ahead: SweepClock.comesAfter(before, now: now))
            .map(\.doubleValue)
        update(speechLayer, SweepClock.pieces(of: before, from: shares[0], to: shares[1])
            + SweepClock.pieces(of: now, from: shares[2], to: shares[3]))
    }

    /// The ground under words a search has led to.
    private static let foundGround = UIColor.systemYellow.withAlphaComponent(0.38).cgColor

    /// The page the system's PDF view shows, drawn anew where it lies in [area] of this view.
    private func pagePicture(of number: Int, in area: CGRect) -> CGImage? {
        guard !area.isEmpty, let page = pdfView.document?.page(at: number - 1), page === pdfView.currentPage else { return nil }
        let box = pdfView.displayBox
        let shown = pdfView.convert(page.bounds(for: box), from: page)
        let size = page.bounds(for: box).applying(page.transform(for: box)).size
        guard size.width > 0, size.height > 0, !shown.isEmpty else { return nil }
        let format = UIGraphicsImageRendererFormat()
        format.scale = traitCollection.displayScale
        format.opaque = true
        return UIGraphicsImageRenderer(bounds: area, format: format).image { renderer in
            let context = renderer.cgContext
            (backgroundColor ?? .white).setFill()
            context.fill(area)
            UIColor.white.setFill()
            context.fill(shown)
            context.translateBy(x: shown.minX, y: shown.maxY)
            context.scaleBy(x: shown.width / size.width, y: -shown.height / size.height)
            page.draw(with: box, to: context)
        }.cgImage
    }

    func showHighlights(selection: PDFTextTarget?, speech: PDFTextTarget?, flows: Bool = false, spoken: Bool = false) {
        let custom = !scrollView.isHidden
        let surface = highlightSurface
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        let rects = selection.map(project) ?? []
        update(selectionLayer, custom || pdfView.currentSelection == nil ? rects : [])
        showSpeech(speech, flows: flows, spoken: spoken)
        if let first = rects.first, let last = rects.last {
            onSelectionEdges?(surface.convert(first, to: self), surface.convert(last, to: self))
        } else {
            onSelectionEdges?(.zero, .zero)
        }
        CATransaction.commit()
    }

    private func projectCustomFrame() {
        guard !scrollView.isHidden, !fullPageFrame.isEmpty else { return }
        let frame = imageView.convert(fullPageFrame, to: self)
        guard !frame.isEmpty, frame.minX.isFinite, frame.minY.isFinite else { return }
        onProjectPage?(Int(currentPage), frame)
    }

    /// Compose measures the gesture against the viewport. Store the result against the whole page.
    func pageRegion(in viewport: CGRect) -> CGRect? {
        let page: CGRect
        if !scrollView.isHidden {
            page = imageView.convert(fullPageFrame, to: self)
        } else if !pdfView.isHidden, let current = pdfView.currentPage {
            page = pdfView.convert(current.bounds(for: .cropBox), from: current)
        } else {
            return nil
        }
        guard !page.isEmpty, !bounds.isEmpty else { return nil }
        let gesture = viewport.applying(CGAffineTransform(scaleX: bounds.width, y: bounds.height))
        let selected = gesture.intersection(page)
        guard !selected.isEmpty else { return nil }
        return CGRect(x: (selected.minX - page.minX) / page.width, y: (selected.minY - page.minY) / page.height,
                      width: selected.width / page.width, height: selected.height / page.height)
    }

    func pan(by delta: CGPoint) {
        guard !scrollView.isHidden else { return }
        let limit = scrollView.contentSize
        let inset = scrollView.contentInset
        let point = scrollView.contentOffset
        scrollView.contentOffset = CGPoint(
            x: max(-inset.left, min(limit.width - bounds.width + inset.right, point.x - delta.x)),
            y: max(-inset.top, min(limit.height - bounds.height + inset.bottom, point.y - delta.y)))
    }

    func viewForZooming(in scrollView: UIScrollView) -> UIView? {
        imageView
    }

    func scrollViewDidZoom(_ scrollView: UIScrollView) {
        centerImage()
        projectCustomFrame()
    }

    private func positionImage(reset: Bool) {
        centerImage()
        let inset = scrollView.contentInset
        var origin = scrollView.contentOffset
        if reset || scrollView.contentSize.width <= bounds.width { origin.x = -inset.left }
        if reset || scrollView.contentSize.height <= bounds.height { origin.y = -inset.top }
        if origin != scrollView.contentOffset { scrollView.setContentOffset(origin, animated: false) }
    }

    private func centerImage() {
        // The scroll view fills this view, so the room it is given is this view's own: taking it
        // from the scroll view before it was laid out gave no room and left the page at the top.
        let size = bounds.size
        let contentSize = scrollView.contentSize
        let offsetX = max(0, (size.width - contentSize.width) * 0.5)
        let offsetY = max(0, (size.height - contentSize.height) * 0.5)
        let inset = UIEdgeInsets(top: offsetY, left: offsetX, bottom: offsetY, right: offsetX)
        if scrollView.contentInset != inset { scrollView.contentInset = inset }
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        projectCustomFrame()
    }

    @objc private func handleTap(_ gesture: UITapGestureRecognizer) {
        guard gesture.state == .ended, bounds.width > 0, bounds.height > 0 else { return }
        onTap?(gesture.location(in: self), bounds.size)
    }
}
