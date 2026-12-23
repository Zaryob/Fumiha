import CoreGraphics
import Foundation
import FumihaKit
import UIKit

struct NotesExportOptions: Sendable {
    var includeChapter: Bool = true
    var includeTime: Bool = true
    var includePage: Bool = true
    var selectedIds: Set<String>? = nil
    /// The position each mark of an EPUB is shown under; its own page there is a chapter.
    var positions: [String: Int] = [:]

    init(state: UiState, selectedOnly: Bool) {
        self.includeChapter = state.b(path: "opt.expChapter", default: true)
        self.includeTime = state.b(path: "opt.expTime", default: true)
        self.includePage = state.b(path: "opt.expPage", default: true)
        if selectedOnly {
            let ids = state.strings(path: "r.notes.selected").filter { !$0.isEmpty }
            self.selectedIds = ids.isEmpty ? nil : Set(ids)
        } else {
            self.selectedIds = nil
        }
    }

    init(
        includeChapter: Bool = true,
        includeTime: Bool = true,
        includePage: Bool = true,
        selectedIds: Set<String>? = nil
    ) {
        self.includeChapter = includeChapter
        self.includeTime = includeTime
        self.includePage = includePage
        self.selectedIds = selectedIds
    }
}

enum ReaderNotesExporter {
    struct ParsedStroke {
        let width: Float
        let pageWidth: Float
        let color: String
        let kind: String
        let pts: String
        let paperAspect: Float
        let dash: String
        let text: String
    }

    static func hasNotesToExport(
        annotations: [CatalogAnnotationRecord],
        inkBySlot: [String: String],
        notebookText: String,
        selectedIds: Set<String>?
    ) -> Bool {
        if let selectedIds {
            return annotations.contains { selectedIds.contains($0.id) }
        }
        let hasInk = inkBySlot.values.contains { !decodeInk($0).isEmpty }
        return !annotations.isEmpty
            || !notebookText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || hasInk
    }

    static func hasInkToExport(inkBySlot: [String: String]) -> Bool {
        !orderedInkPages(inkBySlot: inkBySlot).isEmpty
    }

    static func notesFilename(book: Book, format: String) -> String {
        let rawTitle = book.title.trimmingCharacters(in: .whitespacesAndNewlines)
        let stem = sanitizeFilename(rawTitle.isEmpty ? (book.filename as NSString).deletingPathExtension : rawTitle)
        let ext = ["pdf", "md", "txt"].contains(format) ? format : "pdf"
        return "\(stem) - \(String(localized: "Notes")).\(ext)"
    }

    static func inkPdfFilename(book: Book) -> String {
        let rawTitle = book.title.trimmingCharacters(in: .whitespacesAndNewlines)
        let stem = sanitizeFilename(rawTitle.isEmpty ? (book.filename as NSString).deletingPathExtension : rawTitle)
        return "\(stem) - \(String(localized: "Handwriting")).pdf"
    }

    static func studyNotebookFilename(title: String, format: String) -> String {
        let raw = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let stem = sanitizeFilename(raw.isEmpty ? String(localized: "Notebook") : raw)
        let ext = ["pdf", "md", "txt"].contains(format) ? format : "pdf"
        return "\(stem).\(ext)"
    }

    static func writeStudyNotebook(
        to url: URL,
        format: String,
        title: String,
        fallbackTitle: String = String(localized: "Notebook"),
        entries: [StudyEntryView]
    ) throws {
        switch format {
        case "md":
            let content = renderStudyNotebookMarkdown(title: title, entries: entries)
            try content.write(to: url, atomically: true, encoding: .utf8)
        case "txt":
            let content = renderStudyNotebookPlainText(title: title, entries: entries)
            try content.write(to: url, atomically: true, encoding: .utf8)
        default:
            let data = renderStudyNotebookPdfData(title: title, fallbackTitle: fallbackTitle, entries: entries)
            try data.write(to: url, options: .atomic)
        }
    }

    static func renderStudyNotebookMarkdown(title: String, entries: [StudyEntryView]) -> String {
        var out = "# \(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? String(localized: "Notebook") : title)\n\n"
        for entry in entries {
            let quote = entry.quote.trimmingCharacters(in: .whitespacesAndNewlines)
            if !quote.isEmpty {
                for line in quote.components(separatedBy: .newlines) {
                    out += "> \(line)\n"
                }
                out += "\n"
            }
            let meta = [
                entry.bookTitle.trimmingCharacters(in: .whitespacesAndNewlines),
                entry.page > 0 ? String(localized: "p. \(Int(entry.page))") : "",
            ].filter { !$0.isEmpty }.joined(separator: " · ")
            if !meta.isEmpty {
                out += "*\(meta)*\n\n"
            }
            let body = entry.body.trimmingCharacters(in: .whitespacesAndNewlines)
            if !body.isEmpty {
                out += "\(body)\n\n"
            }
            let strokes = parsedStrokes(from: entry.inkStrokes)
            if !strokes.isEmpty {
                out += svgInk(label: meta.isEmpty ? "Sketch" : meta, strokes: strokes)
                out += "\n"
            }
            out += "---\n\n"
        }
        return out
    }

