import Foundation
import FumihaKit
import PDFKit
import UIKit
import Vision

struct PageWords: Codable, Sendable {
    struct Word: Codable, Sendable {
        let range: NSRange
        let box: CGRect
    }

    struct Line: Codable, Sendable {
        let text: String
        /// Normalized to the displayed crop box, with Vision's lower-left origin.
        let box: CGRect
        // Older ocr-v1 caches only have line rectangles. Their text stays selectable as a line.
        var words: [Word]? = nil

        /// The words with the ones Vision gave no box for put back. It recognises a short word and
        /// now and then cannot say where it stands; left out, it could not be selected or marked.
        /// It stands between its neighbours, or between one of them and the end of the line.
        var wordsWithGapsFilled: [Word] {
            let known = (words ?? []).filter { $0.range.location >= 0 && NSMaxRange($0.range) <= text.utf16.count }
                .sorted { $0.range.location < $1.range.location }
            guard !known.isEmpty else { return words ?? [] }
            var filled: [Word] = []
            var from = 0
            var left = box.minX
            func fill(to end: Int, right: CGFloat) {
                guard end > from, right > left else { return }
                let gap = NSRange(location: from, length: end - from)
                let missing = (text as NSString).substring(with: gap)
                guard missing.unicodeScalars.contains(where: CharacterSet.alphanumerics.contains) else { return }
                let trimmed = missing.trimmingCharacters(in: .whitespaces)
                let range = (text as NSString).range(of: trimmed, options: .literal, range: gap)
                filled.append(Word(range: range, box: CGRect(x: left, y: box.minY, width: right - left, height: box.height)))
            }
            for word in known {
                fill(to: word.range.location, right: word.box.minX)
                filled.append(word)
                from = NSMaxRange(word.range)
                left = word.box.maxX
            }
            fill(to: text.utf16.count, right: box.maxX)
            return filled
        }
    }

    let text: String
    let lines: [Line]
    let recognized: Bool

    /// Ranges in Vision results are relative to the individual line, including in split scans.
    func fragments(on page: PDFPage) -> [(range: NSRange, rect: CGRect)] {
        let transform = page.transform(for: .cropBox)
        let displayed = page.bounds(for: .cropBox).applying(transform)
        let inverse = transform.inverted()
        var offset = 0
        var output: [(NSRange, CGRect)] = []
        for line in lines {
            let length = line.text.utf16.count
            defer { offset += length + 1 }
            let words = line.wordsWithGapsFilled
            let fragments = words.isEmpty ? [Word(range: NSRange(location: 0, length: length), box: line.box)] : words
            for fragment in fragments {
                let range = fragment.range
                guard range.location >= 0, range.length > 0, range.location <= length,
                      range.length <= length - range.location else { continue }
                let normalized = fragment.box.intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
                guard !normalized.isEmpty else { continue }
                let rect = CGRect(x: displayed.minX + normalized.minX * displayed.width,
                                  y: displayed.minY + normalized.minY * displayed.height,
                                  width: normalized.width * displayed.width, height: normalized.height * displayed.height)
                output.append((NSRange(location: offset + range.location, length: range.length), rect.applying(inverse)))
            }
        }
        return output
    }

    func selection(on page: PDFPage, number: Int, start: CGPoint, end: CGPoint?) -> PDFTextTarget? {
        let items = fragments(on: page)
        func distance(_ p: CGPoint, _ rect: CGRect) -> CGFloat {
            hypot(max(0, rect.minX - p.x, p.x - rect.maxX), max(0, rect.minY - p.y, p.y - rect.maxY))
        }
        func closest(_ p: CGPoint) -> Int? {
            items.indices.min { distance(p, items[$0].rect) < distance(p, items[$1].rect) }
        }
        guard let first = closest(start), distance(start, items[first].rect) <= 6 else { return nil }
        let last = end.flatMap(closest) ?? first
        let indices = min(first, last)...max(first, last)
        let range = NSUnionRange(items[indices.lowerBound].range, items[indices.upperBound].range)
        guard NSMaxRange(range) <= text.utf16.count else { return nil }
        return PDFTextTarget(page: number, text: (text as NSString).substring(with: range),
                             bounds: items[indices].map(\.rect), offset: range.location, scan: self)
    }

