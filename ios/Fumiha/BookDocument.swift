import CoreGraphics
import Foundation
import FumihaKit
import os
import PDFKit
import UIKit

/// Book-open timings in milliseconds since boot, so the gap between two lines is a subtraction.
enum OpenLog {
    private static let log = Logger(
        subsystem: Bundle.main.bundleIdentifier ?? "io.github.zaryob.fumiha",
        category: "Open"
    )

    static func mark(_ step: String) {
        let time = String(format: "%.3f", Double(DispatchTime.now().uptimeNanoseconds) / 1_000_000)
        log.debug("\(step, privacy: .public) t=\(time, privacy: .public)")
    }
}

struct FlowChapter: Sendable {
    let index: Int
    let baseURL: URL?
    let fileURL: URL?
    /// The chapter's file as an EPUB names it. A MOBI or FB2 book has no files, and its chapters are
    /// given names of their own; nil in a book of another format.
    let path: String?
    private let titleValue: String?
    private let content: FlowChapterContent

    /// A chapter whose text is already in hand, as the plain-text formats have it.
    init(index: Int, title: String, html: String, plainText: String, baseURL: URL?, fileURL: URL?, path: String? = nil) {
        self.index = index
        self.baseURL = baseURL
        self.fileURL = fileURL
        self.path = path
        self.titleValue = title
        self.content = FlowChapterContent(html: html, plainText: plainText, fallbackTitle: title)
    }

    /// A chapter read from the archive the first time its HTML or text is asked for, so that
    /// opening a book does not parse every chapter. A nil title is the HTML's, read on demand.
    init(index: Int, title: String?, baseURL: URL?, fileURL: URL?, path: String? = nil,
         loadHTML: @escaping @Sendable () -> String) {
        self.index = index
        self.baseURL = baseURL
        self.fileURL = fileURL
        self.path = path
        self.titleValue = title
        self.content = FlowChapterContent(loadHTML: loadHTML, fallbackTitle: "Chapter \(index + 1)")
    }

    var title: String { titleValue ?? content.title }
    var html: String { content.html }
    var plainText: String { content.plainText }
}

/// Reads a chapter's HTML and plain text on first use and keeps them. A lock makes the cache
/// safe for the background readers — search, speech, export — that share the same book.
private final class FlowChapterContent: @unchecked Sendable {
    private let lock = NSLock()
    private let load: (@Sendable () -> String)?
    private let fallbackTitle: String
    private var cachedHTML: String?
    private var cachedText: String?
    private var cachedTitle: String?

    init(html: String, plainText: String, fallbackTitle: String) {
        self.load = nil
        self.fallbackTitle = fallbackTitle
        self.cachedHTML = html
        self.cachedText = plainText
    }

    init(loadHTML: @escaping @Sendable () -> String, fallbackTitle: String) {
        self.load = loadHTML
        self.fallbackTitle = fallbackTitle
    }

    var html: String {
        lock.lock()
        defer { lock.unlock() }
        return htmlLocked()
    }

    var plainText: String {
        lock.lock()
        defer { lock.unlock() }
        if let cachedText { return cachedText }
        let text = HtmlTextExtractor.extractPlainText(from: htmlLocked())
        cachedText = text
        return text
    }

    var title: String {
        lock.lock()
        defer { lock.unlock() }
        if let cachedTitle { return cachedTitle }
        let title = EpubParser.extractHtmlTitle(htmlLocked()) ?? fallbackTitle
        cachedTitle = title
        return title
    }

    /// Already under the lock: reading a chapter and parsing it must happen once, not per caller.
    private func htmlLocked() -> String {
        if let cachedHTML { return cachedHTML }
        let html = load?() ?? ""
        cachedHTML = html
        return html
    }
}

struct FlowBook {
    let title: String
    let author: String
    let language: String
    let chapters: [FlowChapter]
    let toc: [DocumentChapter]
    let coverData: Data?
    /// How the book itself says it is written.
    let ownVertical: Bool
    let cacheDir: URL?
    /// A book of rows whose next page lies to the left, as an Arabic one says of itself.
    var isHorizontalRTL = false
    /// The reader's choice for this book: "vertical", "horizontal", or anything else to follow the book.
    var flow = "auto"
    /// The book's positions, which an EPUB has; a MOBI or FB2 book is counted the same way.
    var positions: BookPositions?
    /// The words of a book whose files are not the ones Android has, to find a place kept there.
    var words: BookWords?

    /// Counts the positions of a book that has no files of its own, and lets places from Android be
    /// found in it by their words. Android reads such a book as an EPUB it makes from it.
    func countedByText() -> FlowBook {
        var book = self
        // A chapter takes about two fifths of its text's size in such an EPUB.
        book.positions = BookPositions(counts: chapters.map { BookPositions.count(bytes: $0.html.utf8.count * 2 / 5) })
        book.words = BookWords(chapters: chapters.map(\.plainText))
        return book
    }

    /// The name of a chapter in a book that has no files.
    static func partName(_ index: Int) -> String { "fumiha/part\(index + 1)" }

    /// Whether the book is laid out in vertical lines, whose pages run to the left.
    var isVerticalRTL: Bool { flow == "vertical" || (flow != "horizontal" && ownVertical) }

    /// Whether the reader is offered the choice between vertical lines and rows.
    var offersFlow: Bool {
        ownVertical || ["ja", "zh"].contains(language.split(separator: "-").first.map { $0.lowercased() } ?? "")
    }

    /// Whether the next page lies to the left, in vertical lines or in rows.
    var isRightToLeft: Bool { isVerticalRTL || isHorizontalRTL }

    var pageCount: Int { max(1, chapters.count) }

    func plainText(page index: Int) -> String {
        guard index >= 0, index < chapters.count else { return "" }
        return chapters[index].plainText
    }

    /// The place [at], from 0 to 1, in the chapter that is [page], in the form both apps keep.
    /// Nil in a book that is not an EPUB, whose place only this app reads.
    func locator(page: Int, at: Double) -> BookLocator? {
        guard let positions, chapters.indices.contains(page - 1) else { return nil }
        return positions.locator(page: page, chapter: chapters[page - 1], at: at)
    }

    /// The name handwriting in the chapter that is [page] keeps for its file, written as Android writes it.
    func inkFile(page: Int) -> String {
        guard chapters.indices.contains(page - 1) else { return "" }
        guard let path = chapters[page - 1].path else { return "chapter-\(page)" }
        return path.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? path
    }

    /// The chapter [locator] lies in and how far into it; nil when it is no place of this book.
    func place(of locator: BookLocator?) -> (page: Int, at: Double)? {
        guard let locator, let positions else { return nil }
        if let index = chapters.firstIndex(where: { $0.path == locator.file }) {
            // Android says 1 of a chapter it shows whole on one screen: no screen begins at a chapter's end.
            return (index + 1, locator.share < 1 ? locator.share : 0)
        }
        if let words {
            if let found = words.find(words: locator.words, before: locator.before, after: locator.after, share: locator.bookShare ?? 0) {
                return (Int(found.chapter) + 1, found.at)
            }
            if let share = locator.bookShare { return positions.place(share: share) }
        }
        return locator.number.map { positions.place(of: $0) }
    }
}

extension FlowBook {
    /// [locator] as a place in this book's own chapters: one kept by Android in a MOBI or FB2 book
    /// names a file of the EPUB made there.
    func own(_ locator: BookLocator?) -> BookLocator? {
        guard let locator, words != nil, !chapters.contains(where: { $0.path == locator.file }),
              let place = place(of: locator), var own = self.locator(page: place.page, at: place.at) else { return locator }
        (own.before, own.words, own.after) = (locator.before, locator.words, locator.after)
        return own
    }
}

extension BookPositions {
    /// The place [at], from 0 to 1, in [chapter], which is [page] of the book.
    func locator(page: Int, chapter: FlowChapter, at: Double) -> BookLocator? {
        guard let file = chapter.path else { return nil }
        return BookLocator(file: file, share: at, number: number(page: page, at: at), bookShare: share(page: page, through: at))
    }

