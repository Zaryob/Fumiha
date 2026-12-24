import CoreGraphics
import Foundation
import PDFKit
import UIKit
#if canImport(WidgetKit)
import WidgetKit
#endif

struct WidgetBookItem: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let title: String
    let author: String
    let progress: Int
    let format: String
    let coverFilename: String?
}

struct WidgetNotebookItem: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let title: String
    let pageCount: Int
    let updatedAtMs: Int64
    let template: String
    let thumbFilename: String?
}

struct FumihaWidgetSnapshot: Codable, Sendable {
    let updatedAt: Date
    let books: [WidgetBookItem]
    let notebooks: [WidgetNotebookItem]
}

enum WidgetSnapshotStore {
    static let appGroupID = "group.io.github.zaryob.fumiha"
    private static let snapshotFilename = "widget-snapshot.json"
    private static let coverMaxWidth: CGFloat = 180
    private static let coverMaxHeight: CGFloat = 260
    private static let scrapWidth: CGFloat = 1000
    private static let scrapHeight: CGFloat = 1400

    struct BookInput: Sendable {
        let id: String
        let title: String
        let author: String
        let progress: Int
        let format: String
        let lastOpened: Date
        let added: Date
        let coverFileURL: URL
        let bookFileURL: URL
    }

    struct NotebookInput: Sendable {
        let id: String
        let title: String
        let template: String
        let cover: String
        let updatedAtMs: Int64
        let pageCount: Int
        let firstPagePayload: String?
    }