    init(embedded text: String) {
        self.text = text
        lines = []
        recognized = false
    }

    init(lines: [Line]) {
        self.lines = lines
        text = lines.map(\.text).joined(separator: "\n")
        recognized = true
    }
}

protocol BookTextReading: AnyObject, Sendable {
    func read(_ number: Int, recognizeIfNeeded: Bool) async throws -> PageWords
}

extension BookTextReading {
    func read(_ number: Int) async throws -> PageWords {
        try await read(number, recognizeIfNeeded: true)
    }
}

final class StaticBookTextSource: BookTextReading, @unchecked Sendable {
    private let pageProvider: @MainActor (Int) -> String

    init(pageProvider: @escaping @MainActor (Int) -> String) {
        self.pageProvider = pageProvider
    }

    func read(_ number: Int, recognizeIfNeeded: Bool) async throws -> PageWords {
        let text = await pageProvider(number)
        return PageWords(embedded: text)
    }
}

/// Use a separate PDFKit document on a serial executor. The visible PDFView stays on the main actor.
actor PDFTextSource: BookTextReading {
    enum Outcome { case cached, recognized, empty }

    let url: URL
    private var document: PDFDocument?
    private var cache: URL { url.deletingLastPathComponent().appending(path: "ocr-v1") }

    init(url: URL) { self.url = url }

    private func page(_ number: Int) throws -> PDFPage {
        if document == nil { document = PDFDocument(url: url) }
        guard number > 0, let page = document?.page(at: number - 1) else { throw BookError.unreadable }
        return page
    }

    func cachedWords(_ number: Int) -> PageWords? {
        cached(number)
    }

    private func cached(_ number: Int) -> PageWords? {
        guard let data = try? Data(contentsOf: cache.appending(path: "\(number).json")) else { return nil }
        return try? JSONDecoder().decode(PageWords.self, from: data)
    }

    /// Converts embedded PDFKit line/word selections or cached Vision OCR lines into top-left crop-box
    /// page coordinates matching shared [snapMarkToPdfTextLines].
    nonisolated static func textLayoutSnapshot(for page: PDFPage, ocrWords: PageWords?) -> IosPdfTextLayoutSnapshot? {
        let transform = page.transform(for: .cropBox)
        let displayed = page.bounds(for: .cropBox).applying(transform)
        let pageW = Float(displayed.width)
        let pageH = Float(displayed.height)
        guard pageW > 0, pageH > 0 else { return nil }

        func toTopLeft(_ rect: CGRect) -> IosPdfTextBox? {
            guard !rect.isNull, !rect.isEmpty else { return nil }
            let transformed = rect.applying(transform)
            let left = Float(transformed.minX - displayed.minX)
            let right = Float(transformed.maxX - displayed.minX)
            let top = Float(displayed.maxY - transformed.maxY)
            let bottom = Float(displayed.maxY - transformed.minY)
            guard right > left, bottom > top else { return nil }
            return IosPdfTextBox(left: left, top: top, right: right, bottom: bottom)
        }

        if let ocrWords, ocrWords.recognized, !ocrWords.lines.isEmpty {
            let lines: [IosPdfTextLineSnapshot] = ocrWords.lines.compactMap { line in
                let lineNorm = line.box.intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
                guard !lineNorm.isEmpty else { return nil }
                let lineBox = IosPdfTextBox(
                    left: Float(lineNorm.minX) * pageW,
                    top: Float(1.0 - lineNorm.maxY) * pageH,
                    right: Float(lineNorm.maxX) * pageW,
                    bottom: Float(1.0 - lineNorm.minY) * pageH
                )
                let wordBoxes: [IosPdfTextBox] = (line.words ?? []).compactMap { word in
                    let wNorm = word.box.intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
                    guard !wNorm.isEmpty else { return nil }
                    return IosPdfTextBox(
                        left: Float(wNorm.minX) * pageW,
                        top: Float(1.0 - wNorm.maxY) * pageH,
                        right: Float(wNorm.maxX) * pageW,
                        bottom: Float(1.0 - wNorm.minY) * pageH
                    )
                }
                return IosPdfTextLineSnapshot(bounds: lineBox, words: wordBoxes, text: line.text)
            }
            return lines.isEmpty ? nil : IosPdfTextLayoutSnapshot(pageWidth: pageW, pageHeight: pageH, lines: lines)
        }

        guard let fullSelection = page.selection(for: page.bounds(for: .cropBox)) else { return nil }
        let rawText = page.string as NSString?
        let lineSelections = fullSelection.selectionsByLine()
        var lines: [IosPdfTextLineSnapshot] = []
        lines.reserveCapacity(lineSelections.count)
        for lineSel in lineSelections {
            guard let lineBox = toTopLeft(lineSel.bounds(for: page)) else { continue }
            var wordBoxes: [IosPdfTextBox] = []
            if let rawText {
                let rangeCount = lineSel.numberOfTextRanges(on: page)
                for idx in 0..<rangeCount {
                    let nsRange = lineSel.range(at: idx, on: page)
                    guard nsRange.location != NSNotFound, nsRange.length > 0, NSMaxRange(nsRange) <= rawText.length else { continue }
                    rawText.enumerateSubstrings(in: nsRange, options: [.byWords, .substringNotRequired]) { _, wordRange, _, _ in
                        if let wordSel = page.selection(for: wordRange),
                           let wordBox = toTopLeft(wordSel.bounds(for: page)) {
                            wordBoxes.append(wordBox)
                        }
                    }
                }
            }
            let lineText = (lineSel.string ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            lines.append(IosPdfTextLineSnapshot(bounds: lineBox, words: wordBoxes, text: lineText))
        }
        return lines.isEmpty ? nil : IosPdfTextLayoutSnapshot(pageWidth: pageW, pageHeight: pageH, lines: lines)
    }

    struct DetectedPageFigure: Sendable {
        let left: Float
        let top: Float
        let right: Float
        let bottom: Float
    }

    /// Detects non-text graphic figure regions on [page] after masking out [textBoxes],
    /// matching Android's `PdfFigures.kt` 4x4 tile connected-components detector.
    nonisolated static func findFigures(
        on page: PDFPage,
        textBoxes: [IosPdfTextBox],
        pageWidth: CGFloat,
        pageHeight: CGFloat
    ) -> [DetectedPageFigure] {
        guard pageWidth > 0, pageHeight > 0 else { return [] }
        let scale = min(1.0, 384.0 / max(pageWidth, pageHeight))
        let width = max(1, Int((pageWidth * scale).rounded()))
        let height = max(1, Int((pageHeight * scale).rounded()))
        let thumb = page.thumbnail(of: CGSize(width: width, height: height), for: .cropBox)
        guard let cg = thumb.cgImage else { return [] }
        var pixels = [UInt8](repeating: 255, count: width * height)
        let ok: Bool = pixels.withUnsafeMutableBytes { raw in
            guard let base = raw.baseAddress,
                  let ctx = CGContext(
                    data: base,
                    width: width,
                    height: height,
                    bitsPerComponent: 8,
                    bytesPerRow: width,
                    space: CGColorSpaceCreateDeviceGray(),
                    bitmapInfo: CGImageAlphaInfo.none.rawValue
                  ) else { return false }
            ctx.setFillColor(gray: 1, alpha: 1)
            ctx.fill(CGRect(x: 0, y: 0, width: width, height: height))
            ctx.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))
            return true
        }
        guard ok else { return [] }

        let sx = Double(width) / Double(pageWidth)
        let sy = Double(height) / Double(pageHeight)
        for box in textBoxes {
            let left = max(0, min(width, Int(floor(Double(box.left) * sx)) - 2))
            let right = max(left, min(width, Int(ceil(Double(box.right) * sx)) + 2))
            let top = max(0, min(height, Int(floor(Double(box.top) * sy)) - 2))
            let bottom = max(top, min(height, Int(ceil(Double(box.bottom) * sy)) + 2))
            for y in top..<bottom {
                let rowStart = y * width
                for x in left..<right {
                    pixels[rowStart + x] = 255
                }
            }
        }

        let tile = 4
        let columns = (width + tile - 1) / tile
        let rows = (height + tile - 1) / tile
        guard width > tile * 2, height > tile * 2, columns > 0, rows > 0 else { return [] }
        var occupied = [Bool](repeating: false, count: columns * rows)
        for y in tile..<(height - tile) {
            let row = y * width
            let tileRow = (y / tile) * columns
            for x in tile..<(width - tile) {
                if pixels[row + x] < 185 {
                    occupied[tileRow + x / tile] = true
                }
            }
        }

        var queue = [Int](repeating: 0, count: occupied.count)
        var figures: [DetectedPageFigure] = []
        for start in occupied.indices where occupied[start] {
            var read = 0
            var end = 1
            queue[0] = start
            occupied[start] = false
            var left = columns
            var right = 0
            var top = rows
            var bottom = 0
            while read < end {
                let index = queue[read]
                read += 1
                let x = index % columns
                let y = index / columns
                left = min(left, x)
                right = max(right, x + 1)
                top = min(top, y)
                bottom = max(bottom, y + 1)
                for ny in max(0, y - 1)...min(rows - 1, y + 1) {
                    for nx in max(0, x - 1)...min(columns - 1, x + 1) {
                        let neighbor = ny * columns + nx
                        guard occupied[neighbor] else { continue }
                        occupied[neighbor] = false
                        queue[end] = neighbor
                        end += 1
                    }
                }
            }
            let spanX = right - left
            let spanY = bottom - top
            if spanX < max(5, columns / 10) || spanY < 4 || end < 12 { continue }
            if !textBoxes.isEmpty && Double(spanX * spanY) > Double(columns * rows) * 0.72 { continue }
            figures.append(DetectedPageFigure(
                left: Float(max(0, left * tile - tile)) / Float(sx),
                top: Float(max(0, top * tile - tile)) / Float(sy),
                right: Float(min(width, right * tile + tile)) / Float(sx),
                bottom: Float(min(height, bottom * tile + tile)) / Float(sy)
            ))
        }
        return figures
    }

    nonisolated static func renderFigureCrop(for page: PDFPage, box: CGRect) -> Data? {
        let displayed = page.bounds(for: .cropBox).applying(page.transform(for: .cropBox))
        guard displayed.width > 0, displayed.height > 0, box.width > 0, box.height > 0 else { return nil }
        let scale = min(3.0, max(1.0, 960.0 / max(displayed.width, displayed.height)))
        let thumb = page.thumbnail(
            of: CGSize(width: max(1, (displayed.width * scale).rounded()), height: max(1, (displayed.height * scale).rounded())),
            for: .cropBox
        )
        guard let cg = thumb.cgImage else { return nil }
        let cw = CGFloat(cg.width)
        let ch = CGFloat(cg.height)
        let sx = cw / displayed.width
        let sy = ch / displayed.height
        let cropRect = CGRect(
            x: (box.minX * sx).rounded(.down),
            y: (box.minY * sy).rounded(.down),
            width: max(1, (box.width * sx).rounded(.up)),
            height: max(1, (box.height * sy).rounded(.up))
        ).intersection(CGRect(x: 0, y: 0, width: cw, height: ch))
        guard !cropRect.isEmpty, let cropped = cg.cropping(to: cropRect) else { return nil }
        return UIImage(cgImage: cropped).pngData()
    }

    func coverage() throws -> [Int] {
        guard FileManager.default.fileExists(atPath: cache.path) else { return [] }
        return try FileManager.default.contentsOfDirectory(at: cache, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "json" }
            .compactMap { Int($0.deletingPathExtension().lastPathComponent) }
            .filter { cached($0)?.text.isEmpty == false }
            .sorted()
    }

    func preview(_ number: Int) throws -> Data? {
        try page(number).thumbnail(of: CGSize(width: 420, height: 560), for: .cropBox).jpegData(compressionQuality: 0.75)
    }

    func read(_ number: Int, recognizeIfNeeded: Bool = true) throws -> PageWords {
        try Task.checkCancellation()
        if let words = cached(number) { return words }
        let page = try page(number)
        let text = page.string?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !text.isEmpty || !recognizeIfNeeded { return PageWords(embedded: text) }
        return try recognize(page, number, mode: "AUTO", division: 50)
    }

    func scan(_ number: Int, mode: String, division: Int, force: Bool) throws -> Outcome {
        try Task.checkCancellation()
        let page = try page(number)
        if !force && mode == "AUTO" {
            if cached(number) != nil || page.string?.contains(where: { !$0.isWhitespace }) == true { return .cached }
        }
        return try recognize(page, number, mode: mode, division: division).text.isEmpty ? .empty : .recognized
    }

    private func recognize(_ page: PDFPage, _ number: Int, mode: String, division: Int) throws -> PageWords {
        let image = try Self.render(page)
        let split: CGFloat? = switch mode {
        case "SPREAD": CGFloat(min(80, max(20, division))) / 100
        case "SINGLE": nil
        default: Self.gutter(image)
        }
        let regions = split.map { [CGRect(x: 0, y: 0, width: $0, height: 1),
                                   CGRect(x: $0, y: 0, width: 1 - $0, height: 1)] } ?? [CGRect(x: 0, y: 0, width: 1, height: 1)]
        var lines: [PageWords.Line] = []
        for region in regions {
            try Task.checkCancellation()
            guard let crop = image.cropping(to: region.applying(CGAffineTransform(
                scaleX: CGFloat(image.width), y: CGFloat(image.height)
            ))) else { throw BookError.unreadable }
            let request = VNRecognizeTextRequest()
            request.recognitionLevel = .accurate
            request.usesLanguageCorrection = true
            request.automaticallyDetectsLanguage = true
            let supported = try request.supportedRecognitionLanguages()
            let preferred = Locale.preferredLanguages + ["tr-TR", "en-US", "ja-JP"]
            var languages: [String] = []
            for language in preferred {
                let code = language.prefix(2)
                if let match = supported.first(where: { $0.hasPrefix(code) }), !languages.contains(match) {
                    languages.append(match)
                }
            }
            if !languages.isEmpty { request.recognitionLanguages = languages }
            try VNImageRequestHandler(cgImage: crop).perform([request])
            for observation in request.results ?? [] {
                guard let candidate = observation.topCandidates(1).first, !candidate.string.isEmpty else { continue }
                let value = candidate.string
                func onPage(_ box: CGRect) -> CGRect {
                    CGRect(x: region.minX + box.minX * region.width, y: region.minY + box.minY * region.height,
                           width: box.width * region.width, height: box.height * region.height)
                }
                var words: [PageWords.Word] = []
                for range in Self.wordRanges(in: value) {
                    guard let rect = try? candidate.boundingBox(for: range), !rect.boundingBox.isEmpty else { continue }
                    words.append(.init(range: NSRange(range, in: value), box: onPage(rect.boundingBox)))
                }
                lines.append(.init(text: value, box: onPage(observation.boundingBox), words: words.isEmpty ? nil : words))
            }
        }
        try Task.checkCancellation()
        let repairedLines = Self.repairRecognizedLines(lines, automaton: Self.bundledTurkishAutomaton)
        let words = PageWords(lines: repairedLines)
        try FileManager.default.createDirectory(at: cache, withIntermediateDirectories: true)
        try JSONEncoder().encode(words).write(to: cache.appending(path: "\(number).json"), options: .atomic)
        return words
    }

    private nonisolated(unsafe) static let bundledTurkishAutomaton: TurkishWordAutomaton? = {
        guard let url = Bundle.main.url(forResource: "tr", withExtension: "dawg") else { return nil }
        return FumihaIosRootKt.loadTurkishOcrAutomatonFromFile(path: url.path)
    }()

    static func repairRecognizedLines(_ lines: [PageWords.Line], automaton: TurkishWordAutomaton? = nil) -> [PageWords.Line] {
        let rawTexts = lines.map(\.text)
        guard FumihaIosRootKt.looksLikeTurkishOcr(lines: rawTexts) else { return lines }
        let fixedTexts = FumihaIosRootKt.repairTurkishOcrLines(lines: rawTexts, automaton: automaton)
        guard fixedTexts.count == lines.count else { return lines }
        return zip(lines, fixedTexts).map { line, repaired in
            guard repaired != line.text else { return line }
            guard let oldWords = line.words, !oldWords.isEmpty else {
                return PageWords.Line(text: repaired, box: line.box, words: line.words)
            }
            let newRanges = Self.wordRanges(in: repaired)
            let updatedWords: [PageWords.Word]
            if newRanges.count == oldWords.count {
                updatedWords = zip(newRanges, oldWords).map { range, oldWord in
                    PageWords.Word(range: NSRange(range, in: repaired), box: oldWord.box)
                }
            } else {
                updatedWords = newRanges.map { range in
                    PageWords.Word(range: NSRange(range, in: repaired), box: line.box)
                }
            }
            return PageWords.Line(text: repaired, box: line.box, words: updatedWords)
        }
    }

    private static func wordRanges(in value: String) -> [Range<String.Index>] {
        var ranges: [Range<String.Index>] = []
        value.enumerateSubstrings(in: value.startIndex..., options: [.byWords, .substringNotRequired]) { _, range, _, _ in
            ranges.append(range)
        }
        return ranges
    }

    private static func render(_ page: PDFPage) throws -> CGImage {
        let box = page.bounds(for: .cropBox)
        let rotated = page.rotation % 180 != 0
        let width = rotated ? box.height : box.width
        let height = rotated ? box.width : box.height
        guard width > 0, height > 0, width.isFinite, height.isFinite else { throw BookError.unreadable }
        let scale = 2400 / max(width, height)
        guard let context = CGContext(data: nil, width: Int(width * scale), height: Int(height * scale),
                                      bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpaceCreateDeviceGray(),
                                      bitmapInfo: CGImageAlphaInfo.none.rawValue) else { throw BookError.unreadable }
        context.setFillColor(gray: 1, alpha: 1)
        context.fill(CGRect(x: 0, y: 0, width: context.width, height: context.height))
        context.scaleBy(x: scale, y: scale)
        page.draw(with: .cropBox, to: context)
        guard let image = context.makeImage() else { throw BookError.unreadable }
        return image
    }

    /// A wide page is a spread only when both sides carry print and there is a clear gutter.
    static func gutter(_ image: CGImage) -> CGFloat? {
        guard image.width * 100 >= image.height * 115,
              let context = CGContext(data: nil, width: 180, height: 120, bitsPerComponent: 8, bytesPerRow: 180,
                                      space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue),
              let pixels = context.data?.assumingMemoryBound(to: UInt8.self) else { return nil }
        context.draw(image, in: CGRect(x: 0, y: 0, width: 180, height: 120))
        var ink = [Int](repeating: 0, count: 180)
        for y in 12..<108 {
            for x in 0..<180 where pixels[y * 180 + x] < 170 { ink[x] += 1 }
        }
        let flank = Double(min(ink[25...60].reduce(0, +), ink[119...154].reduce(0, +))) / 36
        guard flank >= 2 else { return nil }
        func gap(_ x: Int) -> Double { Double(ink[x-1] + ink[x] + ink[x+1]) / 3 }
        func cost(_ x: Int) -> Double { gap(x) + Double(abs(x - 90)) * 0.035 }
        guard let x = (66...114).min(by: { cost($0) < cost($1) }), gap(x) < flank * 0.35 else { return nil }
        return CGFloat(x) / 180
    }
}