    /// The place of the words of a mark. [offset] is the letter they were picked at on the page, whose
    /// text differs from the chapter's own in its spaces: of the same words, the nearest are taken.
    func locator(page: Int, chapter: FlowChapter, quote: String, offset: Int) -> BookLocator? {
        guard chapter.path != nil else { return nil }
        let text = chapter.plainText as NSString
        var found: NSRange?
        var from = 0
        while from < text.length {
            let next = text.range(of: quote, options: .literal, range: NSRange(location: from, length: text.length - from))
            guard next.location != NSNotFound else { break }
            if found.map({ abs(next.location - offset) < abs($0.location - offset) }) ?? true { found = next }
            from = next.location + max(1, next.length)
        }
        let begin = found?.location ?? max(0, offset)
        var place = locator(page: page, chapter: chapter,
                            at: text.length > 0 ? min(0.999, Double(begin) / Double(text.length)) : 0)
        place?.words = quote
        if let found {
            // Whole letters only: a pair of units cut in two is no text.
            let end = NSMaxRange(found)
            if begin > 0 {
                let lead = NSRange(location: max(0, begin - 48), length: min(48, begin))
                place?.before = text.substring(with: text.rangeOfComposedCharacterSequences(for: lead))
            }
            if end < text.length {
                let tail = NSRange(location: end, length: min(48, text.length - end))
                place?.after = text.substring(with: text.rangeOfComposedCharacterSequences(for: tail))
            }
        }
        return place
    }
}

final class CbzBook {
    private let archive: ZipArchive
    private let imageEntries: [ZipArchive.Entry]

    let pageCount: Int

    init(url: URL) throws {
        let archive = try ZipArchive(url: url)
        self.archive = archive
        let allowedExtensions: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic"]
        let filtered = archive.entries.filter { entry in
            let name = entry.name
            if name.hasPrefix("__MACOSX/") || (name as NSString).lastPathComponent.hasPrefix(".") {
                return false
            }
            let ext = (name as NSString).pathExtension.lowercased()
            return allowedExtensions.contains(ext)
        }
        self.imageEntries = filtered.sorted {
            $0.name.localizedStandardCompare($1.name) == .orderedAscending
        }
        guard !imageEntries.isEmpty else {
            throw BookDocumentError.unreadable("No image pages found inside CBZ archive")
        }
        self.pageCount = imageEntries.count
    }

    func image(at index: Int) -> UIImage? {
        guard index >= 0, index < imageEntries.count else { return nil }
        guard let data = try? archive.extractData(for: imageEntries[index]) else { return nil }
        return UIImage(data: data)
    }

    func coverData() -> Data? {
        guard let first = imageEntries.first else { return nil }
        return try? archive.extractData(for: first)
    }
}

final class DjvuBook {
    private let file: DjvuFile
    let pageCount: Int
    let title: String
    let author: String
    let toc: [DocumentChapter]

    init(url: URL) throws {
        let raw = try Data(contentsOf: url, options: .mappedIfSafe)
        let kBytes = raw.toKotlinByteArray()
        let djvu = try FumihaIosRootKt.openDjvuFromBytes(bytes: kBytes)
        self.file = djvu
        self.pageCount = max(1, Int(djvu.pageCount))
        let meta = djvu.metadata()
        let rawTitle = (meta["title"] ?? meta["Title"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let rawAuthor = (meta["author"] ?? meta["Author"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        self.title = rawTitle.isEmpty ? url.deletingPathExtension().lastPathComponent : rawTitle
        self.author = rawAuthor
        self.toc = djvu.outline().compactMap { item in
            guard item.page >= 1 else { return nil }
            return DocumentChapter(
                title: item.title,
                page: max(0, item.page - 1),
                level: max(0, item.depth)
            )
        }
    }

    func pageSize(at index: Int) -> CGSize {
        guard index >= 0, index < pageCount else { return CGSize(width: 800, height: 1100) }
        let info = file.pageInfo(index: Int32(index))
        return CGSize(width: max(1, Int(info.width)), height: max(1, Int(info.height)))
    }

    func renderImage(at index: Int, maxDimension: CGFloat = 1800) -> UIImage? {
        guard index >= 0, index < pageCount else { return nil }
        let info = file.pageInfo(index: Int32(index))
        let rawW = max(1, Int(info.width))
        let rawH = max(1, Int(info.height))
        let longest = CGFloat(max(rawW, rawH))
        let scale = longest > maxDimension ? (maxDimension / longest) : 1.0
        let targetW = max(1, Int((CGFloat(rawW) * scale).rounded()))
        let targetH = max(1, Int((CGFloat(rawH) * scale).rounded()))
        let rgbaKotlin = file.renderRgba(index: Int32(index), width: Int32(targetW), height: Int32(targetH))
        let count = Int(rgbaKotlin.size)
        guard count == targetW * targetH * 4 else { return nil }
        let rgbaData = Data(kotlinBytes: rgbaKotlin)
        guard let provider = CGDataProvider(data: rgbaData as CFData) else { return nil }
        let bitmapInfo = CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue)
        guard let cgImage = CGImage(
            width: targetW,
            height: targetH,
            bitsPerComponent: 8,
            bitsPerPixel: 32,
            bytesPerRow: targetW * 4,
            space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: bitmapInfo,
            provider: provider,
            decode: nil,
            shouldInterpolate: true,
            intent: .defaultIntent
        ) else {
            return nil
        }
        return UIImage(cgImage: cgImage)
    }

    func plainText(at index: Int) -> String {
        guard index >= 0, index < pageCount else { return "" }
        return file.pageText(index: Int32(index))?.text ?? ""
    }

    deinit {
        file.close()
    }
}

final class CbrBook {
    private final class FileHandleRarSource: NSObject, RarSource {
        private let handle: FileHandle
        let length: Int64

        init(url: URL) throws {
            let handle = try FileHandle(forReadingFrom: url)
            let size = try handle.seekToEnd()
            try handle.seek(toOffset: 0)
            self.handle = handle
            self.length = Int64(size)
        }

        func readAt(offset: Int64, length: Int32) -> KotlinByteArray {
            guard offset >= 0, length > 0 else { return KotlinByteArray(size: 0) }
            do {
                try handle.seek(toOffset: UInt64(offset))
                let data = try handle.read(upToCount: Int(length)) ?? Data()
                return data.toKotlinByteArray()
            } catch {
                return KotlinByteArray(size: 0)
            }
        }

        func close() {
            try? handle.close()
        }
    }

    private let archive: RarArchive
    let pageCount: Int
    let title: String
    let author: String

    init(url: URL, fallbackTitle: String? = nil) throws {
        do {
            let source = try FileHandleRarSource(url: url)
            let archive = try FumihaIosRootKt.openRarFromSource(source: source)
            guard archive.pageCount > 0 else {
                archive.close()
                throw BookDocumentError.unreadable("No image pages found inside CBR archive")
            }
            self.archive = archive
            self.pageCount = Int(archive.pageCount)
            if let xmlKotlin = archive.readComicInfoBytes(),
               let info = ComicInfoParser.parse(Data(kotlinBytes: xmlKotlin)) {
                self.title = info.title.isEmpty ? (fallbackTitle ?? url.deletingPathExtension().lastPathComponent) : info.title
                self.author = info.author
            } else {
                self.title = fallbackTitle ?? url.deletingPathExtension().lastPathComponent
                self.author = ""
            }
        } catch let docError as BookDocumentError {
            throw docError
        } catch {
            if Self.isCompressedRarError(error) {
                throw BookDocumentError.unreadable(
                    String(localized: "Compressed CBR archives need the proprietary UnRAR code, which GPLv3 does not allow here.")
                )
            }
            throw BookDocumentError.unreadable(error.localizedDescription)
        }
    }

    func image(at index: Int) -> UIImage? {
        guard index >= 0, index < pageCount else { return nil }
        guard let bytes = try? FumihaIosRootKt.readRarPageBytes(archive: archive, index: Int32(index)) else {
            return nil
        }
        return UIImage(data: Data(kotlinBytes: bytes))
    }

    func coverData() -> Data? {
        guard pageCount > 0 else { return nil }
        guard let bytes = try? FumihaIosRootKt.readRarPageBytes(archive: archive, index: 0) else {
            return nil
        }
        return Data(kotlinBytes: bytes)
    }

    private static func isCompressedRarError(_ error: Error) -> Bool {
        let ns = error as NSError
        if ns.userInfo["KotlinException"] is CompressedRarArchiveException { return true }
        return ns.localizedDescription.localizedCaseInsensitiveContains("UnRAR")
    }

    deinit {
        archive.close()
    }
}

private enum ComicInfoParser {
    private final class Delegate: NSObject, XMLParserDelegate {
        var title = ""
        var writer = ""
        var penciller = ""
        private var currentElement = ""
        private var buffer = ""

        func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes: [String: String]) {
            currentElement = elementName
            buffer = ""
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            buffer += string
        }

        func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
            let trimmed = buffer.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty {
                switch elementName.lowercased() {
                case "title": if title.isEmpty { title = trimmed }
                case "writer": if writer.isEmpty { writer = trimmed }
                case "penciller": if penciller.isEmpty { penciller = trimmed }
                default: break
                }
            }
            currentElement = ""
            buffer = ""
        }
    }

    static func parse(_ data: Data) -> (title: String, author: String)? {
        let parser = XMLParser(data: data)
        let delegate = Delegate()
        parser.delegate = delegate
        guard parser.parse() else { return nil }
        return (delegate.title, delegate.writer.isEmpty ? delegate.penciller : delegate.writer)
    }
}

enum OpenedBookDocument {
    case pdf(PDFDocument)
    case flow(FlowBook)
    case cbz(CbzBook)
    case cbr(CbrBook)
    case djvu(DjvuBook)