    static func containerDirectory(baseURL: URL? = nil) -> URL {
        if let baseURL { return baseURL }
        if let shared = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroupID) {
            return shared.appendingPathComponent("WidgetCache", isDirectory: true)
        }
        let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        return caches.appendingPathComponent("FumihaWidgetCache", isDirectory: true)
    }

    /// Opened books newest-first; if fewer than [limit], recently added unopened books fill the rest.
    static func recentBooks(_ books: [BookInput], limit: Int = 8) -> [BookInput] {
        let opened = books
            .filter { $0.lastOpened.timeIntervalSince1970 > 0 }
            .sorted { $0.lastOpened > $1.lastOpened }
        let added = books
            .filter { $0.lastOpened.timeIntervalSince1970 <= 0 }
            .sorted { $0.added > $1.added }
        return Array((opened + added).prefix(max(0, limit)))
    }

    static func loadSnapshot(baseURL: URL? = nil) -> FumihaWidgetSnapshot? {
        let url = containerDirectory(baseURL: baseURL).appendingPathComponent(snapshotFilename)
        guard let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(FumihaWidgetSnapshot.self, from: data)
    }

    static func imageURL(filename: String?, baseURL: URL? = nil) -> URL? {
        guard let filename, !filename.isEmpty else { return nil }
        let url = containerDirectory(baseURL: baseURL).appendingPathComponent(filename)
        return FileManager.default.fileExists(atPath: url.path) ? url : nil
    }

    static func saveSnapshot(
        books: [BookInput],
        notebooks: [NotebookInput],
        baseURL: URL? = nil,
        reloadTimelines: Bool = true
    ) {
        let dir = containerDirectory(baseURL: baseURL)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)

        var keepFiles = Set<String>([snapshotFilename])
        let bookItems: [WidgetBookItem] = recentBooks(books, limit: 8).map { book in
            let safeName = "book-\(sanitize(book.id)).png"
            let dest = dir.appendingPathComponent(safeName)
            var coverFilename: String? = nil
            if let png = renderedFramedCoverPNG(for: book) {
                try? png.write(to: dest, options: .atomic)
                keepFiles.insert(safeName)
                coverFilename = safeName
            }
            let displayTitle = book.title.trimmingCharacters(in: .whitespacesAndNewlines)
            return WidgetBookItem(
                id: book.id,
                title: displayTitle.isEmpty ? book.bookFileURL.lastPathComponent : displayTitle,
                author: book.author.trimmingCharacters(in: .whitespacesAndNewlines),
                progress: max(0, min(100, book.progress)),
                format: book.format.uppercased(),
                coverFilename: coverFilename
            )
        }

        let orderedNotebooks = notebooks
            .sorted { $0.updatedAtMs > $1.updatedAtMs }
            .prefix(8)
        let notebookItems: [WidgetNotebookItem] = orderedNotebooks.map { nb in
            let safeName = "nb-\(sanitize(nb.id)).png"
            let dest = dir.appendingPathComponent(safeName)
            var thumbFilename: String? = nil
            if let png = renderNotebookThumbnailPNG(nb) {
                try? png.write(to: dest, options: .atomic)
                keepFiles.insert(safeName)
                thumbFilename = safeName
            }
            return WidgetNotebookItem(
                id: nb.id,
                title: nb.title.trimmingCharacters(in: .whitespacesAndNewlines),
                pageCount: max(1, nb.pageCount),
                updatedAtMs: nb.updatedAtMs,
                template: nb.template,
                thumbFilename: thumbFilename
            )
        }

        let snapshot = FumihaWidgetSnapshot(updatedAt: Date(), books: bookItems, notebooks: notebookItems)
        if let encoded = try? JSONEncoder().encode(snapshot) {
            try? encoded.write(to: dir.appendingPathComponent(snapshotFilename), options: .atomic)
        }

        if let files = try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) {
            for url in files where !keepFiles.contains(url.lastPathComponent) {
                try? FileManager.default.removeItem(at: url)
            }
        }

        if reloadTimelines {
            #if canImport(WidgetKit)
            WidgetCenter.shared.reloadAllTimelines()
            #endif
        }
    }

    private static func renderedFramedCoverPNG(for book: BookInput) -> Data? {
        var sourceImage: UIImage?
        if let data = try? Data(contentsOf: book.coverFileURL), !data.isEmpty {
            sourceImage = UIImage(data: data)
        } else if book.format.uppercased() == "PDF",
                  let pdf = PDFDocument(url: book.bookFileURL),
                  let firstPage = pdf.page(at: 0) {
            sourceImage = firstPage.thumbnail(of: CGSize(width: coverMaxWidth, height: coverMaxHeight), for: .cropBox)
        }
        guard let image = sourceImage, image.size.width > 0, image.size.height > 0 else { return nil }
        let scale = min(1.0, min(coverMaxWidth / image.size.width, coverMaxHeight / image.size.height))
        let w = max(1, (image.size.width * scale).rounded())
        let h = max(1, (image.size.height * scale).rounded())
        let size = CGSize(width: w, height: h)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let rendered = UIGraphicsImageRenderer(size: size, format: format).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: size))
            image.draw(in: CGRect(origin: .zero, size: size))
            UIColor(red: 0x1E / 255.0, green: 0x1D / 255.0, blue: 0x1B / 255.0, alpha: 1).setStroke()
            let cg = ctx.cgContext
            cg.setLineWidth(2)
            cg.stroke(CGRect(x: 1, y: 1, width: w - 2, height: h - 2))
        }
        return rendered.pngData()
    }

    private static func renderNotebookThumbnailPNG(_ nb: NotebookInput) -> Data? {
        var pageDict: [String: Any]?
        if let raw = nb.firstPagePayload, let data = raw.data(using: .utf8) {
            pageDict = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        }
        let template = (pageDict?["template"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? nb.template
        let landscape = (pageDict?["landscape"] as? Bool) ?? false
        let pageW: CGFloat = landscape ? scrapHeight : scrapWidth
        let pageH: CGFloat = landscape ? scrapWidth : scrapHeight
        let targetSize = CGSize(width: 150, height: 210)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let image = UIGraphicsImageRenderer(size: targetSize, format: format).image { ctx in
            let cg = ctx.cgContext
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: targetSize))

            let scale = min(targetSize.width / pageW, targetSize.height / pageH)
            let drawW = pageW * scale
            let drawH = pageH * scale
            let originX = (targetSize.width - drawW) / 2
            let originY = (targetSize.height - drawH) / 2

            cg.saveGState()
            cg.translateBy(x: originX, y: originY)
            cg.clip(to: CGRect(x: 0, y: 0, width: drawW, height: drawH))
            drawPaperPattern(template: template, width: drawW, height: drawH, scale: scale, cg: cg)

            if let items = pageDict?["items"] as? [[String: Any]] {
                let boxColor = UIColor(white: 0.54, alpha: 1).cgColor
                let lineColor = UIColor(white: 0.71, alpha: 1).cgColor
                for item in items {
                    let x = CGFloat((item["x"] as? NSNumber)?.doubleValue ?? 0) * scale
                    let y = CGFloat((item["y"] as? NSNumber)?.doubleValue ?? 0) * scale
                    let w = CGFloat((item["w"] as? NSNumber)?.doubleValue ?? 460) * scale
                    let h = max(CGFloat((item["h"] as? NSNumber)?.doubleValue ?? 60), 60) * scale
                    let kind = item["kind"] as? String ?? "text"
                    if kind == "quote" {
                        cg.setStrokeColor(boxColor)
                        cg.setLineWidth(1)
                        cg.stroke(CGRect(x: x, y: y, width: w, height: h))
                    }
                    cg.setFillColor(lineColor)
                    var ly = y + 42 * scale
                    while ly < y + h - 4 {
                        cg.fill(CGRect(x: x + 6 * scale, y: ly - max(1, 3 * scale), width: w * 0.85, height: max(1, 3 * scale)))
                        ly += 42 * scale
                    }
                }
            }

            if let strokes = pageDict?["strokes"] as? [[String: Any]] {
                cg.setLineCap(.round)
                cg.setLineJoin(.round)
                for stroke in strokes {
                    guard let ptsRaw = stroke["pts"] as? String, !ptsRaw.isEmpty else { continue }
                    let points = parsePoints(ptsRaw)
                    guard let first = points.first else { continue }
                    let hex = stroke["c"] as? String ?? "#1E1D1B"
                    let kind = stroke["kind"] as? String ?? ""
                    let baseColor = uiColor(hex: hex)
                    let alpha: CGFloat = (kind.contains("highlight") || kind.contains("marker")) ? 0.43 : 1.0
                    let strokeColor = baseColor.withAlphaComponent(alpha)
                    let strokeW = max(1, CGFloat((stroke["w"] as? NSNumber)?.doubleValue ?? 3) * scale)
                    cg.setStrokeColor(strokeColor.cgColor)
                    cg.setFillColor(strokeColor.cgColor)
                    cg.setLineWidth(strokeW)
                    if points.count == 1 {
                        cg.fillEllipse(in: CGRect(
                            x: first.x * scale - strokeW / 2,
                            y: first.y * scale - strokeW / 2,
                            width: strokeW,
                            height: strokeW
                        ))
                    } else {
                        cg.beginPath()
                        cg.move(to: CGPoint(x: first.x * scale, y: first.y * scale))
                        for p in points.dropFirst() {
                            cg.addLine(to: CGPoint(x: p.x * scale, y: p.y * scale))
                        }
                        if kind == "fill" {
                            cg.setFillColor(baseColor.withAlphaComponent(0.43).cgColor)
                            cg.fillPath()
                        } else {
                            cg.strokePath()
                        }
                    }
                }
            }
            cg.restoreGState()

            UIColor(red: 0x1E / 255.0, green: 0x1D / 255.0, blue: 0x1B / 255.0, alpha: 1).setStroke()
            cg.setLineWidth(2)
            cg.stroke(CGRect(x: 1, y: 1, width: targetSize.width - 2, height: targetSize.height - 2))
        }
        return image.pngData()
    }

    private static func drawPaperPattern(template: String, width: CGFloat, height: CGFloat, scale: CGFloat, cg: CGContext) {
        let ruleColor = UIColor(red: 0xCF / 255.0, green: 0xCB / 255.0, blue: 0xC3 / 255.0, alpha: 1)
        cg.setStrokeColor(ruleColor.cgColor)
        cg.setFillColor(ruleColor.cgColor)
        cg.setLineWidth(1)
        if template.hasPrefix("cover:") || template.hasPrefix("band:") || template == "cover" {
            UIColor(red: 0xE4 / 255.0, green: 0xE1 / 255.0, blue: 0xDA / 255.0, alpha: 1).setFill()
            cg.fill(CGRect(x: 0, y: 0, width: width, height: height))
            UIColor(white: 0.54, alpha: 1).setFill()
            cg.fill(CGRect(x: 0, y: height * 0.38, width: width, height: height * 0.12))
        } else if template.hasPrefix("dot") {
            let step = (template == "dot-tight" ? 36 : 50) * scale
            let r = max(0.8, 2.5 * scale)
            var y = step
            while y < height {
                var x = step
                while x < width {
                    cg.fillEllipse(in: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2))
                    x += step
                }
                y += step
            }
        } else if template.hasPrefix("grid") || template == "char-grid" || template == "mm-paper" {
            let step = (template == "grid" ? 50 : 36) * scale
            var x = step
            while x < width {
                cg.move(to: CGPoint(x: x, y: 0))
                cg.addLine(to: CGPoint(x: x, y: height))
                cg.strokePath()
                x += step
            }
            var y = step
            while y < height {
                cg.move(to: CGPoint(x: 0, y: y))
                cg.addLine(to: CGPoint(x: width, y: y))
                cg.strokePath()
                y += step
            }
        } else if template.hasPrefix("ruled") || ["english-4line", "cornell", "todo", "vertical", "dated"].contains(template) {
            let step = 50 * scale
            var y = step * 2
            while y < height {
                cg.move(to: CGPoint(x: 0, y: y))
                cg.addLine(to: CGPoint(x: width, y: y))
                cg.strokePath()
                y += step
            }
        }
    }

    private static func parsePoints(_ encoded: String) -> [CGPoint] {
        encoded.split(separator: " ").compactMap { token in
            let parts = token.split(separator: ",")
            guard parts.count >= 2, let x = Double(parts[0]), let y = Double(parts[1]), x.isFinite, y.isFinite else {
                return nil
            }
            return CGPoint(x: x, y: y)
        }
    }

    private static func uiColor(hex raw: String) -> UIColor {
        var hex = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if hex.hasPrefix("#") { hex.removeFirst() }
        if hex.count == 3 { hex = hex.map { "\($0)\($0)" }.joined() }
        guard hex.count == 6, let val = UInt64(hex, radix: 16) else {
            return UIColor(red: 0x1E / 255.0, green: 0x1D / 255.0, blue: 0x1B / 255.0, alpha: 1)
        }
        return UIColor(
            red: CGFloat((val >> 16) & 0xFF) / 255.0,
            green: CGFloat((val >> 8) & 0xFF) / 255.0,
            blue: CGFloat(val & 0xFF) / 255.0,
            alpha: 1.0
        )
    }

    private static func sanitize(_ raw: String) -> String {
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-_"))
        let cleaned = raw.unicodeScalars.map { allowed.contains($0) ? String($0) : "_" }.joined()
        return cleaned.isEmpty ? "item" : String(cleaned.prefix(64))
    }
}
