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

    init(state: UiState) {
        self.layout = state.s(path: "r.pdf.layout", default: "page")
        self.zoom = state.s(path: "r.pdf.zoom", default: "fit")
        self.manualZoom = state.i(path: "r.pdf.manual", default: 100)
        self.spread = state.b(path: "r.pdf.spread", default: false)
        self.direction = state.s(path: "r.pdf.direction", default: "ltr")
        self.background = state.readingBackground()
        self.cropMode = state.s(path: "r.pdf.crop", default: "auto")
        self.cropOdd = state.b(path: "r.pdf.odd", default: false)
        self.cropRect = state.s(path: "r.pdf.cropRect", default: "")
        self.cropRectOdd = state.s(path: "r.pdf.cropRectOdd", default: "")
        self.regions = state.strings(path: "r.pdf.regions")
        self.contrast = state.i(path: "r.pdf.contrast", default: 0)
        self.enhance = state.i(path: "r.pdf.enh", default: 0)
        self.bleach = state.i(path: "r.pdf.bleach", default: 0)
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

enum PdfPageRenderer {
    private static let ciContext = CIContext(options: [.useSoftwareRenderer: false])
    private static let cropLock = NSLock()
    private nonisolated(unsafe) static var autoCropCache: [Int: CGRect] = [:]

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
        if let cacheKey {
            cropLock.lock()
            let hit = autoCropCache[cacheKey]
            cropLock.unlock()
            if let hit { return hit }
        }

        let bounds = page.bounds(for: .cropBox)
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
        ctx.translateBy(x: -bounds.minX, y: -bounds.minY)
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

        if let cacheKey {
            cropLock.lock()
            autoCropCache[cacheKey] = result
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

        case "comic":
            let tl = CGRect(x: 0, y: 0, width: 0.52, height: 0.52)
            let tr = CGRect(x: 0.48, y: 0, width: 0.52, height: 0.52)
            let bl = CGRect(x: 0, y: 0.48, width: 0.52, height: 0.52)
            let br = CGRect(x: 0.48, y: 0.48, width: 0.52, height: 0.52)
            return options.direction == "rtl" ? [tr, tl, br, bl] : [tl, tr, bl, br]

        case "custom":
            let parsed = options.regions.compactMap { parseNormalizedRect($0) }
            return parsed.isEmpty ? [full] : parsed

        default:
            return [full]
        }
    }

    static func render(
        document: PDFDocument,
        pageOneBased: Int,
        regionIndex: Int,
        options: PdfRenderOptions,
        viewportSize: CGSize,
        scale: CGFloat = 2.0
    ) -> UIImage? {
        guard viewportSize.width > 4, viewportSize.height > 4 else { return nil }
        let idx = max(0, min(document.pageCount - 1, pageOneBased - 1))
        guard let primary = document.page(at: idx) else { return nil }

        let zoomFactor: CGFloat = switch options.zoom {
        case "manual": max(0.5, min(4.0, CGFloat(options.manualZoom) / 100.0))
        default: 1.0
        }

        let targetImage: UIImage?
        if options.spread, idx + 1 < document.pageCount, let partner = document.page(at: idx + 1) {
            let pages = options.direction == "rtl" ? [partner, primary] : [primary, partner]
            targetImage = renderSpread(pages: pages, viewportSize: viewportSize, zoomFactor: zoomFactor, scale: scale)
        } else {
            let regions = regionRects(for: primary, pageNumber: idx + 1, options: options)
            let safeIdx = max(0, min(regions.count - 1, regionIndex))
            targetImage = renderSingle(
                page: primary,
                region: regions[safeIdx],
                fitWidth: options.zoom == "width",
                viewportSize: viewportSize,
                zoomFactor: zoomFactor,
                scale: scale
            )
        }

        guard let baseImage = targetImage else { return nil }
        return applyFilters(to: baseImage, options: options)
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
        let scaled = UIGraphicsImageRenderer(size: outSize, format: format).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: outSize))
            UIImage(cgImage: croppedCg).draw(in: CGRect(origin: .zero, size: outSize))
        }
        return applyFilters(to: scaled, options: options)
    }

    private static func renderSingle(
        page: PDFPage,
        region: CGRect,
        fitWidth: Bool,
        viewportSize: CGSize,
        zoomFactor: CGFloat,
        scale: CGFloat
    ) -> UIImage? {
        let box = page.bounds(for: .cropBox)
        let regionWidthPt = max(1, box.width * region.width)
        let regionHeightPt = max(1, box.height * region.height)

        let baseWidth: CGFloat
        let baseHeight: CGFloat
        if fitWidth {
            baseWidth = viewportSize.width * zoomFactor
            baseHeight = baseWidth * (regionHeightPt / regionWidthPt)
        } else {
            let fitScale = min(viewportSize.width / regionWidthPt, viewportSize.height / regionHeightPt)
            baseWidth = regionWidthPt * fitScale * zoomFactor
            baseHeight = regionHeightPt * fitScale * zoomFactor
        }

        let size = CGSize(width: max(1, baseWidth.rounded()), height: max(1, baseHeight.rounded()))
        let format = UIGraphicsImageRendererFormat()
        format.scale = min(scale, 2.5)
        format.opaque = true
        return UIGraphicsImageRenderer(size: size, format: format).image { rendererCtx in
            let ctx = rendererCtx.cgContext
            ctx.setFillColor(UIColor.white.cgColor)
            ctx.fill(CGRect(origin: .zero, size: size))

            // CoreGraphics Y runs bottom-up while normalized region.minY runs top-down.
            let cropOriginX = box.minX + region.minX * box.width
            let cropOriginY = box.minY + (1.0 - region.maxY) * box.height
            ctx.saveGState()
            ctx.translateBy(x: 0, y: size.height)
            ctx.scaleBy(x: size.width / regionWidthPt, y: -(size.height / regionHeightPt))
            ctx.translateBy(x: -cropOriginX, y: -cropOriginY)
            page.draw(with: .cropBox, to: ctx)
            ctx.restoreGState()
        }
    }

    private static func renderSpread(
        pages: [PDFPage],
        viewportSize: CGSize,
        zoomFactor: CGFloat,
        scale: CGFloat
    ) -> UIImage? {
        let boxes = pages.map { $0.bounds(for: .cropBox) }
        let totalW = boxes.reduce(0) { $0 + max(1, $1.width) }
        let maxH = boxes.map { max(1, $0.height) }.max() ?? 1
        let fitScale = min(viewportSize.width / totalW, viewportSize.height / maxH) * zoomFactor
        let size = CGSize(width: max(1, (totalW * fitScale).rounded()), height: max(1, (maxH * fitScale).rounded()))

        let format = UIGraphicsImageRendererFormat()
        format.scale = min(scale, 2.0)
        format.opaque = true
        return UIGraphicsImageRenderer(size: size, format: format).image { rendererCtx in
            let ctx = rendererCtx.cgContext
            ctx.setFillColor(UIColor.white.cgColor)
            ctx.fill(CGRect(origin: .zero, size: size))

            var xOffset: CGFloat = 0
            for (page, box) in zip(pages, boxes) {
                let drawW = box.width * fitScale
                let drawH = box.height * fitScale
                let yOffset = (size.height - drawH) * 0.5
                ctx.saveGState()
                ctx.clip(to: CGRect(x: xOffset, y: yOffset, width: drawW, height: drawH))
                ctx.translateBy(x: xOffset, y: yOffset + drawH)
                ctx.scaleBy(x: fitScale, y: -fitScale)
                ctx.translateBy(x: -box.minX, y: -box.minY)
                page.draw(with: .cropBox, to: ctx)
                ctx.restoreGState()
                xOffset += drawW
            }
        }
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
            let sepia = CIFilter.sepiaTone()
            sepia.inputImage = output
            sepia.intensity = 0.36
            if let filtered = sepia.outputImage { output = filtered }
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

final class ReaderPageHostView: UIView, UIScrollViewDelegate {
    let pdfView = ReaderPDFView()
    private let scrollView = UIScrollView()
    private let imageView = UIImageView()
    let flowWebView = FlowWebReaderView()

    var onTap: ((CGPoint, CGSize) -> Void)? {
        didSet {
            flowWebView.onTap = onTap
        }
    }
    var onFlowSelection: ((String, CGRect) -> Void)? {
        didSet {
            flowWebView.onSelectionChange = onFlowSelection
        }
    }
    var onProjectPage: ((Int, CGRect) -> Void)?

    private var currentBookId: Int32 = 0
    private var currentPage: Int32 = 1
    private var currentRegion: Int = 0
    private var currentOptions: PdfRenderOptions = .standard
    private var currentFlowStyle: FlowTypographyStyle = .default
    private var currentOpenedDocument: OpenedBookDocument?
    private weak var currentPdfDocument: PDFDocument?
    private var lastRenderSignature: String = ""

    override init(frame: CGRect) {
        super.init(frame: frame)
        setup()
    }

    required init?(coder: NSCoder) {
        super.init(coder: coder)
        setup()
    }

    private func setup() {
        pdfView.displayMode = .singlePage
        pdfView.displayDirection = .horizontal
        pdfView.usePageViewController(true)
        pdfView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(pdfView)

        scrollView.delegate = self
        scrollView.minimumZoomScale = 1.0
        scrollView.maximumZoomScale = 4.0
        scrollView.showsVerticalScrollIndicator = true
        scrollView.showsHorizontalScrollIndicator = true
        scrollView.bouncesZoom = true
        scrollView.isHidden = true
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(scrollView)

        imageView.contentMode = .scaleAspectFit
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
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        if !scrollView.isHidden, let opened = currentOpenedDocument {
            renderCustomIfNeeded(document: opened)
        }
    }

    func update(
        openedDocument: OpenedBookDocument?,
        bookId: Int32,
        page: Int32,
        regionIndex: Int,
        options: PdfRenderOptions,
        flowStyle: FlowTypographyStyle,
        isSyncingPage: inout Bool
    ) {
        currentOpenedDocument = openedDocument
        currentBookId = bookId
        currentPage = page
        currentRegion = regionIndex
        currentOptions = options
        currentFlowStyle = flowStyle

        if case let .flow(flowBook) = openedDocument {
            currentPdfDocument = nil
            pdfView.isHidden = true
            scrollView.isHidden = true
            flowWebView.isHidden = false
            flowWebView.onTap = onTap
            flowWebView.onSelectionChange = onFlowSelection
            let style = FlowTypographyStyle(
                fontSize: flowStyle.fontSize,
                fontFamily: flowStyle.fontFamily,
                fontWeight: flowStyle.fontWeight,
                lineHeight: flowStyle.lineHeight,
                margin: flowStyle.margin,
                align: flowStyle.align,
                hyphenate: flowStyle.hyphenate,
                indent: flowStyle.indent,
                paragraphSpacing: flowStyle.paragraphSpacing,
                letterSpacing: flowStyle.letterSpacing,
                ignorePublisher: flowStyle.ignorePublisher,
                background: flowStyle.background,
                night: flowStyle.night,
                verticalRTL: flowBook.isVerticalRTL
            )
            flowWebView.load(
                book: flowBook,
                chapterIndex: max(0, Int(page) - 1),
                cacheKey: "book-\(bookId)",
                style: style
            )
            backgroundColor = flowWebView.backgroundColor
            return
        }

        flowWebView.isHidden = true

        let bgColor: UIColor = switch options.background {
        case "night": UIColor(red: 0.09, green: 0.09, blue: 0.09, alpha: 1)
        case "sepia": UIColor(red: 0.96, green: 0.93, blue: 0.86, alpha: 1)
        default: UIColor(red: 0.97, green: 0.96, blue: 0.93, alpha: 1)
        }
        backgroundColor = bgColor
        pdfView.backgroundColor = bgColor
        scrollView.backgroundColor = bgColor

        guard !bounds.isEmpty, let openedDocument else { return }

        switch openedDocument {
        case let .pdf(pdfDoc):
            currentPdfDocument = pdfDoc
            let useCustom = options.needsCustomRender
            pdfView.isHidden = useCustom
            scrollView.isHidden = !useCustom
            if useCustom {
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
        case .cbz, .djvu:
            currentPdfDocument = nil
            pdfView.isHidden = true
            scrollView.isHidden = false
            renderCustomIfNeeded(document: openedDocument)
        case .flow:
            break
        }
    }

    private func renderCustomIfNeeded(document: OpenedBookDocument) {
        let size = bounds.size
        guard size.width > 4, size.height > 4 else { return }
        let sig = "\(currentBookId):\(currentPage):\(currentRegion):\(Int(size.width))x\(Int(size.height)):\(currentOptions)"
        if sig == lastRenderSignature, imageView.image != nil {
            projectCustomFrame()
            return
        }
        lastRenderSignature = sig

        let rendered: UIImage?
        switch document {
        case let .pdf(pdfDoc):
            rendered = PdfPageRenderer.render(
                document: pdfDoc,
                pageOneBased: Int(currentPage),
                regionIndex: currentRegion,
                options: currentOptions,
                viewportSize: size,
                scale: traitCollection.displayScale
            )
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
        guard let rendered else { return }

        scrollView.setZoomScale(1.0, animated: false)
        imageView.image = rendered

        let contentW = max(rendered.size.width, size.width)
        let contentH = max(rendered.size.height, size.height)
        imageView.frame = CGRect(
            x: max(0, (size.width - rendered.size.width) * 0.5),
            y: max(0, (size.height - rendered.size.height) * 0.5),
            width: rendered.size.width,
            height: rendered.size.height
        )
        scrollView.contentSize = CGSize(width: max(contentW, imageView.frame.maxX), height: max(contentH, imageView.frame.maxY))
        projectCustomFrame()
    }

    private func projectCustomFrame() {
        let frameInSelf = convert(imageView.frame, from: scrollView)
        guard !frameInSelf.isEmpty, frameInSelf.minX.isFinite, frameInSelf.minY.isFinite else { return }
        onProjectPage?(Int(currentPage), frameInSelf)
    }

    func viewForZooming(in scrollView: UIScrollView) -> UIView? {
        imageView
    }

    func scrollViewDidZoom(_ scrollView: UIScrollView) {
        let size = scrollView.bounds.size
        let contentSize = scrollView.contentSize
        let offsetX = max(0, (size.width - contentSize.width) * 0.5)
        let offsetY = max(0, (size.height - contentSize.height) * 0.5)
        scrollView.contentInset = UIEdgeInsets(top: offsetY, left: offsetX, bottom: offsetY, right: offsetX)
        projectCustomFrame()
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        projectCustomFrame()
    }

    @objc private func handleTap(_ gesture: UITapGestureRecognizer) {
        guard gesture.state == .ended, bounds.width > 0, bounds.height > 0 else { return }
        onTap?(gesture.location(in: self), bounds.size)
    }
}