    var pageCount: Int {
        switch self {
        case let .pdf(doc): return max(1, doc.pageCount)
        case let .flow(book): return book.pageCount
        case let .cbz(book): return book.pageCount
        case let .cbr(book): return book.pageCount
        case let .djvu(book): return book.pageCount
        }
    }

    var isFixedLayout: Bool {
        switch self {
        case .pdf, .cbz, .cbr, .djvu: return true
        case .flow: return false
        }
    }

    /// Whether the page after this one lies to the left.
    var isRightToLeft: Bool {
        if case let .flow(book) = self { return book.isRightToLeft }
        return false
    }

    // Chapters leave this file numbered from 1, as the reader's pages are; inside it they stay 0-based page and spine indices.
    func chapters() -> [DocumentChapter] {
        let zeroBased: [DocumentChapter]
        switch self {
        case let .pdf(doc):
            zeroBased = Self.extractPdfOutline(doc)
        case let .flow(book):
            zeroBased = book.toc
        case .cbz, .cbr:
            zeroBased = []
        case let .djvu(book):
            zeroBased = book.toc
        }
        let numbered = zeroBased.map { DocumentChapter(title: $0.title, page: $0.page + 1, level: $0.level) }
        // A PDF whose outline labels its pages has no chapters to name, count or list.
        if case .pdf = self, ChapterHeadingKt.isPageIndexOutline(chapters: numbered, pages: Int32(pageCount)) {
            return []
        }
        return numbered
    }

    func pageText(at index: Int) -> String {
        switch self {
        case let .pdf(doc):
            return doc.page(at: index)?.string ?? ""
        case let .flow(book):
            return book.plainText(page: index)
        case .cbz, .cbr:
            return ""
        case let .djvu(book):
            return book.plainText(at: index)
        }
    }

    private static func extractPdfOutline(_ doc: PDFDocument) -> [DocumentChapter] {
        guard let root = doc.outlineRoot else { return [] }
        var out: [DocumentChapter] = []
        func walk(_ node: PDFOutline, level: Int) {
            if let label = node.label?.trimmingCharacters(in: .whitespacesAndNewlines),
               !label.isEmpty,
               let dest = node.destination,
               let page = dest.page
            {
                let index = doc.index(for: page)
                if index >= 0 {
                    out.append(DocumentChapter(title: label, page: Int32(index), level: Int32(level)))
                }
            }
            for i in 0..<node.numberOfChildren {
                if let child = node.child(at: i) {
                    walk(child, level: node === root ? 0 : level + 1)
                }
            }
        }
        walk(root, level: 0)
        return out
    }
}

struct BookInspection {
    let title: String
    let author: String
    let pageCount: Int
    let coverData: Data?
    let format: BookFormat
}

enum BookDocumentError: Error, LocalizedError {
    case unsupportedFormat(String)
    case unreadable(String)

    var errorDescription: String? {
        switch self {
        case let .unsupportedFormat(name):
            return "Unsupported book format: \(name)"
        case let .unreadable(reason):
            return reason
        }
    }
}

enum BookDocumentLoader {
    static func inspect(url: URL, format: BookFormat, fallbackTitle: String? = nil) throws -> BookInspection {
        let baseTitle = fallbackTitle ?? Self.cleanBaseTitle(url)
        switch format {
        case .pdf:
            guard let doc = PDFDocument(url: url), doc.pageCount > 0 else {
                throw BookDocumentError.unreadable("PDF could not be opened")
            }
            let attrs = doc.documentAttributes ?? [:]
            let title = (attrs[PDFDocumentAttribute.titleAttribute] as? String)?
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let author = (attrs[PDFDocumentAttribute.authorAttribute] as? String)?
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let cover = renderCoverJPEG(from: doc.page(at: 0)?.thumbnail(of: CGSize(width: 480, height: 680), for: .mediaBox))
            return BookInspection(
                title: (title?.isEmpty == false ? title! : baseTitle),
                author: author ?? "",
                pageCount: doc.pageCount,
                coverData: cover,
                format: .pdf
            )
        case .epub:
            let flow = try EpubParser.parse(url: url, extractResourcesToCache: false, fallbackTitle: baseTitle)
            return BookInspection(
                title: flow.title,
                author: flow.author,
                pageCount: flow.pageCount,
                coverData: flow.coverData,
                format: .epub
            )
        case .txt:
            let flow = try TxtParser.parse(url: url, fallbackTitle: baseTitle)
            return BookInspection(
                title: flow.title,
                author: flow.author,
                pageCount: flow.pageCount,
                coverData: nil,
                format: .txt
            )
        case .fb2:
            let flow = try Fb2Parser.parse(url: url, fallbackTitle: baseTitle)
            return BookInspection(
                title: flow.title,
                author: flow.author,
                pageCount: flow.pageCount,
                coverData: flow.coverData,
                format: .fb2
            )
        case .mobi:
            let flow = try MobiParser.parse(url: url, fallbackTitle: baseTitle)
            return BookInspection(
                title: flow.title,
                author: flow.author,
                pageCount: flow.pageCount,
                coverData: flow.coverData,
                format: .mobi
            )
        case .cbz:
            let cbz = try CbzBook(url: url)
            let cover = cbz.coverData().flatMap { UIImage(data: $0) }.flatMap { renderCoverJPEG(from: $0) }
            return BookInspection(
                title: baseTitle,
                author: "",
                pageCount: cbz.pageCount,
                coverData: cover,
                format: .cbz
            )
        case .cbr:
            let cbr = try CbrBook(url: url, fallbackTitle: baseTitle)
            let cover = cbr.coverData().flatMap { UIImage(data: $0) }.flatMap { renderCoverJPEG(from: $0) }
            return BookInspection(
                title: cbr.title,
                author: cbr.author,
                pageCount: cbr.pageCount,
                coverData: cover,
                format: .cbr
            )
        case .djvu:
            let djvu = try DjvuBook(url: url)
            let cover = renderCoverJPEG(from: djvu.renderImage(at: 0, maxDimension: 520))
            return BookInspection(
                title: djvu.title,
                author: djvu.author,
                pageCount: djvu.pageCount,
                coverData: cover,
                format: .djvu
            )
        default:
            throw BookDocumentError.unsupportedFormat(url.lastPathComponent)
        }
    }