    static func renderStudyNotebookPlainText(title: String, entries: [StudyEntryView]) -> String {
        var out = "\(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? String(localized: "Notebook") : title)\n\n"
        for entry in entries {
            let quote = entry.quote.trimmingCharacters(in: .whitespacesAndNewlines)
            if !quote.isEmpty {
                out += "\"\(quote)\"\n"
            }
            let meta = [
                entry.bookTitle.trimmingCharacters(in: .whitespacesAndNewlines),
                entry.page > 0 ? String(localized: "p. \(Int(entry.page))") : "",
            ].filter { !$0.isEmpty }.joined(separator: " · ")
            if !meta.isEmpty {
                out += "[\(meta)]\n"
            }
            let body = entry.body.trimmingCharacters(in: .whitespacesAndNewlines)
            if !body.isEmpty {
                out += "\(body)\n"
            }
            if !entry.inkStrokes.isEmpty {
                out += "[\(String(localized: "Handwriting"))]\n"
            }
            out += "\n"
        }
        return out
    }

    static func mimeType(forFormat format: String) -> String {
        switch format {
        case "md": return "text/markdown"
        case "txt": return "text/plain"
        default: return "application/pdf"
        }
    }

    static func writeNotes(
        to url: URL,
        format: String,
        book: Book,
        annotations: [CatalogAnnotationRecord],
        inkBySlot: [String: String],
        notebookText: String,
        chapters: [DocumentChapter],
        options: NotesExportOptions
    ) throws {
        switch format {
        case "md":
            let content = renderMarkdown(
                book: book,
                annotations: annotations,
                inkBySlot: inkBySlot,
                notebookText: notebookText,
                chapters: chapters,
                options: options
            )
            try content.write(to: url, atomically: true, encoding: .utf8)
        case "txt":
            let content = renderPlainText(
                book: book,
                annotations: annotations,
                inkBySlot: inkBySlot,
                notebookText: notebookText,
                chapters: chapters,
                options: options
            )
            try content.write(to: url, atomically: true, encoding: .utf8)
        default:
            let data = renderNotesPdfData(
                book: book,
                annotations: annotations,
                inkBySlot: inkBySlot,
                notebookText: notebookText,
                chapters: chapters,
                options: options
            )
            try data.write(to: url, options: .atomic)
        }
    }

    static func renderMarkdown(
        book: Book,
        annotations: [CatalogAnnotationRecord],
        inkBySlot: [String: String],
        notebookText: String,
        chapters: [DocumentChapter],
        options: NotesExportOptions
    ) -> String {
        var out = ""
        let title = book.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? book.filename : book.title
        out += "# \(title)\n\n"
        let meta = [book.author ?? "", book.filename].filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        if !meta.isEmpty {
            out += "_\(meta.joined(separator: " · "))_\n\n"
        }

        let marks = filteredMarks(annotations, selectedIds: options.selectedIds)
        if !marks.isEmpty {
            out += "## \(String(localized: "Notes and highlights"))\n\n"
            for mark in marks {
                let heading = noteHeading(book: book, mark: mark, chapters: chapters, options: options)
                if !heading.isEmpty {
                    out += "### \(heading)\n\n"
                }
                let lines = mark.quote.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: .newlines)
                for line in lines {
                    out += "> \(line)\n"
                }
                out += "\n"
                let note = mark.note.trimmingCharacters(in: .whitespacesAndNewlines)
                if !note.isEmpty {
                    out += "\(note)\n\n"
                }
                let cardStrokes = decodeStrokeDicts(mark.ink)
                if !cardStrokes.isEmpty {
                    out += svgInk(label: heading.isEmpty ? "Ink" : heading, strokes: cardStrokes)
                    out += "\n"
                }
                out += "---\n\n"
            }
        }