    static func open(
        url: URL,
        format: BookFormat,
        fallbackTitle: String? = nil,
        textEncoding: String? = nil
    ) throws -> OpenedBookDocument {
        OpenLog.mark("open start \(url.lastPathComponent)")
        let baseTitle = fallbackTitle ?? Self.cleanBaseTitle(url)
        let document: OpenedBookDocument
        switch format {
        case .pdf:
            guard let doc = PDFDocument(url: url) else {
                throw BookDocumentError.unreadable("PDF could not be opened")
            }
            document = .pdf(doc)
        case .epub:
            document = .flow(try EpubParser.parse(url: url, extractResourcesToCache: true, fallbackTitle: baseTitle))
        case .txt:
            document = .flow(try TxtParser.parse(url: url, fallbackTitle: baseTitle, encoding: textEncoding))
        case .fb2:
            document = .flow(try Fb2Parser.parse(url: url, fallbackTitle: baseTitle).countedByText())
        case .mobi:
            document = .flow(try MobiParser.parse(url: url, fallbackTitle: baseTitle).countedByText())
        case .cbz:
            document = .cbz(try CbzBook(url: url))
        case .cbr:
            document = .cbr(try CbrBook(url: url, fallbackTitle: baseTitle))
        case .djvu:
            document = .djvu(try DjvuBook(url: url))
        default:
            throw BookDocumentError.unsupportedFormat(url.lastPathComponent)
        }
        OpenLog.mark("document parsed \(url.lastPathComponent)")
        return document
    }

    private static func cleanBaseTitle(_ url: URL) -> String {
        let name = url.lastPathComponent
        if name.lowercased().hasSuffix(".fb2.zip") {
            return String(name.dropLast(".fb2.zip".count))
        }
        return url.deletingPathExtension().lastPathComponent
    }

    private static func renderCoverJPEG(from image: UIImage?) -> Data? {
        guard let image else { return nil }
        let maxSide: CGFloat = 600
        let size = image.size
        guard size.width > 0, size.height > 0 else { return nil }
        let scale = min(1.0, maxSide / max(size.width, size.height))
        let target = CGSize(width: max(1, (size.width * scale).rounded()), height: max(1, (size.height * scale).rounded()))
        let renderer = UIGraphicsImageRenderer(size: target)
        let scaled = renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: target))
        }
        return scaled.jpegData(compressionQuality: 0.82)
    }
}

/// What a book's package file says of the side its pages turn to, read as Android reads it.
struct BookDirection {
    /// The spine's `page-progression-direction`, empty when the book does not say.
    let progression: String
    let language: String

    private var said: String { progression.trimmingCharacters(in: .whitespaces).lowercased() }
    private var languageTag: String { language.replacingOccurrences(of: "_", with: "-").lowercased() }
    private var primaryLanguage: String { languageTag.split(separator: "-").first.map(String.init) ?? "" }

    /// The book calls itself right to left, or says nothing and is in a language written that way.
    var turnsFromRight: Bool {
        switch said {
        case "rtl": return true
        case "ltr": return false
        default: return ["ar", "fa", "he"].contains(primaryLanguage) || ["zh-hant", "zh-tw"].contains(languageTag)
        }
    }

    /// A Japanese or Chinese book that turns from the right is set in vertical lines.
    var saysVertical: Bool { said == "rtl" && ["ja", "zh"].contains(primaryLanguage) }

    /// Whether the same book set in rows still turns from the right: a Japanese one does not.
    var rowsRunLeft: Bool { turnsFromRight && !["ja", "zh", "ko"].contains(primaryLanguage) }
}

// MARK: - EPUB Parser

private enum EpubParser {
    struct ManifestItem {
        let id: String
        let href: String
        let mediaType: String
        let properties: String
    }

    static func parse(url: URL, extractResourcesToCache: Bool, fallbackTitle: String) throws -> FlowBook {
        let archive = try ZipArchive(url: url)
        let opfPath = try resolveOpfPath(in: archive)
        guard let opfData = try archive.extractData(named: opfPath) else {
            throw BookDocumentError.unreadable("OPF package missing inside EPUB")
        }
        let opfDir = (opfPath as NSString).deletingLastPathComponent
        let opf = OpfXmlParser.parse(data: opfData)

        let manifestById = Dictionary(uniqueKeysWithValues: opf.manifest.map { ($0.id, $0) })
        let spinePaths: [(id: String, zipPath: String)] = opf.spineIdRefs.compactMap { idref in
            guard let item = manifestById[idref] else { return nil }
            return (idref, resolveRelative(item.href, baseDir: opfDir))
        }
        guard !spinePaths.isEmpty else {
            throw BookDocumentError.unreadable("EPUB spine is empty")
        }

        // Cover image extraction
        let coverHref: String? = {
            if let propCover = opf.manifest.first(where: { $0.properties.contains("cover-image") }) {
                return resolveRelative(propCover.href, baseDir: opfDir)
            }
            if let metaId = opf.coverMetaId, let item = manifestById[metaId] {
                return resolveRelative(item.href, baseDir: opfDir)
            }
            if let heur = opf.manifest.first(where: {
                $0.mediaType.hasPrefix("image/") && ($0.id.lowercased().contains("cover") || $0.href.lowercased().contains("cover"))
            }) {
                return resolveRelative(heur.href, baseDir: opfDir)
            }
            return nil
        }()
        let coverData = coverHref.flatMap { try? archive.extractData(named: $0) }

        // Optional resource extraction for WKWebView local CSS/fonts/images
        var cacheDir: URL?
        if extractResourcesToCache {
            let bookKey = url.deletingLastPathComponent().lastPathComponent
            let dir = FileManager.default.temporaryDirectory
                .appendingPathComponent("FumihaEpubCache", isDirectory: true)
                .appendingPathComponent(bookKey, isDirectory: true)
            let marker = dir.appendingPathComponent(".ready")
            if !FileManager.default.fileExists(atPath: marker.path) {
                try? FileManager.default.removeItem(at: dir)
                try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
                for entry in archive.entries {
                    let sanitized = sanitizeRelativeZipPath(entry.name)
                    guard !sanitized.isEmpty else { continue }
                    let dest = dir.appendingPathComponent(sanitized)
                    let destDir = dest.deletingLastPathComponent()
                    try? FileManager.default.createDirectory(at: destDir, withIntermediateDirectories: true)
                    if let payload = try? archive.extractData(for: entry) {
                        try? payload.write(to: dest, options: .atomic)
                    }
                }
                try? Data("ok".utf8).write(to: marker)
            }
            cacheDir = dir
        }

        // Map spine path -> chapter index for TOC
        var spineIndexByPath: [String: Int] = [:]
        for (idx, item) in spinePaths.enumerated() {
            spineIndexByPath[normalizeZipKey(item.zipPath)] = idx
        }

        var toc: [DocumentChapter] = []
        if let navItem = opf.manifest.first(where: { $0.properties.contains("nav") }) {
            let navPath = resolveRelative(navItem.href, baseDir: opfDir)
            if let navData = try? archive.extractData(named: navPath) {
                let navDir = (navPath as NSString).deletingLastPathComponent
                toc = EpubNavParser.parse(data: navData, baseDir: navDir, spineIndexByPath: spineIndexByPath)
            }
        }
        if toc.isEmpty,
           let ncxId = opf.ncxId,
           let ncxItem = manifestById[ncxId] ?? opf.manifest.first(where: { $0.mediaType == "application/x-dtbncx+xml" || $0.href.lowercased().hasSuffix(".ncx") })
        {
            let ncxPath = resolveRelative(ncxItem.href, baseDir: opfDir)
            if let ncxData = try? archive.extractData(named: ncxPath) {
                let ncxDir = (ncxPath as NSString).deletingLastPathComponent
                toc = NcxParser.parse(data: ncxData, baseDir: ncxDir, spineIndexByPath: spineIndexByPath)
            }
        }

        var tocTitleByChapter: [Int: String] = [:]
        for ch in toc where tocTitleByChapter[Int(ch.page)] == nil {
            tocTitleByChapter[Int(ch.page)] = ch.title
        }

        // Vertical writing is declared by the chapters that carry text, so the first few tell
        // it apart. Reading them is far cheaper than reading and parsing the whole book.
        // Turning from the right does not make the lines vertical: an Arabic book does it in rows.
        let direction = BookDirection(progression: opf.spineDirection, language: opf.language)
        var detectedVertical = direction.saysVertical || (direction.turnsFromRight && opf.manifest.contains { item in
            item.mediaType == "text/css" &&
                ((try? archive.extractString(named: resolveRelative(item.href, baseDir: opfDir))) ?? "").contains("vertical-rl")
        })
        var probedHTML: [Int: String] = [:]
        if !detectedVertical {
            for idx in 0..<min(8, spinePaths.count) {
                let html = (try? archive.extractString(named: spinePaths[idx].zipPath)) ?? ""
                probedHTML[idx] = html
                if html.contains("vertical-rl") {
                    detectedVertical = true
                    break
                }
            }
        }

        var chapters: [FlowChapter] = []
        chapters.reserveCapacity(spinePaths.count)
        for (idx, item) in spinePaths.enumerated() {
            let chapterDirRel = sanitizeRelativeZipPath((item.zipPath as NSString).deletingLastPathComponent)
            let baseURL = cacheDir.map { $0.appendingPathComponent(chapterDirRel, isDirectory: true) }
            let fileURL = cacheDir.map { $0.appendingPathComponent(sanitizeRelativeZipPath(item.zipPath)) }
            let zipPath = item.zipPath
            let probed = probedHTML[idx]
            chapters.append(
                FlowChapter(
                    index: idx,
                    title: tocTitleByChapter[idx],
                    baseURL: baseURL,
                    fileURL: fileURL,
                    path: zipPath,
                    loadHTML: {
                        if let probed { return probed }
                        return (try? archive.extractString(named: zipPath)) ?? ""
                    }
                )
            )
        }

        if toc.isEmpty {
            toc = chapters.map { DocumentChapter(title: $0.title, page: Int32($0.index), level: 0) }
        }

        return FlowBook(
            title: opf.title.isEmpty ? fallbackTitle : opf.title,
            author: opf.author,
            language: opf.language,
            chapters: chapters,
            toc: toc,
            coverData: coverData,
            ownVertical: detectedVertical,
            cacheDir: cacheDir,
            isHorizontalRTL: !detectedVertical && direction.rowsRunLeft,
            positions: BookPositions(counts: opf.spine.filter { manifestById[$0.idref] != nil }.map { item in
                if !item.linear { return 0 }
                if item.fixed ?? opf.isFixed { return 1 }
                let path = resolveRelative(manifestById[item.idref]?.href ?? "", baseDir: opfDir)
                return BookPositions.count(bytes: archive.entry(named: path)?.compressedSize ?? 0)
            })
        )
    }

    private static func resolveOpfPath(in archive: ZipArchive) throws -> String {
        if let containerData = try archive.extractData(named: "META-INF/container.xml") {
            let parser = ContainerXmlParser()
            if let path = parser.parse(data: containerData) {
                return path
            }
        }
        if let fallback = archive.entries.first(where: { $0.name.lowercased().hasSuffix(".opf") }) {
            return fallback.name
        }
        throw BookDocumentError.unreadable("container.xml or OPF package not found")
    }

    private static func resolveRelative(_ href: String, baseDir: String) -> String {
        let stripped = href.components(separatedBy: "#").first ?? href
        let unescaped = stripped.removingPercentEncoding ?? stripped
        let combined = baseDir.isEmpty ? unescaped : "\(baseDir)/\(unescaped)"
        return normalizeZipKey(combined)
    }

    private static func normalizeZipKey(_ path: String) -> String {
        var stack: [String] = []
        for component in path.replacingOccurrences(of: "\\", with: "/").split(separator: "/") {
            let s = String(component)
            if s.isEmpty || s == "." { continue }
            if s == ".." {
                if !stack.isEmpty { stack.removeLast() }
            } else {
                stack.append(s)
            }
        }
        return stack.joined(separator: "/")
    }

    private static func sanitizeRelativeZipPath(_ path: String) -> String {
        normalizeZipKey(path)
    }

    static func extractHtmlTitle(_ html: String) -> String? {
        guard let r1 = html.range(of: "<title[^>]*>", options: [.regularExpression, .caseInsensitive]),
              let r2 = html.range(of: "</title>", options: .caseInsensitive, range: r1.upperBound..<html.endIndex)
        else {
            return nil
        }
        let raw = String(html[r1.upperBound..<r2.lowerBound])
        let decoded = HtmlTextExtractor.decodeEntities(raw).trimmingCharacters(in: .whitespacesAndNewlines)
        return decoded.isEmpty ? nil : decoded
    }

    private final class ContainerXmlParser: NSObject, XMLParserDelegate {
        private var rootFile: String?

        func parse(data: Data) -> String? {
            let parser = XMLParser(data: data)
            parser.delegate = self
            parser.parse()
            return rootFile
        }

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = elementName.split(separator: ":").last.map(String.init) ?? elementName
            if local == "rootfile", let fullPath = attributeDict["full-path"], rootFile == nil {
                rootFile = fullPath
            }
        }
    }

    private final class OpfXmlParser: NSObject, XMLParserDelegate {
        var title = ""
        var author = ""
        var language = ""
        var coverMetaId: String?
        var manifest: [ManifestItem] = []
        var spine: [(idref: String, linear: Bool, fixed: Bool?)] = []
        var spineIdRefs: [String] { spine.map(\.idref) }
        /// Pages laid out by the publisher, each one position whatever its length.
        var isFixed = false
        private var readsLayout = false
        var spineDirection = ""
        var ncxId: String?

        private var currentElement = ""
        private var textBuffer = ""

        static func parse(data: Data) -> OpfXmlParser {
            let out = OpfXmlParser()
            let parser = XMLParser(data: data)
            parser.delegate = out
            parser.parse()
            return out
        }

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = (qName ?? elementName).split(separator: ":").last.map(String.init) ?? elementName
            currentElement = local.lowercased()
            textBuffer = ""
            switch currentElement {
            case "meta":
                if attributeDict["name"]?.lowercased() == "cover", let content = attributeDict["content"] {
                    coverMetaId = content
                }
                readsLayout = attributeDict["property"] == "rendition:layout"
            case "item":
                if let id = attributeDict["id"], let href = attributeDict["href"] {
                    manifest.append(
                        ManifestItem(
                            id: id,
                            href: href,
                            mediaType: attributeDict["media-type"] ?? "",
                            properties: attributeDict["properties"] ?? ""
                        )
                    )
                }
            case "spine":
                ncxId = attributeDict["toc"]
                spineDirection = attributeDict["page-progression-direction"] ?? ""
            case "itemref":
                if let idref = attributeDict["idref"] {
                    let properties = attributeDict["properties"] ?? ""
                    spine.append((idref, attributeDict["linear"]?.lowercased() != "no",
                                  properties.contains("rendition:layout-pre-paginated") ? true
                                      : properties.contains("rendition:layout-reflowable") ? false : nil))
                }
            default:
                break
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            textBuffer += string
        }

        func parser(
            _ parser: XMLParser,
            didEndElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?
        ) {
            let local = ((qName ?? elementName).split(separator: ":").last.map(String.init) ?? "").lowercased()
            let trimmed = textBuffer.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty {
                switch local {
                case "meta" where readsLayout:
                    isFixed = trimmed == "pre-paginated"
                case "title" where title.isEmpty:
                    title = trimmed
                case "creator" where author.isEmpty:
                    author = trimmed
                case "language" where language.isEmpty:
                    language = trimmed
                default:
                    break
                }
            }
            currentElement = ""
            textBuffer = ""
        }
    }

    private final class NcxParser: NSObject, XMLParserDelegate {
        private let baseDir: String
        private let spineIndexByPath: [String: Int]
        private var chapters: [DocumentChapter] = []
        private var depth = 0
        private var pendingLabel = ""
        private var pendingPage: Int32?
        private var insideNavLabel = false
        private var captureText = false
        private var textBuffer = ""

        init(baseDir: String, spineIndexByPath: [String: Int]) {
            self.baseDir = baseDir
            self.spineIndexByPath = spineIndexByPath
        }

        static func parse(data: Data, baseDir: String, spineIndexByPath: [String: Int]) -> [DocumentChapter] {
            let out = NcxParser(baseDir: baseDir, spineIndexByPath: spineIndexByPath)
            let parser = XMLParser(data: data)
            parser.delegate = out
            parser.parse()
            return out.chapters
        }

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            switch local {
            case "navpoint":
                flushPending()
                depth += 1
                pendingLabel = ""
                pendingPage = nil
            case "navlabel":
                insideNavLabel = true
            case "text" where insideNavLabel:
                captureText = true
                textBuffer = ""
            case "content":
                if let src = attributeDict["src"] {
                    let path = EpubParser.resolveRelative(src, baseDir: baseDir)
                    if let idx = spineIndexByPath[path] {
                        pendingPage = Int32(idx)
                    }
                }
            default:
                break
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            if captureText { textBuffer += string }
        }

        func parser(
            _ parser: XMLParser,
            didEndElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            switch local {
            case "text" where captureText:
                pendingLabel = textBuffer.trimmingCharacters(in: .whitespacesAndNewlines)
                captureText = false
                textBuffer = ""
            case "navlabel":
                insideNavLabel = false
            case "navpoint":
                flushPending()
                depth = max(0, depth - 1)
            default:
                break
            }
        }

        private func flushPending() {
            if !pendingLabel.isEmpty, let page = pendingPage {
                chapters.append(DocumentChapter(title: pendingLabel, page: page, level: Int32(max(0, depth - 1))))
                pendingLabel = ""
                pendingPage = nil
            }
        }
    }

    private final class EpubNavParser: NSObject, XMLParserDelegate {
        private let baseDir: String
        private let spineIndexByPath: [String: Int]
        private var chapters: [DocumentChapter] = []
        private var inTocNav = false
        private var olDepth = 0
        private var inAnchor = false
        private var currentHref = ""
        private var anchorText = ""

        init(baseDir: String, spineIndexByPath: [String: Int]) {
            self.baseDir = baseDir
            self.spineIndexByPath = spineIndexByPath
        }

        static func parse(data: Data, baseDir: String, spineIndexByPath: [String: Int]) -> [DocumentChapter] {
            let out = EpubNavParser(baseDir: baseDir, spineIndexByPath: spineIndexByPath)
            let parser = XMLParser(data: data)
            parser.delegate = out
            parser.parse()
            return out.chapters
        }

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            if local == "nav" {
                let epubType = attributeDict["epub:type"] ?? attributeDict["type"] ?? ""
                if epubType.contains("toc") || attributeDict["role"] == "doc-toc" {
                    inTocNav = true
                }
            } else if inTocNav && local == "ol" {
                olDepth += 1
            } else if inTocNav && local == "a", let href = attributeDict["href"] {
                inAnchor = true
                currentHref = href
                anchorText = ""
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            if inAnchor { anchorText += string }
        }

        func parser(
            _ parser: XMLParser,
            didEndElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            if local == "nav" && inTocNav {
                inTocNav = false
            } else if inTocNav && local == "ol" {
                olDepth = max(0, olDepth - 1)
            } else if inTocNav && local == "a" && inAnchor {
                inAnchor = false
                let label = anchorText.trimmingCharacters(in: .whitespacesAndNewlines)
                let resolved = EpubParser.resolveRelative(currentHref, baseDir: baseDir)
                if !label.isEmpty, let idx = spineIndexByPath[resolved] {
                    chapters.append(DocumentChapter(title: label, page: Int32(idx), level: Int32(max(0, olDepth - 1))))
                }
            }
        }
    }
}