        if options.selectedIds == nil {
            let trimmedNb = notebookText.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmedNb.isEmpty {
                out += "## \(String(localized: "Notebook"))\n\n\(trimmedNb)\n\n"
            }
            let pages = orderedInkPages(inkBySlot: inkBySlot)
            if !pages.isEmpty {
                out += "## \(String(localized: "Handwriting"))\n\n"
                for page in pages {
                    let label = page.slot == "notebook"
                        ? String(localized: "Notebook")
                        : (options.includePage ? String(localized: "Page \(page.displayNumber)") : "")
                    if !label.isEmpty {
                        out += "### \(label)\n\n"
                    }
                    for stroke in page.strokes where stroke.kind == "textbox" && !stroke.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        out += "\(stroke.text.trimmingCharacters(in: .whitespacesAndNewlines))\n\n"
                    }
                    out += svgInk(label: label.isEmpty ? "Ink" : label, strokes: page.strokes)
                    out += "\n"
                }
            }
        }
        return out
    }

    static func renderPlainText(
        book: Book,
        annotations: [CatalogAnnotationRecord],
        inkBySlot: [String: String],
        notebookText: String,
        chapters: [DocumentChapter],
        options: NotesExportOptions
    ) -> String {
        var out = ""
        let title = book.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? book.filename : book.title
        out += "\(title)\n"
        let meta = [book.author ?? "", book.filename].filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        if !meta.isEmpty {
            out += "\(meta.joined(separator: " · "))\n"
        }
        out += "\n"

        let marks = filteredMarks(annotations, selectedIds: options.selectedIds)
        if !marks.isEmpty {
            out += "\(String(localized: "Notes and highlights"))\n\n"
            for mark in marks {
                let heading = noteHeading(book: book, mark: mark, chapters: chapters, options: options)
                if !heading.isEmpty {
                    out += "[\(heading)]\n"
                }
                out += "\"\(mark.quote.trimmingCharacters(in: .whitespacesAndNewlines))\"\n"
                let note = mark.note.trimmingCharacters(in: .whitespacesAndNewlines)
                if !note.isEmpty {
                    out += "\(note)\n"
                }
                if !decodeStrokeDicts(mark.ink).isEmpty {
                    out += "[\(String(localized: "Handwriting"))]\n"
                }
                out += "\n"
            }
        }

        if options.selectedIds == nil {
            let trimmedNb = notebookText.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmedNb.isEmpty {
                out += "\(String(localized: "Notebook"))\n\n\(trimmedNb)\n\n"
            }
            let pages = orderedInkPages(inkBySlot: inkBySlot)
            if !pages.isEmpty {
                out += "\(String(localized: "Handwriting"))\n\n"
                for page in pages {
                    let pagePart = page.slot == "notebook"
                        ? String(localized: "Notebook")
                        : (options.includePage ? String(localized: "Page \(page.displayNumber)") : nil)
                    let header = [pagePart, String(localized: "\(page.strokes.count) strokes")].compactMap { $0 }.joined(separator: " · ")
                    out += "[\(header)]\n"
                    for stroke in page.strokes where stroke.kind == "textbox" && !stroke.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        out += "\(stroke.text.trimmingCharacters(in: .whitespacesAndNewlines))\n"
                    }
                    out += "\n"
                }
            }
        }
        return out
    }

    static func renderNotesPdfData(
        book: Book,
        annotations: [CatalogAnnotationRecord],
        inkBySlot: [String: String],
        notebookText: String,
        chapters: [DocumentChapter],
        options: NotesExportOptions
    ) -> Data {
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842)
        let margin: CGFloat = 48
        let textWidth = pageRect.width - 2 * margin
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)

        let titleAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia-Bold", size: 20) ?? UIFont.boldSystemFont(ofSize: 20),
            .foregroundColor: UIColor.black,
        ]
        let headingAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: 14, weight: .bold),
            .foregroundColor: UIColor.black,
        ]
        let subheadingAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: 11, weight: .bold),
            .foregroundColor: UIColor.black,
        ]
        let bodyAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia", size: 11.5) ?? UIFont.systemFont(ofSize: 11.5),
            .foregroundColor: UIColor.black,
        ]
        let quoteAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia-Italic", size: 11.5) ?? UIFont.italicSystemFont(ofSize: 11.5),
            .foregroundColor: UIColor.black,
        ]
        let captionAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: 9.5, weight: .regular),
            .foregroundColor: UIColor(white: 0.3, alpha: 1),
        ]

        return renderer.pdfData { pdfCtx in
            var hasStartedPage = false
            var y = margin

            func beginNewPage() {
                pdfCtx.beginPage()
                hasStartedPage = true
                UIColor.white.setFill()
                pdfCtx.fill(pageRect)
                y = margin
            }

            func ensurePage() {
                if !hasStartedPage { beginNewPage() }
            }

            func drawText(_ text: String, attrs: [NSAttributedString.Key: Any], indent: CGFloat = 0, quoteRule: Bool = false, after: CGFloat = 6) {
                let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !trimmed.isEmpty else { return }
                let width = max(40, textWidth - indent)
                let attrStr = NSAttributedString(string: trimmed, attributes: attrs)
                let framesetter = CTFramesetterCreateWithAttributedString(attrStr)
                var charIndex = 0
                let totalLen = attrStr.length

                while charIndex < totalLen {
                    ensurePage()
                    var availH = pageRect.height - margin - y
                    if availH < 18 {
                        beginNewPage()
                        availH = pageRect.height - margin - y
                    }
                    let path = CGPath(rect: CGRect(x: margin + indent, y: 0, width: width, height: availH), transform: nil)
                    let frame = CTFramesetterCreateFrame(framesetter, CFRange(location: charIndex, length: 0), path, nil)
                    let visible = CTFrameGetVisibleStringRange(frame)
                    if visible.length <= 0 {
                        if y > margin {
                            beginNewPage()
                            continue
                        }
                        break
                    }
                    let lines = CTFrameGetLines(frame) as? [CTLine] ?? []
                    var drawnHeight: CGFloat = 0
                    for line in lines {
                        var ascent: CGFloat = 0
                        var descent: CGFloat = 0
                        var leading: CGFloat = 0
                        CTLineGetTypographicBounds(line, &ascent, &descent, &leading)
                        let lineH = ceil(ascent + descent + max(2, leading))
                        drawnHeight += lineH
                    }
                    drawnHeight = max(drawnHeight, 14)

                    let cg = pdfCtx.cgContext
                    cg.saveGState()
                    // Flip CoreText local box into UIKit top-down coordinates cleanly.
                    cg.translateBy(x: 0, y: y + availH)
                    cg.scaleBy(x: 1, y: -1)
                    CTFrameDraw(frame, cg)
                    cg.restoreGState()

                    if quoteRule {
                        cg.setFillColor(UIColor(white: 0.7, alpha: 1).cgColor)
                        cg.fill(CGRect(x: margin + indent - 10, y: y, width: 2, height: drawnHeight))
                    }
                    y += drawnHeight
                    charIndex += visible.length
                    if charIndex < totalLen {
                        beginNewPage()
                    }
                }
                y += after
            }

            func drawRule() {
                ensurePage()
                if y + 12 > pageRect.height - margin {
                    beginNewPage()
                }
                y += 4
                pdfCtx.cgContext.setFillColor(UIColor(white: 0.75, alpha: 1).cgColor)
                pdfCtx.cgContext.fill(CGRect(x: margin, y: y, width: textWidth, height: 0.75))
                y += 10
            }

            func drawInkBlock(_ strokes: [ParsedStroke], label: String?) {
                guard !strokes.isEmpty else { return }
                let defaultAspect = CGFloat(UiStateKt.READER_INK_WIDTH) / CGFloat(UiStateKt.READER_INK_HEIGHT)
                let aspect = CGFloat(strokes.first(where: { $0.paperAspect >= 0.1 && $0.paperAspect <= 10.0 })?.paperAspect ?? Float(defaultAspect))
                let maxH = pageRect.height - 2 * margin - 24
                let w = min(textWidth, maxH * aspect)
                let h = w / aspect
                if !hasStartedPage || y + h + 24 > pageRect.height - margin {
                    beginNewPage()
                }
                if let label, !label.isEmpty {
                    drawText(label, attrs: captionAttrs, after: 4)
                }
                let box = CGRect(x: margin + (textWidth - w) / 2, y: y, width: w, height: h)
                let cg = pdfCtx.cgContext
                cg.setStrokeColor(UIColor(white: 0.72, alpha: 1).cgColor)
                cg.setLineWidth(0.75)
                cg.stroke(box)
                drawStrokes(strokes, in: box, context: cg)
                y += h + 12
            }

            let title = book.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? book.filename : book.title
            drawText(title, attrs: titleAttrs, after: 4)
            let meta = [book.author ?? "", book.filename].filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }.joined(separator: " · ")
            drawText(meta, attrs: captionAttrs, after: 14)

            let marks = filteredMarks(annotations, selectedIds: options.selectedIds)
            if !marks.isEmpty {
                drawText(String(localized: "Notes and highlights"), attrs: headingAttrs, after: 8)
                for mark in marks {
                    let heading = noteHeading(book: book, mark: mark, chapters: chapters, options: options)
                    drawText(heading, attrs: subheadingAttrs, after: 3)
                    drawText(mark.quote, attrs: quoteAttrs, indent: 14, quoteRule: true, after: 4)
                    if !mark.note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        drawText(mark.note, attrs: bodyAttrs, after: 4)
                    }
                    let cardStrokes = decodeStrokeDicts(mark.ink)
                    drawInkBlock(cardStrokes, label: nil)
                    drawRule()
                }
            }

            if options.selectedIds == nil {
                if !notebookText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    y += 6
                    drawText(String(localized: "Notebook"), attrs: headingAttrs, after: 8)
                    drawText(notebookText, attrs: bodyAttrs, after: 10)
                }
                let pages = orderedInkPages(inkBySlot: inkBySlot)
                if !pages.isEmpty {
                    y += 6
                    drawText(String(localized: "Handwriting"), attrs: headingAttrs, after: 8)
                    for page in pages {
                        let label = page.slot == "notebook"
                            ? String(localized: "Notebook")
                            : (options.includePage ? String(localized: "Page \(page.displayNumber)") : nil)
                        drawInkBlock(page.strokes, label: label)
                    }
                }
            }

            if !hasStartedPage {
                beginNewPage()
            }
        }
    }

    static func renderStudyNotebookPdfData(
        title: String,
        fallbackTitle: String = String(localized: "Notebook"),
        entries: [StudyEntryView]
    ) -> Data {
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842)
        let margin: CGFloat = 48
        let textWidth = pageRect.width - 2 * margin
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)

        let titleAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia-Bold", size: 20) ?? UIFont.boldSystemFont(ofSize: 20),
            .foregroundColor: UIColor.black,
        ]
        let bodyAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia", size: 11.5) ?? UIFont.systemFont(ofSize: 11.5),
            .foregroundColor: UIColor.black,
        ]
        let quoteAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont(name: "Georgia-Italic", size: 11.5) ?? UIFont.italicSystemFont(ofSize: 11.5),
            .foregroundColor: UIColor.black,
        ]
        let captionAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: 9.5, weight: .regular),
            .foregroundColor: UIColor(white: 0.3, alpha: 1),
        ]

        return renderer.pdfData { pdfCtx in
            var hasStartedPage = false
            var y = margin

            func beginNewPage() {
                pdfCtx.beginPage()
                hasStartedPage = true
                UIColor.white.setFill()
                pdfCtx.fill(pageRect)
                y = margin
            }

            func ensurePage() {
                if !hasStartedPage { beginNewPage() }
            }

            func drawText(_ text: String, attrs: [NSAttributedString.Key: Any], indent: CGFloat = 0, quoteRule: Bool = false, after: CGFloat = 6) {
                let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !trimmed.isEmpty else { return }
                let width = max(40, textWidth - indent)
                let attrStr = NSAttributedString(string: trimmed, attributes: attrs)
                let framesetter = CTFramesetterCreateWithAttributedString(attrStr)
                var charIndex = 0
                let totalLen = attrStr.length

                while charIndex < totalLen {
                    ensurePage()
                    var availH = pageRect.height - margin - y
                    if availH < 18 {
                        beginNewPage()
                        availH = pageRect.height - margin - y
                    }
                    let path = CGPath(rect: CGRect(x: margin + indent, y: 0, width: width, height: availH), transform: nil)
                    let frame = CTFramesetterCreateFrame(framesetter, CFRange(location: charIndex, length: 0), path, nil)
                    let visible = CTFrameGetVisibleStringRange(frame)
                    if visible.length <= 0 {
                        if y > margin {
                            beginNewPage()
                            continue
                        }
                        break
                    }
                    let lines = CTFrameGetLines(frame) as? [CTLine] ?? []
                    var drawnHeight: CGFloat = 0
                    for line in lines {
                        var ascent: CGFloat = 0
                        var descent: CGFloat = 0
                        var leading: CGFloat = 0
                        CTLineGetTypographicBounds(line, &ascent, &descent, &leading)
                        drawnHeight += ceil(ascent + descent + max(2, leading))
                    }
                    drawnHeight = max(drawnHeight, 14)

                    let cg = pdfCtx.cgContext
                    cg.saveGState()
                    cg.translateBy(x: 0, y: y + availH)
                    cg.scaleBy(x: 1, y: -1)
                    CTFrameDraw(frame, cg)
                    cg.restoreGState()

                    if quoteRule {
                        cg.setFillColor(UIColor(white: 0.7, alpha: 1).cgColor)
                        cg.fill(CGRect(x: margin + indent - 10, y: y, width: 2, height: drawnHeight))
                    }
                    y += drawnHeight
                    charIndex += visible.length
                    if charIndex < totalLen {
                        beginNewPage()
                    }
                }
                y += after
            }

            func drawRule() {
                ensurePage()
                if y + 12 > pageRect.height - margin {
                    beginNewPage()
                }
                y += 4
                pdfCtx.cgContext.setFillColor(UIColor(white: 0.75, alpha: 1).cgColor)
                pdfCtx.cgContext.fill(CGRect(x: margin, y: y, width: textWidth, height: 0.75))
                y += 10
            }

            func drawInkBlock(_ strokes: [ParsedStroke]) {
                guard !strokes.isEmpty else { return }
                let defaultAspect = CGFloat(UiStateKt.READER_INK_WIDTH) / CGFloat(UiStateKt.READER_INK_HEIGHT)
                let aspect = CGFloat(strokes.first(where: { $0.paperAspect >= 0.1 && $0.paperAspect <= 10.0 })?.paperAspect ?? Float(defaultAspect))
                let maxH = pageRect.height - 2 * margin - 24
                let w = min(textWidth, maxH * aspect)
                let h = w / aspect
                if !hasStartedPage || y + h + 24 > pageRect.height - margin {
                    beginNewPage()
                }
                let box = CGRect(x: margin + (textWidth - w) / 2, y: y, width: w, height: h)
                let cg = pdfCtx.cgContext
                cg.setStrokeColor(UIColor(white: 0.72, alpha: 1).cgColor)
                cg.setLineWidth(0.75)
                cg.stroke(box)
                drawStrokes(strokes, in: box, context: cg)
                y += h + 12
            }

            let resolvedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? fallbackTitle : title
            drawText(resolvedTitle, attrs: titleAttrs, after: 14)
            for entry in entries {
                if !entry.quote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    drawText(entry.quote, attrs: quoteAttrs, indent: 14, quoteRule: true, after: 3)
                }
                let meta = [
                    entry.bookTitle.trimmingCharacters(in: .whitespacesAndNewlines),
                    entry.page > 0 ? String(localized: "p. \(Int(entry.page))") : "",
                ].filter { !$0.isEmpty }.joined(separator: " · ")
                if !meta.isEmpty {
                    drawText(meta, attrs: captionAttrs, after: 6)
                }
                if !entry.body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    drawText(entry.body, attrs: bodyAttrs, after: 6)
                }
                drawInkBlock(parsedStrokes(from: entry.inkStrokes))
                drawRule()
            }
            if !hasStartedPage {
                beginNewPage()
            }
        }
    }

    private static func parsedStrokes(from strokes: [DemoStroke]) -> [ParsedStroke] {
        strokes.compactMap { stroke in
            let pts = stroke.pts.trimmingCharacters(in: .whitespacesAndNewlines)
            guard stroke.w.isFinite, stroke.w > 0, !pts.isEmpty else { return nil }
            let pw = stroke.pageWidth > 0 ? stroke.pageWidth : stroke.w
            return ParsedStroke(
                width: stroke.w,
                pageWidth: pw,
                color: stroke.c,
                kind: stroke.kind,
                pts: pts,
                paperAspect: stroke.paperAspect,
                dash: stroke.dash,
                text: stroke.text
            )
        }
    }

    static func renderInkPdfData(title: String, inkBySlot: [String: String]) -> Data? {
        let pages = orderedInkPages(inkBySlot: inkBySlot)
        guard !pages.isEmpty else { return nil }
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842)
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)
        let headerAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.systemFont(ofSize: 14, weight: .regular),
            .foregroundColor: UIColor.black,
        ]
        let defaultAspect = CGFloat(UiStateKt.READER_INK_WIDTH) / CGFloat(UiStateKt.READER_INK_HEIGHT)
        return renderer.pdfData { pdfCtx in
            for page in pages {
                pdfCtx.beginPage()
                UIColor.white.setFill()
                pdfCtx.fill(pageRect)
                NSString(string: title).draw(
                    in: CGRect(x: 36, y: 28, width: 523, height: 22),
                    withAttributes: headerAttrs
                )
                let label = page.slot == "notebook" ? String(localized: "Notebook") : String(localized: "Page \(page.displayNumber)")
                NSString(string: label).draw(
                    in: CGRect(x: 36, y: 50, width: 523, height: 22),
                    withAttributes: headerAttrs
                )
                let aspect = CGFloat(page.strokes.first(where: { $0.paperAspect >= 0.1 && $0.paperAspect <= 10.0 })?.paperAspect ?? Float(defaultAspect))
                let w = min(523, 730 * aspect)
                let h = w / aspect
                let box = CGRect(x: (595 - w) / 2, y: 76 + (730 - h) / 2, width: w, height: h)
                drawStrokes(page.strokes, in: box, context: pdfCtx.cgContext)
            }
        }
    }

    // MARK: - Helpers

    private struct InkPdfPage {
        let slot: String
        let order: Int
        let displayNumber: Int
        let strokes: [ParsedStroke]
    }

    private static func orderedInkPages(inkBySlot: [String: String]) -> [InkPdfPage] {
        inkBySlot.compactMap { slot, raw in
            let strokes = decodeInk(raw)
            guard !strokes.isEmpty else { return nil }
            if slot == "notebook" {
                return InkPdfPage(slot: slot, order: Int.max, displayNumber: 0, strokes: strokes)
            }
            guard let num = Int(slot), num > 0 else { return nil }
            return InkPdfPage(slot: slot, order: num, displayNumber: Int(UiStateKt.inkSheetPage(sheet: Int32(num))), strokes: strokes)
        }.sorted { $0.order < $1.order }
    }

    static func decodeInk(_ raw: String) -> [ParsedStroke] {
        guard let data = raw.data(using: .utf8),
              let array = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return []
        }
        return decodeStrokeDicts(array)
    }

    private static func decodeStrokeDicts(_ dicts: [[String: Any]]) -> [ParsedStroke] {
        dicts.compactMap { dict in
            guard let w = (dict["w"] as? NSNumber)?.floatValue, w.isFinite, w > 0,
                  let pts = dict["pts"] as? String, !pts.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
                return nil
            }
            let pageW = (dict["pageWidth"] as? NSNumber)?.floatValue ?? 0
            let color = dict["c"] as? String ?? "#000"
            let kindRaw = dict["kind"] as? String ?? ""
            let kind = kindRaw.isEmpty ? (color == "#E4C680" ? "marker" : "") : kindRaw
            let aspect = (dict["paperAspect"] as? NSNumber)?.floatValue ?? 0
            let dash = dict["dash"] as? String ?? ""
            let text = dict["text"] as? String ?? ""
            return ParsedStroke(width: w, pageWidth: pageW > 0 ? pageW : w, color: color, kind: kind, pts: pts, paperAspect: aspect, dash: dash, text: text)
        }
    }

    private static func filteredMarks(_ annotations: [CatalogAnnotationRecord], selectedIds: Set<String>?) -> [CatalogAnnotationRecord] {
        annotations
            .filter { selectedIds == nil || selectedIds!.contains($0.id) }
            .sorted { $0.page < $1.page }
    }

    private static func noteHeading(
        book: Book,
        mark: CatalogAnnotationRecord,
        chapters: [DocumentChapter],
        options: NotesExportOptions
    ) -> String {
        let label = mark.style == "underline" || mark.style == "strike" || mark.style == "wavy" ? String(localized: "Underlined") : String(localized: "Highlight")
        let pageNum = Int(mark.page)
        var chapterName: String? = mark.chapter.trimmingCharacters(in: .whitespacesAndNewlines)
        if chapterName?.isEmpty != false, pageNum > 0 {
            chapterName = chapters.last(where: { Int($0.page) <= pageNum })?.title.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let pageLabel: String? = pageNum > 0
            ? (book.format.uppercased() == "PDF" ? String(localized: "Page \(pageNum)") : String(localized: "Position \(options.positions[mark.id] ?? pageNum)"))
            : nil
        var timeLabel: String? = nil
        if mark.createdAt > 0 {
            let df = DateFormatter()
            df.dateFormat = "yyyy-MM-dd HH:mm"
            timeLabel = df.string(from: Date(timeIntervalSince1970: TimeInterval(mark.createdAt) / 1000.0))
        }
        var parts: [String] = [label]
        if options.includeChapter, let ch = chapterName, !ch.isEmpty { parts.append(ch) }
        if options.includePage, let pg = pageLabel, !pg.isEmpty { parts.append(pg) }
        if options.includeTime, let tm = timeLabel, !tm.isEmpty { parts.append(tm) }
        return parts.joined(separator: " · ")
    }

    private static func drawStrokes(_ strokes: [ParsedStroke], in box: CGRect, context cg: CGContext) {
        cg.saveGState()
        cg.clip(to: box)
        let inkW = CGFloat(UiStateKt.READER_INK_WIDTH)
        let inkH = CGFloat(UiStateKt.READER_INK_HEIGHT)

        for stroke in strokes {
            let samples = InkSamplesKt.parseInkSamples(encoded: stroke.pts)
                .filter { $0.x.isFinite && $0.y.isFinite }
            guard let first = samples.first else { continue }
            let color = uiColor(hex: stroke.color)
            let alpha = CGFloat(UiStateKt.inkStrokeOpacity(kind: stroke.kind, width: stroke.width))
            let lineWidth = CGFloat(stroke.pageWidth) * box.width / inkW

            cg.saveGState()
            cg.setBlendMode(UiStateKt.inkMultipliesOntoPage(kind: stroke.kind) ? .multiply : .normal)
            cg.setLineCap(.round)
            cg.setLineJoin(.round)
            cg.setLineWidth(lineWidth)
            let strokeColor = color.withAlphaComponent(alpha).cgColor
            cg.setStrokeColor(strokeColor)
            cg.setFillColor(strokeColor)

            if let dashes = UiStateKt.shapeDashIntervals(style: stroke.dash, width: Float(lineWidth)) {
                let lengths: [CGFloat] = (0..<Int(dashes.size)).map { CGFloat(dashes.get(index: Int32($0))) }
                cg.setLineDash(phase: 0, lengths: lengths)
            }

            func pt(_ sample: InkSample) -> CGPoint {
                CGPoint(x: box.minX + CGFloat(sample.x) * box.width / inkW,
                        y: box.minY + CGFloat(sample.y) * box.height / inkH)
            }

            let trimmedText = stroke.text.trimmingCharacters(in: .whitespacesAndNewlines)
            if stroke.kind == "textbox", !trimmedText.isEmpty {
                let origin = pt(first)
                let fontSize = max(8, CGFloat(stroke.width) * 1.8 * box.width / inkW)
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: UIFont.systemFont(ofSize: fontSize),
                    .foregroundColor: color.withAlphaComponent(alpha),
                ]
                for (idx, line) in stroke.text.components(separatedBy: .newlines).enumerated() {
                    NSString(string: line).draw(at: CGPoint(x: origin.x, y: origin.y + CGFloat(idx) * fontSize * 1.25), withAttributes: attrs)
                }
            } else if stroke.kind == "fill", samples.count >= 3 {
                let p = UIBezierPath()
                p.move(to: pt(first))
                for s in samples.dropFirst() { p.addLine(to: pt(s)) }
                p.close()
                cg.addPath(p.cgPath)
                cg.fillPath()
            } else if samples.count == 1 {
                let c = pt(first)
                cg.fillEllipse(in: CGRect(x: c.x - lineWidth / 2, y: c.y - lineWidth / 2, width: lineWidth, height: lineWidth))
            } else {
                let p = UIBezierPath()
                p.move(to: pt(first))
                for s in samples.dropFirst() { p.addLine(to: pt(s)) }
                cg.addPath(p.cgPath)
                cg.strokePath()
            }
            cg.restoreGState()
        }
        cg.restoreGState()
    }

    private static func svgInk(label: String, strokes: [ParsedStroke]) -> String {
        guard !strokes.isEmpty else { return "" }
        let inkW = Float(UiStateKt.READER_INK_WIDTH)
        let inkH = Float(UiStateKt.READER_INK_HEIGHT)
        let aspect = strokes.first(where: { $0.paperAspect >= 0.1 && $0.paperAspect <= 10.0 })?.paperAspect
        let outH = aspect.map { Int(inkW / $0) } ?? Int(inkH)
        var svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" role=\"img\" aria-label=\"\(htmlEscape(label))\" viewBox=\"0 0 \(Int(inkW)) \(Int(inkH))\" width=\"\(Int(inkW))\" height=\"\(outH)\" preserveAspectRatio=\"none\">\n"
        for stroke in strokes {
            let pts = InkSamplesKt.parseInkSamples(encoded: stroke.pts)
                .filter { $0.x >= 0 && $0.x <= inkW && $0.y >= 0 && $0.y <= inkH }
            guard let first = pts.first else { continue }
            let opacity = UiStateKt.inkStrokeOpacity(kind: stroke.kind, width: stroke.width)
            let w = stroke.pageWidth > 0 ? stroke.pageWidth : stroke.width
            if stroke.kind == "textbox", !stroke.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                let fs = max(12, stroke.width * 1.8)
                for (i, line) in stroke.text.components(separatedBy: .newlines).enumerated() {
                    let y = first.y + Float(i) * fs * 1.25
                    svg += "<text x=\"\(first.x)\" y=\"\(y)\" fill=\"\(stroke.color)\" font-size=\"\(fs)\" font-family=\"sans-serif\">\(htmlEscape(line))</text>\n"
                }
            } else if stroke.kind == "fill", pts.count >= 3 {
                let coords = pts.map { "\($0.x),\($0.y)" }.joined(separator: " ")
                svg += "<polygon points=\"\(coords)\" fill=\"\(stroke.color)\" opacity=\"\(opacity)\"/>\n"
            } else if pts.count == 1 {
                let r = w * InkSamplesKt.inkWidthFactor(pressure: first.pressure) / 2
                svg += "<circle cx=\"\(first.x)\" cy=\"\(first.y)\" r=\"\(r)\" fill=\"\(stroke.color)\" opacity=\"\(opacity)\"/>\n"
            } else {
                let coords = pts.map { "\($0.x),\($0.y)" }.joined(separator: " ")
                svg += "<polyline points=\"\(coords)\" fill=\"none\" stroke=\"\(stroke.color)\" stroke-width=\"\(w)\" stroke-linecap=\"round\" stroke-linejoin=\"round\" opacity=\"\(opacity)\"/>\n"
            }
        }
        svg += "</svg>\n"
        return svg
    }

    private static func uiColor(hex raw: String) -> UIColor {
        var hex = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if hex.hasPrefix("#") { hex.removeFirst() }
        if hex.count == 3 {
            hex = hex.map { "\($0)\($0)" }.joined()
        }
        guard hex.count == 6, let val = UInt64(hex, radix: 16) else { return .black }
        return UIColor(
            red: CGFloat((val >> 16) & 0xFF) / 255.0,
            green: CGFloat((val >> 8) & 0xFF) / 255.0,
            blue: CGFloat(val & 0xFF) / 255.0,
            alpha: 1.0
        )
    }

    private static func sanitizeFilename(_ name: String) -> String {
        let cleaned = name.unicodeScalars.map { scalar -> String in
            if scalar == "/" || scalar == "\\" || CharacterSet.controlCharacters.contains(scalar) {
                return "_"
            }
            return String(scalar)
        }.joined()
        let limited = String(cleaned.prefix(100)).trimmingCharacters(in: .whitespacesAndNewlines)
        return limited.isEmpty ? "book" : limited
    }

    private static func htmlEscape(_ s: String) -> String {
        s.replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
    }
}