// MARK: - TXT Parser

enum TxtParser {
    static func parse(url: URL, fallbackTitle: String, encoding: String? = nil) throws -> FlowBook {
        let data = try Data(contentsOf: url, options: .mappedIfSafe)
        let decoded = decodeTextData(data, preferredEncoding: encoding)
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
        let paragraphs = decoded.components(separatedBy: "\n\n").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        let chunks = chunkParagraphs(paragraphs.isEmpty ? [decoded] : paragraphs, maxChars: 8000)
        var chapters: [FlowChapter] = []
        var toc: [DocumentChapter] = []
        for (idx, paras) in chunks.enumerated() {
            let htmlBody = paras.map { "<p>\(escapeHtml($0).replacingOccurrences(of: "\n", with: "<br/>"))</p>" }.joined(separator: "\n")
            let html = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body>\(htmlBody)</body></html>"
            let plain = paras.joined(separator: "\n\n")
            let heading = paras.first?.split(separator: "\n").first.map(String.init) ?? "Part \(idx + 1)"
            let shortTitle = heading.count > 48 ? String(heading.prefix(48)) + "…" : heading
            chapters.append(FlowChapter(index: idx, title: shortTitle, html: html, plainText: plain, baseURL: nil, fileURL: nil))
            toc.append(DocumentChapter(title: shortTitle, page: Int32(idx), level: 0))
        }
        return FlowBook(
            title: fallbackTitle,
            author: "",
            language: "",
            chapters: chapters,
            toc: toc,
            coverData: nil,
            ownVertical: false,
            cacheDir: nil
        )
    }

    static func decodeTextData(_ data: Data, preferredEncoding: String? = nil) -> String {
        if let preferred = preferredEncoding?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(),
           !preferred.isEmpty {
            switch preferred {
            case "UTF-8", "UTF8":
                let clean = data.starts(with: [0xEF, 0xBB, 0xBF]) ? data.dropFirst(3) : Data(data)
                if let s = String(data: clean, encoding: .utf8) { return s }
            case "WINDOWS-1254", "CP1254":
                if let s = String(data: data, encoding: .windowsCP1254) { return s }
            case "ISO-8859-9":
                let cfEnc = CFStringEncoding(CFStringEncodings.isoLatin5.rawValue)
                let nsEnc = CFStringConvertEncodingToNSStringEncoding(cfEnc)
                if let s = String(data: data, encoding: String.Encoding(rawValue: nsEnc)) { return s }
            default:
                break
            }
        }
        if data.starts(with: [0xEF, 0xBB, 0xBF]), let s = String(data: data.dropFirst(3), encoding: .utf8) {
            return s
        }
        if data.starts(with: [0xFF, 0xFE]), let s = String(data: data, encoding: .utf16LittleEndian) {
            return s
        }
        if data.starts(with: [0xFE, 0xFF]), let s = String(data: data, encoding: .utf16BigEndian) {
            return s
        }
        if let utf8 = String(data: data, encoding: .utf8) {
            return utf8
        }
        if let cp1254 = String(data: data, encoding: .windowsCP1254) {
            return cp1254
        }
        if let latin1 = String(data: data, encoding: .isoLatin1) {
            return latin1
        }
        return String(decoding: data, as: UTF8.self)
    }

    static func chunkParagraphs(_ paragraphs: [String], maxChars: Int) -> [[String]] {
        var result: [[String]] = []
        var current: [String] = []
        var count = 0
        for p in paragraphs {
            if !current.isEmpty && count + p.count > maxChars {
                result.append(current)
                current = []
                count = 0
            }
            current.append(p)
            count += p.count
        }
        if !current.isEmpty {
            result.append(current)
        }
        return result.isEmpty ? [[""]] : result
    }

    static func escapeHtml(_ text: String) -> String {
        text.replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
    }
}

// MARK: - FB2 Parser

private enum Fb2Parser {
    static func parse(url: URL, fallbackTitle: String) throws -> FlowBook {
        let lowerName = url.lastPathComponent.lowercased()
        let xmlData: Data
        if lowerName.hasSuffix(".zip") || lowerName.hasSuffix(".fbz") {
            let archive = try ZipArchive(url: url)
            guard let entry = archive.entries.first(where: { $0.name.lowercased().hasSuffix(".fb2") }) ?? archive.entries.first else {
                throw BookDocumentError.unreadable("FB2 XML entry missing in archive")
            }
            xmlData = try archive.extractData(for: entry)
        } else {
            xmlData = try Data(contentsOf: url, options: .mappedIfSafe)
        }

        let delegate = Fb2XmlDelegate()
        let parser = XMLParser(data: xmlData)
        parser.delegate = delegate
        guard parser.parse() || !delegate.sections.isEmpty else {
            throw BookDocumentError.unreadable("Failed to parse FictionBook XML")
        }

        let coverData: Data? = {
            if let coverId = delegate.coverBinaryId, let b64 = delegate.binaries[coverId] {
                return Data(base64Encoded: b64, options: .ignoreUnknownCharacters)
            }
            if let first = delegate.binaries.values.first {
                return Data(base64Encoded: first, options: .ignoreUnknownCharacters)
            }
            return nil
        }()

        let rawSections = delegate.sections.isEmpty
            ? [Fb2XmlDelegate.Section(title: fallbackTitle, paragraphs: delegate.fallbackParagraphs)]
            : delegate.sections
        var chapters: [FlowChapter] = []
        var toc: [DocumentChapter] = []
        for (idx, section) in rawSections.enumerated() {
            let sectionTitle = section.title.isEmpty ? "Chapter \(idx + 1)" : section.title
            let headingHtml = "<h2>\(TxtParser.escapeHtml(sectionTitle))</h2>"
            let bodyHtml = section.paragraphs.map { "<p>\(TxtParser.escapeHtml($0))</p>" }.joined(separator: "\n")
            let html = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body>\(headingHtml)\(bodyHtml)</body></html>"
            let plain = ([sectionTitle] + section.paragraphs).joined(separator: "\n\n")
            chapters.append(FlowChapter(index: idx, title: sectionTitle, html: html, plainText: plain, baseURL: nil, fileURL: nil,
                                       path: FlowBook.partName(idx)))
            toc.append(DocumentChapter(title: sectionTitle, page: Int32(idx), level: 0))
        }

        let fullAuthor = [delegate.authorFirst, delegate.authorLast].filter { !$0.isEmpty }.joined(separator: " ")
        return FlowBook(
            title: delegate.title.isEmpty ? fallbackTitle : delegate.title,
            author: fullAuthor,
            language: delegate.language,
            chapters: chapters,
            toc: toc,
            coverData: coverData,
            ownVertical: false,
            cacheDir: nil
        )
    }

    private final class Fb2XmlDelegate: NSObject, XMLParserDelegate {
        struct Section {
            var title: String
            var paragraphs: [String]
        }

        var title = ""
        var authorFirst = ""
        var authorLast = ""
        var language = ""
        var coverBinaryId: String?
        var binaries: [String: String] = [:]
        var sections: [Section] = []
        var fallbackParagraphs: [String] = []

        private var inTitleInfo = false
        private var inAuthor = false
        private var inCoverpage = false
        private var inBody = false
        private var inSection = false
        private var inSectionTitle = false
        private var currentBinaryId: String?
        private var currentTag = ""
        private var buffer = ""
        private var currentSection: Section?

        func parser(
            _ parser: XMLParser,
            didStartElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?,
            attributes attributeDict: [String: String]
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            currentTag = local
            buffer = ""
            switch local {
            case "title-info":
                inTitleInfo = true
            case "author" where inTitleInfo:
                inAuthor = true
            case "coverpage" where inTitleInfo:
                inCoverpage = true
            case "image" where inCoverpage:
                let href = attributeDict["l:href"] ?? attributeDict["xlink:href"] ?? attributeDict["href"] ?? ""
                if href.hasPrefix("#") {
                    coverBinaryId = String(href.dropFirst())
                }
            case "binary":
                currentBinaryId = attributeDict["id"]
            case "body":
                inBody = true
            case "section" where inBody:
                if let existing = currentSection, !existing.paragraphs.isEmpty {
                    sections.append(existing)
                }
                inSection = true
                currentSection = Section(title: "", paragraphs: [])
            case "title" where inSection:
                inSectionTitle = true
            default:
                break
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            buffer += string
        }

        func parser(
            _ parser: XMLParser,
            didEndElement elementName: String,
            namespaceURI: String?,
            qualifiedName qName: String?
        ) {
            let local = (elementName.split(separator: ":").last.map(String.init) ?? "").lowercased()
            let text = buffer.trimmingCharacters(in: .whitespacesAndNewlines)
            switch local {
            case "title-info":
                inTitleInfo = false
            case "author":
                inAuthor = false
            case "coverpage":
                inCoverpage = false
            case "book-title" where inTitleInfo && title.isEmpty:
                title = text
            case "first-name" where inAuthor:
                authorFirst = text
            case "last-name" where inAuthor:
                authorLast = text
            case "lang" where inTitleInfo:
                language = text
            case "binary":
                if let id = currentBinaryId, !text.isEmpty {
                    binaries[id] = text
                }
                currentBinaryId = nil
            case "title" where inSection:
                inSectionTitle = false
                if !text.isEmpty {
                    currentSection?.title = text
                }
            case "p":
                if inSectionTitle, !text.isEmpty {
                    let prev = currentSection?.title ?? ""
                    currentSection?.title = prev.isEmpty ? text : "\(prev) — \(text)"
                } else if inSection, !text.isEmpty {
                    currentSection?.paragraphs.append(text)
                } else if inBody, !text.isEmpty {
                    fallbackParagraphs.append(text)
                }
            case "section" where inSection:
                if let sec = currentSection, (!sec.paragraphs.isEmpty || !sec.title.isEmpty) {
                    sections.append(sec)
                }
                currentSection = nil
                inSection = false
            case "body":
                inBody = false
            default:
                break
            }
            buffer = ""
        }
    }
}

// MARK: - MOBI / PalmDOC Parser

private enum MobiParser {
    static func parse(url: URL, fallbackTitle: String) throws -> FlowBook {
        let data = try Data(contentsOf: url, options: .mappedIfSafe)
        guard data.count > 80 else {
            throw BookDocumentError.unreadable("MOBI file is truncated")
        }
        let numRecords = Int(readUInt16BE(data, at: 76))
        guard numRecords >= 2, data.count >= 78 + numRecords * 8 else {
            throw BookDocumentError.unreadable("Invalid PalmDB header in MOBI file")
        }
        var offsets: [Int] = []
        offsets.reserveCapacity(numRecords)
        for i in 0..<numRecords {
            offsets.append(Int(readUInt32BE(data, at: 78 + i * 8)))
        }
        func recordSlice(_ index: Int) -> Data {
            let start = offsets[index]
            let end = index + 1 < offsets.count ? offsets[index + 1] : data.count
            guard start >= 0, start <= end, end <= data.count else { return Data() }
            return data.subdata(in: start..<end)
        }

        let rec0 = recordSlice(0)
        guard rec0.count >= 16 else {
            throw BookDocumentError.unreadable("PalmDOC header missing")
        }
        let compression = readUInt16BE(rec0, at: 0)
        let textRecordCount = Int(readUInt16BE(rec0, at: 8))
        let encryption = readUInt16BE(rec0, at: 12)
        if encryption != 0 {
            throw BookDocumentError.unreadable("DRM-encrypted MOBI files are not supported")
        }
        guard compression == 1 || compression == 2 else {
            throw BookDocumentError.unreadable("Unsupported MOBI compression mode (\(compression))")
        }

        var encoding: String.Encoding = .windowsCP1252
        var parsedTitle = fallbackTitle
        var author = ""
        var firstImageIndex = numRecords
        var coverOffset: Int?
        var trailingFlags: UInt32 = 0

        if rec0.count >= 132,
           String(data: rec0.subdata(in: 16..<20), encoding: .ascii) == "MOBI"
        {
            let mobiLen = Int(readUInt32BE(rec0, at: 20))
            let textEnc = readUInt32BE(rec0, at: 28)
            encoding = textEnc == 65001 ? .utf8 : .windowsCP1252
            let fullNameOffset = Int(readUInt32BE(rec0, at: 84))
            let fullNameLen = Int(readUInt32BE(rec0, at: 88))
            if fullNameOffset > 0, fullNameLen > 0, fullNameOffset + fullNameLen <= rec0.count {
                let rawName = rec0.subdata(in: fullNameOffset..<(fullNameOffset + fullNameLen))
                if let s = String(data: rawName, encoding: encoding)?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty {
                    parsedTitle = s
                }
            }
            if rec0.count >= 112 {
                firstImageIndex = Int(readUInt32BE(rec0, at: 108))
            }
            let exthFlag = readUInt32BE(rec0, at: 128)
            if mobiLen >= 228, rec0.count >= 16 + 228 {
                trailingFlags = readUInt32BE(rec0, at: 16 + 224)
            }
            if (exthFlag & 0x40) != 0 {
                let exthStart = 16 + mobiLen
                if exthStart + 12 <= rec0.count,
                   String(data: rec0.subdata(in: exthStart..<(exthStart + 4)), encoding: .ascii) == "EXTH"
                {
                    let exthCount = Int(readUInt32BE(rec0, at: exthStart + 8))
                    var pos = exthStart + 12
                    for _ in 0..<exthCount {
                        guard pos + 8 <= rec0.count else { break }
                        let recType = readUInt32BE(rec0, at: pos)
                        let recLen = Int(readUInt32BE(rec0, at: pos + 4))
                        guard recLen >= 8, pos + recLen <= rec0.count else { break }
                        let payload = rec0.subdata(in: (pos + 8)..<(pos + recLen))
                        if recType == 100, author.isEmpty,
                           let s = String(data: payload, encoding: encoding)?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty
                        {
                            author = s
                        } else if recType == 503,
                                  let s = String(data: payload, encoding: encoding)?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty
                        {
                            parsedTitle = s
                        } else if recType == 201, payload.count == 4 {
                            coverOffset = Int(readUInt32BE(payload, at: 0))
                        }
                        pos += recLen
                    }
                }
            }
        }

        var combinedText = Data()
        let maxTextRecord = min(numRecords - 1, textRecordCount)
        if maxTextRecord >= 1 {
            for idx in 1...maxTextRecord {
                var slice = recordSlice(idx)
                slice = trimTrailingEntries(slice, flags: trailingFlags)
                if compression == 1 {
                    combinedText.append(slice)
                } else {
                    combinedText.append(decompressPalmDocLZ77(slice))
                }
            }
        }

        let rawString = String(data: combinedText, encoding: encoding)
            ?? String(data: combinedText, encoding: .utf8)
            ?? String(decoding: combinedText, as: UTF8.self)
        let htmlSlices = splitMobiHtml(rawString)
        var chapters: [FlowChapter] = []
        var toc: [DocumentChapter] = []
        for (idx, fragment) in htmlSlices.enumerated() {
            let html = fragment.lowercased().contains("<html")
                ? fragment
                : "<!doctype html><html><head><meta charset=\"utf-8\"></head><body>\(fragment)</body></html>"
            let plain = HtmlTextExtractor.extractPlainText(from: fragment)
            let title = plain.split(separator: "\n").first.map { String($0.prefix(48)) } ?? "Chapter \(idx + 1)"
            chapters.append(FlowChapter(index: idx, title: title, html: html, plainText: plain, baseURL: nil, fileURL: nil,
                                       path: FlowBook.partName(idx)))
            toc.append(DocumentChapter(title: title, page: Int32(idx), level: 0))
        }

        var coverData: Data?
        if let coverOffset {
            let target = firstImageIndex + coverOffset
            if target >= 0 && target < numRecords {
                coverData = recordSlice(target)
            }
        }

        return FlowBook(
            title: parsedTitle,
            author: author,
            language: "",
            chapters: chapters.isEmpty
                ? [FlowChapter(index: 0, title: parsedTitle, html: "<p></p>", plainText: "", baseURL: nil, fileURL: nil)]
                : chapters,
            toc: toc,
            coverData: coverData,
            ownVertical: false,
            cacheDir: nil
        )
    }

    private static func trimTrailingEntries(_ data: Data, flags: UInt32) -> Data {
        var end = data.count
        var mask = flags >> 1
        while mask != 0 && end > 0 {
            if (mask & 1) != 0 {
                var size = 0
                var shift = 0
                var pos = end - 1
                while pos >= 0 {
                    let b = Int(data[pos])
                    size |= (b & 0x7F) << shift
                    shift += 7
                    if (b & 0x80) != 0 { break }
                    pos -= 1
                }
                end = max(0, end - size)
            }
            mask >>= 1
        }
        if (flags & 1) != 0 && end > 0 {
            let multibyte = Int(data[end - 1] & 0x03) + 1
            end = max(0, end - multibyte)
        }
        return data.subdata(in: 0..<end)
    }

    private static func decompressPalmDocLZ77(_ input: Data) -> Data {
        var out = Data()
        out.reserveCapacity(input.count * 2)
        var i = 0
        while i < input.count {
            let c = Int(input[i])
            i += 1
            if c == 0 {
                out.append(0)
            } else if c <= 8 {
                let count = min(c, input.count - i)
                if count > 0 {
                    out.append(input.subdata(in: i..<(i + count)))
                    i += count
                }
            } else if c <= 0x7F {
                out.append(UInt8(c))
            } else if c >= 0xC0 {
                out.append(0x20)
                out.append(UInt8(c ^ 0x80))
            } else {
                guard i < input.count else { break }
                let next = Int(input[i])
                i += 1
                let pair = (c << 8) | next
                let distance = (pair >> 3) & 0x07FF
                let length = (pair & 0x07) + 3
                if distance == 0 || distance > out.count { continue }
                for _ in 0..<length {
                    let srcIdx = out.count - distance
                    out.append(out[srcIdx])
                }
            }
        }
        return out
    }

    private static func splitMobiHtml(_ raw: String) -> [String] {
        let byBreak = raw.components(separatedBy: "<mbp:pagebreak/>")
        if byBreak.count > 1 {
            return byBreak.filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        }
        let maxLen = 12_000
        if raw.count <= maxLen { return [raw] }
        var chunks: [String] = []
        var start = raw.startIndex
        while start < raw.endIndex {
            let candidate = raw.index(start, offsetBy: maxLen, limitedBy: raw.endIndex) ?? raw.endIndex
            var split = candidate
            if candidate < raw.endIndex,
               let closeP = raw.range(of: "</p>", options: [.caseInsensitive, .backwards], range: start..<candidate)
            {
                split = closeP.upperBound
            }
            chunks.append(String(raw[start..<split]))
            start = split
        }
        return chunks.isEmpty ? [raw] : chunks
    }

    private static func readUInt16BE(_ data: Data, at offset: Int) -> UInt16 {
        (UInt16(data[offset]) << 8) | UInt16(data[offset + 1])
    }

    private static func readUInt32BE(_ data: Data, at offset: Int) -> UInt32 {
        (UInt32(data[offset]) << 24)
            | (UInt32(data[offset + 1]) << 16)
            | (UInt32(data[offset + 2]) << 8)
            | UInt32(data[offset + 3])
    }
}

// MARK: - HTML Plain-Text Helper

enum HtmlTextExtractor {
    static func extractPlainText(from html: String) -> String {
        var text = html
        text = text.replacingOccurrences(of: "(?is)<head[^>]*>.*?</head>", with: " ", options: .regularExpression)
        text = text.replacingOccurrences(of: "(?is)<(script|style)[^>]*>.*?</\\1>", with: " ", options: .regularExpression)
        text = text.replacingOccurrences(of: "(?i)</(p|div|h[1-6]|li|tr|blockquote|section)>|<br\\s*/?>", with: "\n", options: .regularExpression)
        text = text.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        text = decodeEntities(text)
        let lines = text.components(separatedBy: .newlines)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        return lines.joined(separator: "\n")
    }

    static func decodeEntities(_ text: String) -> String {
        text.replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&apos;", with: "'")
    }
}

// MARK: - Kotlin ByteArray Interop

extension Data {
    func toKotlinByteArray() -> KotlinByteArray {
        let array = KotlinByteArray(size: Int32(count))
        for i in 0..<count {
            array.set(index: Int32(i), value: Int8(bitPattern: self[i]))
        }
        return array
    }

    init(kotlinBytes: KotlinByteArray) {
        let count = Int(kotlinBytes.size)
        var bytes = [UInt8](repeating: 0, count: count)
        for i in 0..<count {
            bytes[i] = UInt8(bitPattern: kotlinBytes.get(index: Int32(i)))
        }
        self.init(bytes)
    }
}
