import CoreText
import Foundation
import FumihaKit
import UIKit
import WebKit

struct CustomFontFace: Equatable, Sendable {
    let path: String
    let weight: Int
    let italic: Bool
}

enum CustomFontStore {
    struct ImportedFamily: Equatable, Sendable {
        let name: String
        let regularPath: String
        let facesJson: String
        let faces: [CustomFontFace]
    }

    nonisolated(unsafe) private static let fontDataCache = NSCache<NSString, NSString>()

    static func decodeFaces(json: String, legacyPath: String) -> [CustomFontFace] {
        var result: [CustomFontFace] = []
        if let data = json.data(using: .utf8),
           let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
            for obj in arr {
                guard let path = obj["path"] as? String,
                      let weight = obj["weight"] as? Int,
                      (1...1000).contains(weight),
                      FileManager.default.fileExists(atPath: path) else { continue }
                let italic = obj["italic"] as? Bool ?? false
                result.append(CustomFontFace(path: path, weight: weight, italic: italic))
            }
        }
        if result.isEmpty, !legacyPath.isEmpty, FileManager.default.fileExists(atPath: legacyPath) {
            result.append(CustomFontFace(path: legacyPath, weight: 400, italic: false))
        }
        return result
    }

    static func importFonts(from urls: [URL], into root: URL) throws -> ImportedFamily {
        let uniqueUrls = urls.reduce(into: [URL]()) { acc, url in
            if !acc.contains(url) { acc.append(url) }
        }
        guard !uniqueUrls.isEmpty else {
            throw BookDocumentError.unreadable("No font files selected")
        }
        let files = FileManager.default
        let fontsRoot = root.appending(path: "fonts", directoryHint: .isDirectory)
        try files.createDirectory(at: fontsRoot, withIntermediateDirectories: true)
        let familyDir = fontsRoot.appending(path: "family-\(UUID().uuidString)", directoryHint: .isDirectory)
        try files.createDirectory(at: familyDir, withIntermediateDirectories: true)

        do {
            var imported: [(stem: String, detectedFamily: String?, face: CustomFontFace)] = []
            for (index, url) in uniqueUrls.enumerated() {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let rawData = try Data(contentsOf: url)
                guard isSupportedFontData(rawData) else {
                    throw BookDocumentError.unreadable("Unsupported font format: \(url.lastPathComponent)")
                }
                let ext = url.pathExtension.lowercased() == "otf" ? "otf" : "ttf"
                let dest = familyDir.appending(path: "face-\(index).\(ext)")
                try rawData.write(to: dest, options: .atomic)
                let meta = inspectFontData(rawData)
                let face = CustomFontFace(path: dest.path, weight: meta.weight, italic: meta.italic)
                let stem = url.deletingPathExtension().lastPathComponent
                imported.append((stem, meta.family, face))
            }

            var seen = Set<String>()
            var uniqueFaces: [CustomFontFace] = []
            for item in imported {
                let key = "\(item.face.weight):\(item.face.italic)"
                if seen.insert(key).inserted {
                    uniqueFaces.append(item.face)
                }
            }
            guard let regular = uniqueFaces.min(by: {
                (abs($0.weight - 400) + ($0.italic ? 1000 : 0)) < (abs($1.weight - 400) + ($1.italic ? 1000 : 0))
            }) else {
                throw BookDocumentError.unreadable("No valid font faces")
            }
            let regularItem = imported.first { $0.face == regular } ?? imported[0]
            let rawName = (regularItem.detectedFamily?.isEmpty == false ? regularItem.detectedFamily! : regularItem.stem)
            let cleanedName = cleanFamilyName(rawName)
            let encodedArray = uniqueFaces.map { face -> [String: Any] in
                ["path": face.path, "weight": face.weight, "italic": face.italic]
            }
            let jsonData = try JSONSerialization.data(withJSONObject: encodedArray, options: [])
            let facesJson = String(data: jsonData, encoding: .utf8) ?? "[]"
            return ImportedFamily(name: cleanedName, regularPath: regular.path, facesJson: facesJson, faces: uniqueFaces)
        } catch {
            try? files.removeItem(at: familyDir)
            throw error
        }
    }

    static func fontFaceCss(faces: [CustomFontFace], familyAlias: String = "FumihaCustom") -> String {
        guard !faces.isEmpty else { return "" }
        var rules = ""
        for face in faces {
            guard let base64 = cachedBase64(for: face.path) else { continue }
            let isOtf = face.path.lowercased().hasSuffix(".otf")
            let mime = isOtf ? "font/otf" : "font/ttf"
            let format = isOtf ? "opentype" : "truetype"
            let style = face.italic ? "italic" : "normal"
            rules += """
            @font-face {
                font-family: '\(familyAlias)';
                src: url('data:\(mime);base64,\(base64)') format('\(format)');
                font-weight: \(face.weight);
                font-style: \(style);
                font-display: swap;
            }
            """
        }
        return rules
    }

    private static func cachedBase64(for path: String) -> String? {
        if let cached = fontDataCache.object(forKey: path as NSString) {
            return cached as String
        }
        guard let data = try? Data(contentsOf: URL(fileURLWithPath: path)) else { return nil }
        let encoded = data.base64EncodedString()
        fontDataCache.setObject(encoded as NSString, forKey: path as NSString)
        return encoded
    }

    private static func isSupportedFontData(_ data: Data) -> Bool {
        guard data.count >= 32 else { return false }
        let head = Array(data.prefix(4))
        if head == [0x00, 0x01, 0x00, 0x00] { return true }
        if let ascii = String(bytes: head, encoding: .ascii), ["OTTO", "true", "ttcf"].contains(ascii) {
            return true
        }
        return false
    }

    private static func inspectFontData(_ data: Data) -> (family: String?, weight: Int, italic: Bool) {
        guard let descriptors = CTFontManagerCreateFontDescriptorsFromData(data as CFData) as? [CTFontDescriptor],
              let desc = descriptors.first else {
            return (nil, 400, false)
        }
        let family = CTFontDescriptorCopyAttribute(desc, kCTFontFamilyNameAttribute) as? String
        let traits = (CTFontDescriptorCopyAttribute(desc, kCTFontTraitsAttribute) as? [CFString: Any]) ?? [:]
        let rawSymbolic = (traits[kCTFontSymbolicTrait] as? NSNumber)?.uint32Value ?? 0
        let symbolic = CTFontSymbolicTraits(rawValue: rawSymbolic)
        let italic = symbolic.contains(.traitItalic)
        let ctWeight = (traits[kCTFontWeightTrait] as? NSNumber)?.doubleValue
        let cssWeight: Int = {
            if let w = ctWeight {
                // CoreText weights map roughly -1.0 (100) .. 0.0 (400) .. +0.4 (700) .. +0.62 (900).
                if w <= -0.7 { return 100 }
                if w <= -0.45 { return 200 }
                if w <= -0.2 { return 300 }
                if w < 0.15 { return 400 }
                if w < 0.3 { return 500 }
                if w < 0.38 { return 600 }
                if w < 0.52 { return 700 }
                if w < 0.72 { return 800 }
                return 900
            }
            return symbolic.contains(.traitBold) ? 700 : 400
        }()
        return (family, cssWeight, italic)
    }

    private static func cleanFamilyName(_ raw: String) -> String {
        var name = raw.replacingOccurrences(
            of: #"(?i)[ _-]+(regular|normal|book|bold|italic|bolditalic|oblique)$"#,
            with: "",
            options: .regularExpression
        )
        name = name.replacingOccurrences(of: #"[^\p{L}\p{N}. _-]"#, with: " ", options: .regularExpression)
        name = name.trimmingCharacters(in: .whitespacesAndNewlines)
        if name.count > 36 { name = String(name.prefix(36)).trimmingCharacters(in: .whitespacesAndNewlines) }
        return name.isEmpty ? "Fumiha Font" : name
    }
}

/// The text layout settings of a flowing book, as they are kept and shown.
struct TextLayoutChoice: Equatable {
    var align = "auto"
    var hyphenate = true
    var indent = 0.0
    var paragraphSpacing = 0.0
    var letterSpacing = 0.0
    var ignorePublisher = true

    /// What a reader who has changed nothing has: the same as on Android.
    static let standard = TextLayoutChoice()
    /// What such a reader had while the settings lost to the publisher's own style.
    static let unusedBefore = TextLayoutChoice(
        align: "auto", hyphenate: false, indent: 0, paragraphSpacing: 0.6, letterSpacing: 0, ignorePublisher: false
    )
    static let keys = ["r.a.align", "r.a.hyph", "r.a.indent", "r.a.para", "r.a.letter", "r.a.nopub"]

    init(align: String = "auto", hyphenate: Bool = true, indent: Double = 0, paragraphSpacing: Double = 0,
         letterSpacing: Double = 0, ignorePublisher: Bool = true) {
        self.align = align
        self.hyphenate = hyphenate
        self.indent = indent
        self.paragraphSpacing = paragraphSpacing
        self.letterSpacing = letterSpacing
        self.ignorePublisher = ignorePublisher
    }

    init(state: UiState) {
        let unset = Self.standard
        align = state.s(path: "r.a.align", default: unset.align)
        hyphenate = state.b(path: "r.a.hyph", default: unset.hyphenate)
        // The switch keeps yes or no; an indent is one line of type wide.
        indent = state.b(path: "r.a.indent", default: false) ? 1 : 0
        paragraphSpacing = state.n(path: "r.a.para", default: unset.paragraphSpacing)
        letterSpacing = state.n(path: "r.a.letter", default: unset.letterSpacing)
        ignorePublisher = state.b(path: "r.a.nopub", default: unset.ignorePublisher)
    }

    /// The settings in a saved look; what it does not hold is as [unset] has it.
    init(fields: [String: Any], unset: TextLayoutChoice) {
        align = fields["r.a.align"] as? String ?? unset.align
        hyphenate = fields["r.a.hyph"] as? Bool ?? unset.hyphenate
        indent = (fields["r.a.indent"] as? NSNumber)?.doubleValue ?? unset.indent
        paragraphSpacing = (fields["r.a.para"] as? NSNumber)?.doubleValue ?? unset.paragraphSpacing
        letterSpacing = (fields["r.a.letter"] as? NSNumber)?.doubleValue ?? unset.letterSpacing
        ignorePublisher = fields["r.a.nopub"] as? Bool ?? unset.ignorePublisher
    }

    var fields: [String: Any] {
        ["r.a.align": align, "r.a.hyph": hyphenate, "r.a.indent": indent > 0, "r.a.para": paragraphSpacing,
         "r.a.letter": letterSpacing, "r.a.nopub": ignorePublisher]
    }

    /// Settings kept while they did nothing, as they stand once they work. One who never touched
    /// them gets what everyone starts with; choices that were made stay, and now show on the page.
    var brought: TextLayoutChoice {
        guard !ignorePublisher else { return self }
        if self == .unusedBefore { return .standard }
        var kept = self
        kept.ignorePublisher = true
        return kept
    }
}

struct FlowTypographyStyle: Equatable {
    let fontSize: Double
    let fontFamily: String
    let fontWeight: String
    let lineHeight: Double
    let margin: Double
    let marginTop: Double
    let marginBottom: Double
    let align: String
    let hyphenate: Bool
    let indent: Double
    let paragraphSpacing: Double
    let letterSpacing: Double
    let ignorePublisher: Bool
    let background: String
    let night: Bool
    let verticalRTL: Bool
    /// Two pages across in a wide window: the chapter is laid in columns two pages wide, so a
    /// screen of it holds a left and a right page with a gutter between them.
    let twoPageSpread: Bool
    let customFontName: String
    let customFontPath: String
    let customFacesJson: String
    /// The book's language, and whether its rows run from the right: both settle what "automatic"
    /// alignment comes to. They are the same for as long as a book is open.
    var language = ""
    var rowsFromRight = false
    /// The page is laid out as it was before the reader's settings went over the publisher's, for
    /// a book whose handwriting lies on that layout.
    var keepsOldRules = false
    /// A book written in vertical lines is laid in rows, as the reader chose.
    var overrulesVertical = false
    /// The reading set beside a Japanese word is left out.
    var hidesRuby = false

    /// The reader's text layout goes over the publisher's.
    var usesReaderRules: Bool { ignorePublisher && !keepsOldRules }

    /// The fixed top and bottom edge a page had before these margins could be set.
    static let legacyEdge = 28.0

    /// A page snaps to whole lines once a margin is set; at the legacy edge it keeps the old layout.
    var snapsToLines: Bool { marginTop != Self.legacyEdge || marginBottom != Self.legacyEdge }

    /// What decides how a chapter breaks into screens, apart from the view's size. At the legacy
    /// margins it is the signature it always was, so ink written by the previous version still
    /// belongs to this layout; the margins join it only once a reader sets one.
    var layoutSignature: String {
        let base = "\(fontSize)|\(fontFamily)|\(fontWeight)|\(lineHeight)|\(margin)|\(align)|" +
            "\(hyphenate)|\(indent)|\(paragraphSpacing)|\(letterSpacing)|\(ignorePublisher)|" +
            "\(verticalRTL)|\(customFontName)"
        // The same settings lay the page out otherwise since they go over the publisher's.
        let ruled = usesReaderRules ? "\(base)|rules" : base
        let geometry = snapsToLines ? "\(ruled)|\(marginTop)|\(marginBottom)" : ruled
        // Two pages cut the chapter into other screens. With one page the signature is exactly
        // the one the ink was written under before the spread existed, so it stays put.
        let spread = twoPageSpread ? "\(geometry)|spread" : geometry
        return hidesRuby ? "\(spread)|noruby" : spread
    }

    /// The full layout signature, including the view size the chapter is laid out in.
    func layoutSignature(size: CGSize) -> String {
        "\(layoutSignature)|\(Int(size.width))x\(Int(size.height))"
    }

    static let `default` = FlowTypographyStyle(
        fontSize: 18,
        fontFamily: "serif",
        fontWeight: "400",
        lineHeight: 1.55,
        margin: 24,
        marginTop: 28,
        marginBottom: 28,
        align: "left",
        hyphenate: false,
        indent: 0,
        paragraphSpacing: 0.6,
        letterSpacing: 0,
        ignorePublisher: false,
        background: "paper",
        night: false,
        verticalRTL: false,
        twoPageSpread: false,
        customFontName: "",
        customFontPath: "",
        customFacesJson: ""
    )

    init(
        fontSize: Double,
        fontFamily: String,
        fontWeight: String,
        lineHeight: Double,
        margin: Double,
        marginTop: Double = 28,
        marginBottom: Double = 28,
        align: String,
        hyphenate: Bool,
        indent: Double,
        paragraphSpacing: Double,
        letterSpacing: Double,
        ignorePublisher: Bool,
        background: String,
        night: Bool,
        verticalRTL: Bool,
        twoPageSpread: Bool = false,
        customFontName: String = "",
        customFontPath: String = "",
        customFacesJson: String = ""
    ) {
        self.fontSize = fontSize
        self.fontFamily = fontFamily
        self.fontWeight = fontWeight
        self.lineHeight = lineHeight
        self.margin = margin
        self.marginTop = marginTop
        self.marginBottom = marginBottom
        self.align = align
        self.hyphenate = hyphenate
        self.indent = indent
        self.paragraphSpacing = paragraphSpacing
        self.letterSpacing = letterSpacing
        self.ignorePublisher = ignorePublisher
        self.background = background
        self.night = night
        self.verticalRTL = verticalRTL
        // Vertical lines are laid one page at a time, and the reader does not offer them as two.
        self.twoPageSpread = twoPageSpread && !verticalRTL
        self.customFontName = customFontName
        self.customFontPath = customFontPath
        self.customFacesJson = customFacesJson
    }

    /// [oldLayout] are the settings the page keeps following the old way, see [keepsOldRules].
    init(state: UiState, verticalRTL: Bool, twoPageSpread: Bool = false, language: String = "",
         rowsFromRight: Bool = false, oldLayout: TextLayoutChoice? = nil) {
        let text = oldLayout ?? TextLayoutChoice(state: state)
        self.language = language
        self.rowsFromRight = rowsFromRight
        self.keepsOldRules = oldLayout != nil
        self.fontSize = state.n(path: "r.f.size", default: 18)
        self.fontFamily = state.s(path: "r.f.family", default: "serif")
        self.fontWeight = state.s(path: "r.f.weight", default: "400")
        self.lineHeight = state.n(path: "r.f.line", default: 1.55)
        self.margin = state.n(path: "r.f.margin", default: 24)
        self.marginTop = state.n(path: "r.f.marginTop", default: Self.legacyEdge)
        self.marginBottom = state.n(path: "r.f.marginBottom", default: Self.legacyEdge)
        self.align = text.align
        self.hyphenate = text.hyphenate
        // With the publisher's style kept the indent is the publisher's too.
        self.indent = text.ignorePublisher ? text.indent : 0
        self.paragraphSpacing = text.paragraphSpacing
        self.letterSpacing = text.letterSpacing
        self.ignorePublisher = text.ignorePublisher
        self.background = state.readingBackground()
        self.night = state.b(path: "r.night", default: false)
        self.hidesRuby = state.b(path: "r.a.noruby", default: false)
        self.verticalRTL = verticalRTL
        // Vertical lines are laid one page at a time, and the reader does not offer them as two.
        self.twoPageSpread = twoPageSpread && !verticalRTL
        self.customFontName = state.s(path: "r.f.customName", default: "")
        self.customFontPath = state.s(path: "r.f.customPath", default: "")
        self.customFacesJson = state.s(path: "r.f.customFaces", default: "")
    }

    var customFaces: [CustomFontFace] {
        guard fontFamily.lowercased() == "custom", !customFontName.isEmpty else { return [] }
        return CustomFontStore.decodeFaces(json: customFacesJson, legacyPath: customFontPath)
    }

    var colors: (bg: String, fg: String, link: String) {
        if night {
            return ("#121212", "#E6E4DF", "#7AB8FF")
        }
        switch background.lowercased() {
        case "night", "dark":
            return ("#141518", "#E6E4DF", "#7AB8FF")
        case "oled", "black":
            return ("#000000", "#DCDAD4", "#7AB8FF")
        case "sepia", "warm":
            // On an iPhone the page's ground goes on to the edges of the screen, in the reader's own shade of it.
            return (UIDevice.current.userInterfaceIdiom == .phone ? "#F6EFE2" : "#F4ECD8", "#3B2F23", "#8B4513")
        case "green":
            return ("#E4EFE4", "#1F2E22", "#1B6B3A")
        case "ink", "slate":
            return ("#1F242B", "#D9DFE7", "#8EC5FC")
        default:
            // White, as the app around the page is: a cream page left a seam at its edge.
            return ("#FFFFFF", "#15171C", "#2457A7")
        }
    }

    var cssFontStack: String {
        switch fontFamily.lowercased() {
        case "sans", "sans-serif":
            return "-apple-system, 'Helvetica Neue', sans-serif"
        case "mono", "monospace":
            return "ui-monospace, Menlo, monospace"
        case "custom":
            if !customFaces.isEmpty {
                return "'FumihaCustom', Georgia, 'Iowan Old Style', serif"
            }
            return "Georgia, 'Iowan Old Style', serif"
        default:
            return "Georgia, 'Iowan Old Style', serif"
        }
    }

    /// The shortest line, in letters, that justified text looks even on without broken words. The
    /// same as on Android.
    static let tidyLine = 45

    /// How "automatic" alignment comes out: settled here, or left to the page, which knows how many
    /// letters its lines hold.
    enum AutomaticAlignment { case justified, measured }

    var automaticAlignment: AutomaticAlignment {
        let primary = language.replacingOccurrences(of: "_", with: "-").split(separator: "-").first.map { $0.lowercased() } ?? ""
        // Lines without spaces between words, or read from the right, are always even.
        if verticalRTL || rowsFromRight || ["ja", "zh"].contains(primary) { return .justified }
        // Words that can be broken at a line's end leave no wide gaps in it.
        if hyphenate, !primary.isEmpty, primary == "tr" ||
           CFStringIsHyphenationAvailableForLocale(Locale(identifier: primary) as CFLocale) { return .justified }
        return .measured
    }

    /// The reader's text layout over the publisher's, setting by setting and as the EPUB engine on
    /// Android lays it: only what has been set goes over the book. Lines the publisher centred or
    /// set to the far side, as in verse, keep their place; the page marks them itself.
    private var readerRules: String {
        let blocks = "p, li, dd, dt, div, blockquote, section, article"
        var measured = false
        let alignment: String = {
            switch align.lowercased() {
            case "justify": return "justify"
            // The start of the line, which is the right in a book read from there.
            case "left": return "start"
            default:
                measured = automaticAlignment == .measured
                return measured ? "start" : "justify"
            }
        }()
        var rules = """

        :root { --fumiha-reader: 1; --fumiha-measure: \(measured ? 1 : 0); --fumiha-align: \(alignment); }
        :root.fumiha-justify { --fumiha-align: justify; }
        :root.fumiha-aligned body,
        :root.fumiha-aligned body :is(\(blocks)):not([data-fumiha-align]) {
            text-align: var(--fumiha-align) !important;
        }
        html { hyphens: \(hyphenate ? "auto" : "none") !important; -webkit-hyphens: \(hyphenate ? "auto" : "none") !important; }
        body, p, li, div, dd { hyphens: inherit !important; -webkit-hyphens: inherit !important; }
        body, p, li, div { line-height: inherit !important; }
        body, p, li, div, dt, dd { font-family: inherit !important; }
        :root.fumiha-bare p { margin: 0; text-indent: 1em; }
        """
        if paragraphSpacing > 0 {
            rules += "\np { margin-top: \(paragraphSpacing)rem !important; margin-bottom: \(paragraphSpacing)rem !important; }"
        }
        if indent > 0 {
            rules += "\np { text-indent: \(indent)rem !important; }\np *, p::first-letter { text-indent: 0 !important; }"
        }
        if hyphenate {
            // The breaks the page has put into Turkish words show only here; see `turkishScript`.
            rules += "\n.fumiha-cut::after { content: '\\00AD'; }"
        }
        if letterSpacing > 0 {
            rules += "\nh1, h2, h3, h4, h5, h6, p, li, div, dt, dd { letter-spacing: \(letterSpacing)rem !important; }"
        }
        return rules
    }

    func buildCssText() -> String {
        let palette = colors
        // A dark page's words are light, so the ground behind the sentence read aloud is kept dark there.
        let speechNight = night || ["night", "dark", "oled", "black", "ink", "slate"].contains(background.lowercased())
        let customCss = CustomFontStore.fontFaceCss(faces: customFaces)
        let imp = ignorePublisher ? " !important" : ""
        let textAlign: String = {
            switch align.lowercased() {
            case "justify": return "justify"
            case "right", "end": return "right"
            case "center": return "center"
            default: return "left"
            }
        }()
        let hyp = hyphenate ? "auto" : "none"
        let weightNum = Int(fontWeight) ?? (fontWeight.lowercased().contains("bold") ? 600 : 400)
        let writingMode = verticalRTL
            ? "writing-mode: vertical-rl !important; -webkit-writing-mode: vertical-rl !important;"
            : overrulesVertical ? "writing-mode: horizontal-tb !important; -webkit-writing-mode: horizontal-tb !important;" : ""

        // The old rules, letter for letter: handwriting lies on the layout they make.
        let publisherAlignment = usesReaderRules ? "" : """
        text-align: \(textAlign)\(imp);
            hyphens: \(hyp);
            -webkit-hyphens: \(hyp);
            letter-spacing: \(letterSpacing)em\(imp);
        """
        let paragraphs = usesReaderRules ? readerRules : """
        body p {
            margin-top: 0;
            margin-bottom: \(paragraphSpacing)em\(imp);
            text-indent: \(indent)em\(imp);
        }
        """

        // A chapter is laid out as one column a screen wide, so the next screen of text lies beside
        // this one and no line is cut at the edge. Two pages across make that column half a screen
        // and put a second one beside it: the two columns of a screen share it, and the gutter
        // between them is twice the side margin, so the next screen starts a page's margin in,
        // exactly as it did with one column. Lines that run downwards stack their screens below.
        // The size and margin settings are shared with Android, where 19 is the EPUB engine's own
        // text size (16 px) and 56 its own page margin (about 20 px). Taken as plain points they
        // made the type larger and the column much narrower than the same settings give there.
        let side = max(12, margin * 20.0 / 56.0)
        let textSize = fontSize * 16.0 / 19.0
        let edgeTop = max(0, marginTop)
        let edgeBottom = max(0, marginBottom)
        let edge = edgeTop + edgeBottom
        let sideGap = side * 2
        let geometry = verticalRTL
            ? "width: 100vw !important; column-width: calc(100vh - \(edge)px) !important; column-gap: \(edge)px !important;"
            : twoPageSpread
                ? "column-count: 2 !important; column-gap: \(sideGap)px !important;"
                : "column-width: calc(100vw - \(sideGap)px) !important; column-gap: \(sideGap)px !important;"

        return """
        \(customCss)
        :root {
            color-scheme: \(night || background.lowercased() == "night" || background.lowercased() == "oled" || background.lowercased() == "ink" ? "dark" : "light");
        }
        html, body {
            background-color: \(palette.bg) !important;
            color: \(palette.fg)\(imp);
            font-family: \(cssFontStack)\(imp);
            font-size: \(textSize)px\(imp);
            font-weight: \(weightNum)\(imp);
            line-height: \(lineHeight)\(imp);
            margin: 0 !important;
            \(publisherAlignment)
            box-sizing: border-box;
            overflow-wrap: break-word;
            -webkit-text-size-adjust: 100% !important;
            \(writingMode)
        }
        html {
            height: 100% !important;
            padding: 0 !important;
        }
        body {
            height: 100vh !important;
            max-width: none !important;
            padding: \(edgeTop)px \(side)px \(edgeBottom)px !important;
            column-fill: auto !important;
            \(geometry)
        }
        \(paragraphs)
        a {
            color: \(palette.link)\(imp);
        }
        img, svg {
            max-width: 100% !important;
            max-height: calc(100vh - \(edge)px) !important;
            height: auto !important;
            object-fit: contain;
            break-inside: avoid;
        }
        ruby rt {
            font-size: 0.55em;
        }
        \(hidesRuby ? "ruby rt, ruby rp { display: none !important; }" : "")
        ::highlight(fumiha-0) { background-color: #D4A01773; }
        ::highlight(fumiha-1) { background-color: #2E5E8E73; }
        ::highlight(fumiha-2) { background-color: #3D705173; }
        ::highlight(fumiha-3) { background-color: #B5527A73; }
        ::highlight(fumiha-underline) { text-decoration: underline; }
        ::highlight(fumiha-strike) { text-decoration: line-through; }
        ::highlight(fumiha-wavy) { text-decoration: underline wavy; }
        ::highlight(fumiha-focus) { text-decoration: underline 2px; text-underline-offset: 0.2em; }
        ::highlight(fumiha-speech) { background-color: \(SpokenMarkKt.spokenWashHex(night: speechNight)); }
        """
    }
}

final class FlowWebReaderView: UIView, WKNavigationDelegate, WKScriptMessageHandler, UIGestureRecognizerDelegate {
    private final class WeakScriptHandler: NSObject, WKScriptMessageHandler {
        weak var target: WKScriptMessageHandler?
        init(target: WKScriptMessageHandler) {
            self.target = target
        }
        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            target?.userContentController(userContentController, didReceive: message)
        }
    }

    let webView: WKWebView
    var onTap: ((CGPoint, CGSize) -> Void)?
    /// A tap on a marked sentence, named by the mark's id, so its own tools can open.
    var onMarkTap: ((MarkTap) -> Void)?

    /// Where a tap fell on a mark and how far the mark reaches across the page, as shares of its size.
    struct MarkTap: Equatable {
        let id: String
        var x = 0.5
        var y = 0.5
        var left = 0.0
        var right = 1.0
        /// How far down the page the mark begins and ends on the screen shown, in the page's points; -1 where that is not known.
        var top = -1.0
        var bottom = -1.0
    }
    /// The selected words, where they start, and how far down the page they reach in points.
    var onSelectionChange: ((String, Int32, CGFloat) -> Void)?
    /// How far down the page the selected words begin, in points; told before [onSelectionChange].
    private(set) var selectionTop: CGFloat = -1
    /// The letters last picked and the ones after them, without furigana; told before [onSelectionChange].
    private(set) var pickedLetters: PickedLetters?
    /// The finger is still on the words it picks: the tools about them wait until it is lifted.
    var onSelectionDrag: (() -> Void)?
    /// The screen of the chapter that is shown, counted from zero, and how many the chapter has.
    var onPages: ((Int, Int) -> Void)?
    /// A swipe across the page, as a number of pages forwards.
    var onSwipe: ((Int) -> Void)?
    /// A finger that pulls the page over, for a page that curls; see `PagePull`.
    var onPull: ((PagePull) -> Void)?
    let pull = PagePull(target: nil, action: nil)
    var wordsPicked: Bool { hasSelection }

    enum Turn {
        case turned
        /// The chapter is still being laid out and has no page count to turn against.
        case waiting
        /// The chapter has no page that way; the book turns to its neighbour.
        case edge
    }

    /// The chapter's last screen holds text in the first of its two columns alone.
    private var endsInLoneColumn = false

    /// How far the first column of the screen in view lies from the middle, when it is the only one
    /// that holds anything. The two columns and the room about them halve the page evenly.
    var loneColumnShift: CGFloat {
        Self.loneColumnShift(size: bounds.size, scale: traitCollection.displayScale,
            tablet: UIDevice.current.userInterfaceIdiom == .pad, twoColumns: currentStyle.twoPageSpread,
            lone: endsInLoneColumn && pageIndex == pageCount - 1)
    }

    /// The rule behind [loneColumnShift]: on an iPad on its side, a quarter of the page to a whole pixel.
    nonisolated static func loneColumnShift(size: CGSize, scale: CGFloat, tablet: Bool, twoColumns: Bool, lone: Bool) -> CGFloat {
        guard tablet, twoColumns, lone, size.width > size.height, scale > 0 else { return 0 }
        return (size.width / 4 * scale).rounded() / scale
    }

    /// How far to the side the page is to be drawn. The page itself moves once it says it has turned,
    /// so that the one before does not move in its last moment.
    var pageShift: CGFloat = 0

    private func placePage() {
        let place = pageShift == 0 ? CGAffineTransform.identity : CGAffineTransform(translationX: pageShift, y: 0)
        guard webView.transform != place else { return }
        UIView.performWithoutAnimation { webView.transform = place }
    }

    /// A tap beside a page drawn to the side counts as one on the page.
    @objc private func tappedBeside(_ gesture: UITapGestureRecognizer) {
        onTap?(gesture.location(in: self), bounds.size)
    }

    private(set) var pageIndex = 0
    private(set) var pageCount = 1
    /// The letter of the chapter the screen begins at, once the page has said so: a place that
    /// holds however the text is laid out. Nil for a screen with no text, and just after a turn.
    private(set) var placeOffset: Int?
    /// Until the chapter's own styles and pictures are in, its screens are not the final ones, and
    /// the screen shown is no place to remember.
    private(set) var placeSettled = false
    private var isPaginated = false
    /// The open book's next page lies to the left, in vertical lines or in rows.
    private(set) var turnsFromRight = false
    /// A chapter reached by turning back opens on its last page.
    var opensNextChapterAtEnd = false

    struct Mark: Equatable {
        let id: String
        let quote: String
        let offset: Int
        let style: String
        /// What tells the words from the same words elsewhere, in a mark made on another device.
        var before = ""
        var after = ""
        var share = 0.0
        /// The mark's words carry a note, which a small dot beside them says.
        var note = false

        init(spokenText: String, offset: Int) {
            id = ""
            quote = spokenText
            self.offset = offset
            style = "speech"
        }

        /// A mark found by its words alone, with no saved place, as the tour's sample page has.
        init(quote: String, style: String) {
            id = ""
            self.quote = quote
            offset = -1
            self.style = style
        }

        init(_ row: CatalogAnnotationRecord) {
            id = row.id
            quote = row.quote
            offset = (row.fields["flowOffset"] as? NSNumber)?.intValue ?? -1
            if let place = row.locator {
                before = place.before
                after = place.after
                share = place.share
            }
            style = ["underline", "strike", "wavy"].contains(row.style)
                ? row.style : (row.style == "box" ? "box-" : "") + String((0...3).contains(row.colorIndex) ? row.colorIndex : 0)
            note = !row.note.isEmpty || !row.ink.isEmpty
        }
    }

    /// A place inside a chapter the reader asked to be shown.
    struct Target: Equatable {
        /// The words to show, and the letter of the chapter they begin at where it is known.
        var quote = ""
        var offset = -1
        /// What stands on either side of the words, to tell them from the same words elsewhere.
        var before = ""
        var after = ""
        /// About how far into the chapter the words lie, from 0 to 1.
        var share = 0.0
        /// The words are underlined, as what a search has found is.
        var marked = false
        /// The words light up for a moment, as those of a highlight, a note or a quote the reader has gone
        /// to do: in two blinks, or [still] where motion is turned down.
        var lit = false
        var still = false
        /// A screen of the chapter as it is laid out now, for what is kept by screen and not by words.
        var screen = -1

        var script: [String: Any] {
            ["quote": quote, "offset": offset, "before": before, "after": after, "share": share,
             "marked": marked, "screen": screen, "lit": lit, "still": still]
        }
    }

    private var marks: [Mark] = []
    private var speech: Mark?
    /// The line has yet to pass to the sentence read, whose chapter may still be on its way.
    private var speechFlows = false

    private var loadedChapterKey: String?
    private var currentStyle: FlowTypographyStyle = .default
    private var isPageLoaded = false
    private var laidOutSize: CGSize = .zero
    private var hasSelection = false
    /// What is picked while the finger is still down, told once it is lifted.
    private var pickedUnderFinger: (text: String, offset: Int32, bottom: CGFloat)? {
        didSet {
            guard (oldValue == nil) != (pickedUnderFinger == nil) else { return }
            webView.evaluateJavaScript("window.__fumihaPicking = \(pickedUnderFinger != nil);", completionHandler: nil)
        }
    }
    private let touchWatch = PageTouchWatch()
    private weak var besideTap: UITapGestureRecognizer?
    private let edgeDwell = EdgeDwell()
    private var injectedStyle: FlowTypographyStyle?
    /// Counts the chapters loaded, so that a page count from the one just left is not taken for the new one's.
    private var loadCount = 0
    private var lastBookCacheKey: String?
    private var layoutLogLabel = "chapter change"
    private var loggedLayoutCount = -1

    override init(frame: CGRect) {
        let controller = WKUserContentController()
        let config = WKWebViewConfiguration()
        config.userContentController = controller
        config.defaultWebpagePreferences.allowsContentJavaScript = true

        let wv = ReaderWebView(frame: .zero, configuration: config)
        wv.isOpaque = false
        wv.backgroundColor = .clear
        wv.scrollView.backgroundColor = .clear
        wv.scrollView.contentInsetAdjustmentBehavior = .never
        // The page is turned, not dragged: the script moves it a whole screen at a time.
        wv.scrollView.isScrollEnabled = false
        wv.scrollView.bounces = false
        wv.scrollView.showsHorizontalScrollIndicator = false
        wv.scrollView.showsVerticalScrollIndicator = false
        self.webView = wv
        super.init(frame: frame)

        let weakProxy = WeakScriptHandler(target: self)
        controller.add(weakProxy, name: "fumihaTap")
        controller.add(weakProxy, name: "fumihaSelection")
        controller.add(weakProxy, name: "fumihaPages")
        controller.add(weakProxy, name: "fumihaMark")

        pull.addTarget(self, action: #selector(pulled(_:)))
        pull.delegate = self
        addGestureRecognizer(pull)
        for direction in [UISwipeGestureRecognizer.Direction.left, .right] {
            let swipe = UISwipeGestureRecognizer(target: self, action: #selector(handleSwipe(_:)))
            swipe.direction = direction
            swipe.delegate = self
            // A selection handle is dragged with the same sideways motion as a swipe. Recognizing
            // one must not cancel the touch the page is still following.
            swipe.cancelsTouchesInView = false
            // A page that is pulled over is turned by that alone.
            swipe.require(toFail: pull)
            addGestureRecognizer(swipe)
        }
        let beside = UITapGestureRecognizer(target: self, action: #selector(tappedBeside(_:)))
        beside.delegate = self
        besideTap = beside
        addGestureRecognizer(beside)
        touchWatch.delegate = self
        touchWatch.onTouch = { [weak self] in self?.fingerMoved($0) }
        addGestureRecognizer(touchWatch)
        edgeDwell.onTurn = { [weak self] delta in
            guard let self, self.hasSelection, self.touchWatch.point != nil else { return }
            _ = self.turn(by: delta)
        }

        wv.navigationDelegate = self
        wv.translatesAutoresizingMaskIntoConstraints = false
        addSubview(wv)
        NSLayoutConstraint.activate([
            wv.leadingAnchor.constraint(equalTo: leadingAnchor),
            wv.trailingAnchor.constraint(equalTo: trailingAnchor),
            wv.topAnchor.constraint(equalTo: topAnchor),
            wv.bottomAnchor.constraint(equalTo: bottomAnchor),
        ])
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    deinit {
        MainActor.assumeIsolated {
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaTap")
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaSelection")
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaPages")
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaMark")
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard bounds.size != laidOutSize else { return }
        let turned = laidOutSize.width > 0 && bounds.width != laidOutSize.width
        laidOutSize = bounds.size
        // The words move to other screens when the device is turned, and the system lets go of what
        // was picked without a word. It is let go here, so that the tools about it close with it.
        if turned, hasSelection {
            clearSelection()
            hasSelection = false
            onSelectionChange?("", -1, -1)
        }
        // The page hears of a new size late or not at all while the view is animated to it.
        if isPageLoaded { webView.evaluateJavaScript("window.__fumihaLayout && window.__fumihaLayout();", completionHandler: nil) }
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
        true
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        gestureRecognizer !== besideTap || touch.location(in: self).x < webView.transform.tx
    }

    /// The page stands still while words are picked. Only a finger held at an edge of it for a second
    /// turns it, and by one screen: scrolled along with the finger, it ran on through the chapter.
    private func fingerMoved(_ point: CGPoint?) {
        guard hasSelection, let point else {
            edgeDwell.moved(to: nil)
            guard point == nil, let picked = pickedUnderFinger else { return }
            pickedUnderFinger = nil
            onSelectionChange?(picked.text, picked.offset, picked.bottom)
            return
        }
        edgeDwell.moved(to: EdgeDwell.edge(at: point, in: bounds.size, fromRight: turnsFromRight))
    }

    @objc private func pulled(_ gesture: PagePull) {
        onPull?(gesture)
    }

    @objc private func handleSwipe(_ gesture: UISwipeGestureRecognizer) {
        guard gesture.state == .ended else { return }
        // The next page of a book read from the right lies to the left.
        let forwards: UISwipeGestureRecognizer.Direction = turnsFromRight ? .right : .left
        onSwipe?(gesture.direction == forwards ? 1 : -1)
    }

    /// What decides how a chapter breaks into screens: ink is kept per screen of this layout.
    var layoutSignature: String {
        currentStyle.layoutSignature(size: bounds.size)
    }

    /// Turns to another screen of the chapter that is shown.
    func turn(by delta: Int) -> Turn {
        guard isPaginated else { return .waiting }
        let target = pageIndex + delta
        guard (0..<pageCount).contains(target) else { return .edge }
        pageIndex = target
        placeOffset = nil
        placeSettled = true
        onLeaving?()
        webView.evaluateJavaScript("window.__fumihaTurn(\(target));", completionHandler: nil)
        onPages?(pageIndex, pageCount)
        return .turned
    }

    /// Called before the screen in view gives way to another, while the page can still be asked about it.
    var onLeaving: (() -> Void)?

    /// Asks the page in view and hands over the text it answered, or nil.
    func ask(_ script: String, answer: @escaping (String?) -> Void) {
        guard isPageLoaded else {
            answer(nil)
            return
        }
        webView.evaluateJavaScript(script) { result, _ in answer(result as? String) }
    }

    func invalidateChapter() {
        loadedChapterKey = nil
    }

    /// [startOffset] is the letter of the chapter to open it at, where the reader left it there, and
    /// [startAt] how far into the chapter that was, from 0 to 1, for a place kept without its letter.
    /// [target] is a place asked for, which goes before both and is shown in an open chapter too.
    func load(book: FlowBook, chapterIndex: Int, cacheKey: String, style: FlowTypographyStyle,
              startAt: Double? = nil, startOffset: Int? = nil, target: Target? = nil) {
        let safeIndex = max(0, min(chapterIndex, book.chapters.count - 1))
        let fullKey = "\(cacheKey)#\(safeIndex)"
        let styleChanged = style != currentStyle
        currentStyle = style

        if loadedChapterKey == fullKey {
            if styleChanged && isPageLoaded {
                onLeaving?()
                applyStyle(style)
            }
            if let target { reveal(target) }
            return
        }

        onLeaving?()
        layoutLogLabel = cacheKey == lastBookCacheKey ? "chapter change" : "first chapter"
        lastBookCacheKey = cacheKey
        OpenLog.mark("\(layoutLogLabel) start \(safeIndex)")

        speech = nil
        turnsFromRight = book.isRightToLeft
        loadedChapterKey = fullKey
        isPageLoaded = false
        isPaginated = false
        webView.scrollView.isScrollEnabled = false
        pageIndex = 0
        pageCount = 1
        placeOffset = nil
        placeSettled = false
        applyBackgroundColor(style)
        waitingTarget = nil
        installScripts(style: style, start: target?.share ?? (opensNextChapterAtEnd ? "end" : startAt ?? 0),
                       offset: opensNextChapterAtEnd ? nil : startOffset, target: target,
                       rowsFromRight: book.isHorizontalRTL)
        opensNextChapterAtEnd = false

        let chapter = book.chapters[safeIndex]
        if let fileURL = chapter.fileURL, FileManager.default.fileExists(atPath: fileURL.path),
           let rootDir = book.cacheDir
        {
            webView.loadFileURL(fileURL, allowingReadAccessTo: rootDir)
        } else {
            webView.loadHTMLString(chapter.html, baseURL: chapter.baseURL)
        }
    }

    /// A place asked for while the chapter is still being loaded.
    private var waitingTarget: Target?

    /// Turns the chapter that is open to the screen [target] lies on.
    private func reveal(_ target: Target) {
        guard isPageLoaded else {
            waitingTarget = target
            return
        }
        guard let data = try? JSONSerialization.data(withJSONObject: target.script),
              let json = String(data: data, encoding: .utf8) else { return }
        webView.evaluateJavaScript("window.__fumihaReveal && window.__fumihaReveal(\(json));", completionHandler: nil)
    }

    /// The page gets its style sheet before its first line is drawn: a chapter shown first in the
    /// publisher's own layout and then in the reader's is seen to jump.
    private func installScripts(style: FlowTypographyStyle, start: Any, offset: Int?, target: Target?,
                                rowsFromRight: Bool) {
        let controller = webView.configuration.userContentController
        controller.removeAllUserScripts()
        loadCount += 1
        var config: [String: Any] = [
            "css": style.buildCssText(), "vertical": style.verticalRTL, "snap": style.snapsToLines,
            "start": start, "load": loadCount, "rtl": rowsFromRight, "offset": offset ?? -1, "lang": style.language, "tidy": FlowTypographyStyle.tidyLine,
        ]
        if let target { config["target"] = target.script }
        guard let data = try? JSONSerialization.data(withJSONObject: config),
              let json = String(data: data, encoding: .utf8) else { return }
        controller.addUserScript(WKUserScript(
            source: "window.__fumihaConfig = \(json);\nwindow.__fumihaPicked = function() { return \(EpubPickedScriptKt.EPUB_PICKED_SCRIPT) };\n" + EpubSweepScriptKt.EPUB_SWEEP_JS + EpubFrameScriptKt.EPUB_FRAME_JS + Self.bootstrapScript,
            injectionTime: .atDocumentStart,
            forMainFrameOnly: true
        ))
        injectedStyle = style
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        isPageLoaded = true
        if currentStyle == injectedStyle {
            webView.evaluateJavaScript("window.__fumihaLayout && window.__fumihaLayout();", completionHandler: nil)
        } else {
            applyStyle(currentStyle)
        }
        if !marks.isEmpty { renderMarks() }
        if speech != nil { renderSpeech() }
        if let target = waitingTarget {
            waitingTarget = nil
            reveal(target)
        }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        isPaginated = true
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        isPaginated = true
    }

    /// The mark named [made] was made just now and is drawn over its words; every other is simply there.
    func setMarks(_ next: [Mark], made: String? = nil) {
        guard marks != next else { return }
        marks = next
        if isPageLoaded { renderMarks(made: made) }
    }

    /// Makes whatever is being drawn on the page whole.
    func finishSweeps() {
        guard isPageLoaded else { return }
        webView.evaluateJavaScript(EpubSweepScriptKt.EPUB_SWEEP_FINISH, completionHandler: nil)
    }

    /// With [flows] the line under the sentence read before passes over to this one; the first is simply there.
    func setSpeech(_ next: Mark?, flows: Bool = false) {
        guard speech != next else { return }
        speechFlows = flows && speech != nil && next != nil
        speech = next
        if isPageLoaded { renderSpeech() }
    }

    private func renderSpeech() {
        renderMarks(speechOnly: true, flows: speechFlows)
        speechFlows = false
    }

    func clearSelection() {
        webView.scrollView.isScrollEnabled = false
        webView.evaluateJavaScript("""
            window.getSelection()?.removeAllRanges();
            if (window.CSS && CSS.highlights) CSS.highlights.delete('fumiha-focus');
            """, completionHandler: nil)
    }

    private func renderMarks(speechOnly: Bool = false, made: String? = nil, flows: Bool = false) {
        // Keep the document's text nodes intact so selection offsets survive font and layout changes.
        let active = speechOnly ? [speech].compactMap { $0 } : marks
        let rows: [[String: Any]] = active.map {
            ["id": $0.id, "quote": $0.quote, "offset": $0.offset, "style": $0.style,
             "before": $0.before, "after": $0.after, "share": $0.share, "note": $0.note]
        }
        webView.callAsyncJavaScript("""
            if (!CSS.highlights || !document.body) return;
            const sweep = window.__fumihaSweep;
            if (!speechOnly && sweep) sweep.finish();
            const keys = speechOnly ? ['speech'] : ['0', '1', '2', '3', 'underline', 'strike', 'wavy'];
            // The line under what is read is the script's to move and to take away.
            const line = speechOnly && sweep;
            if (!line) for (const key of keys) {
                CSS.highlights.delete('fumiha-' + key);
            }
            if (!speechOnly) window.__fumihaMarkRanges = [];
            // Frames are no highlight of the browser's: they are laid over the words, in the highlights' full colours.
            const framed = [], noted = [], frames = window.__fumihaFrames;
            if (!rows.length) { if (line) sweep.quiet(); else if (!speechOnly && frames) frames.set(framed, noted); return; }
            let lined = false;
            const nodes = [];
            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            let text = '';
            while (walker.nextNode()) {
                const node = walker.currentNode;
                if (node.length) nodes.push({node, start: text.length});
                text += node.data;
            }
            const norm = s => s.replace(/\\s+/g, ' ').trim();
            for (const {id, quote, offset, style, before, after, share, note} of rows) {
                if (!quote) continue;
                let start = offset;
                let matchLen = quote.length;
                const found = !speechOnly && (start < 0 || !text.startsWith(quote, start)) && (before || after)
                    && window.__fumihaFind && window.__fumihaFind(text, {quote, before, after, share, offset: -1});
                if (found) {
                    start = found.start;
                    matchLen = found.end - found.start;
                } else if (start < 0 || !text.startsWith(quote, start)) {
                    start = text.indexOf(quote);
                    if (start < 0 && norm(quote)) {
                        // Fallback for DOM nodes whose whitespace/line-breaks differ from plainText.
                        const escaped = norm(quote).replace(/[.*+?^${}()|[\\]\\\\]/g, '\\\\$&').replace(/ /g, '\\\\s+');
                        const rx = new RegExp(escaped);
                        const m = rx.exec(text);
                        if (m) {
                            start = m.index;
                            matchLen = m[0].length;
                        }
                    }
                    if (start < 0) continue;
                    if (speechOnly && text.indexOf(quote) >= 0) {
                        // Chapter offsets can differ from plain text around inline tags and breaks.
                        let next = text.indexOf(quote, start + 1);
                        while (next >= 0 && Math.abs(next - offset) < Math.abs(start - offset)) {
                            start = next;
                            next = text.indexOf(quote, start + 1);
                        }
                    } else if (!speechOnly && text.indexOf(quote, start + 1) >= 0 && matchLen === quote.length) continue;
                }
                const end = start + matchLen;
                const a = nodes.find(item => item.start + item.node.length > start);
                const b = nodes.find(item => item.start + item.node.length >= end);
                if (!a || !b) continue;
                const range = document.createRange();
                range.setStart(a.node, start - a.start);
                range.setEnd(b.node, end - b.start);
                if (note && !speechOnly) noted.push(range);
                if (style.startsWith('box-')) {
                    framed.push({id: id, range: range, color: ['#D4A017', '#2E5E8E', '#3D7051', '#B5527A'][+style.slice(4)]});
                    if (id) window.__fumihaMarkRanges.push({id: id, range: range});
                    continue;
                }
                const key = 'fumiha-' + style;
                if (!line && !CSS.highlights.has(key)) CSS.highlights.set(key, new Highlight());
                if (line) lined = true;
                else if (!speechOnly && sweep && made && id === made) sweep.grow(CSS.highlights.get(key), range, sweepMs);
                else CSS.highlights.get(key).add(range);
                if (!speechOnly && id) window.__fumihaMarkRanges.push({id: id, range: range});
                if (speechOnly) {
                    const rect = range.getClientRects()[0];
                    if (rect && (rect.top < 0 || rect.bottom > innerHeight || rect.left < 0 || rect.right > innerWidth)) {
                        window.scrollBy(rect.left + rect.width / 2 - innerWidth / 2,
                                        rect.top + rect.height / 2 - innerHeight / 2);
                    }
                }
                // Once the page has turned to it.
                if (line) sweep.line(range, flows);
            }
            if (line && !lined) sweep.quiet();
            if (!speechOnly && frames) {
                if (sweep && made && framed.some(frame => frame.id === made)) sweep.boxes(made, sweepMs);
                frames.set(framed, noted);
            }
            """, arguments: ["rows": rows, "speechOnly": speechOnly, "made": made ?? "", "flows": flows,
                             "sweepMs": Int(EpubSweepScriptKt.MARK_SWEEP_MS)], in: nil, in: .page, completionHandler: nil)
    }

    func applyStyle(_ style: FlowTypographyStyle) {
        currentStyle = style
        applyBackgroundColor(style)
        let css = style.buildCssText()
        guard let jsonData = try? JSONSerialization.data(withJSONObject: [css]),
              let jsonArray = String(data: jsonData, encoding: .utf8),
              jsonArray.count >= 2
        else { return }
        let cssLiteral = String(jsonArray.dropFirst().dropLast())
        webView.evaluateJavaScript(
            "window.__fumihaApplyStyle(\(cssLiteral), \(style.verticalRTL), \(style.snapsToLines));",
            completionHandler: nil)
        injectedStyle = style
        // Words may have been divided for their breaks, and the marks were on the undivided ones.
        if isPageLoaded {
            if !marks.isEmpty { renderMarks() }
            if speech != nil { renderMarks(speechOnly: true) }
        }
    }

    private func applyBackgroundColor(_ style: FlowTypographyStyle) {
        let hex = style.colors.bg
        backgroundColor = UIColor(hexString: hex) ?? .systemBackground
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let dict = message.body as? [String: Any] else { return }
        if message.name == "fumihaTap" {
            let x = (dict["x"] as? NSNumber)?.doubleValue ?? 0
            let y = (dict["y"] as? NSNumber)?.doubleValue ?? 0
            let w = (dict["w"] as? NSNumber)?.doubleValue ?? 0
            let h = (dict["h"] as? NSNumber)?.doubleValue ?? 0
            let size = bounds.size
            if size.width > 0, size.height > 0, w > 0, h > 0 {
                // The page counts in its own units, which are not the view's points while it is scaled.
                onTap?(CGPoint(x: x / w * size.width + webView.transform.tx, y: y / h * size.height), size)
            }
        } else if message.name == "fumihaMark" {
            if let id = dict["id"] as? String, !id.isEmpty {
                func share(_ key: String) -> Double { (dict[key] as? NSNumber)?.doubleValue ?? 0 }
                let aside = bounds.width > 0 ? webView.transform.tx / bounds.width : 0
                func edge(_ key: String) -> Double { (dict[key] as? NSNumber)?.doubleValue ?? -1 }
                onMarkTap?(MarkTap(id: id, x: share("x") + aside, y: share("y"), left: share("left") + aside, right: share("right") + aside,
                                   top: edge("top"), bottom: edge("bottom")))
            }
        } else if message.name == "fumihaPages" {
            guard (dict["load"] as? NSNumber)?.intValue == loadCount else { return }
            let count = max(1, (dict["pages"] as? NSNumber)?.intValue ?? 1)
            let index = max(0, min(count - 1, (dict["page"] as? NSNumber)?.intValue ?? 0))
            isPaginated = true
            pageIndex = index
            pageCount = count
            endsInLoneColumn = (dict["lone"] as? Bool) == true
            pageShift = 0
            placeOffset = (dict["offset"] as? NSNumber).flatMap { $0.intValue >= 0 ? $0.intValue : nil }
            placeSettled = placeOffset != nil || (dict["settled"] as? Bool) == true
            if loggedLayoutCount != loadCount {
                loggedLayoutCount = loadCount
                OpenLog.mark("\(layoutLogLabel) laid out")
            }
            // Every report, even of the same screen: a new chapter or layout needs its ink sheet.
            onPages?(index, count)
            placePage()
        } else if message.name == "fumihaSelection" {
            let text = (dict["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let offset = (dict["offset"] as? NSNumber)?.int32Value ?? -1
            let bottom = (dict["bottom"] as? NSNumber)?.doubleValue ?? -1
            selectionTop = CGFloat((dict["top"] as? NSNumber)?.doubleValue ?? -1)
            hasSelection = !text.isEmpty
            if hasSelection {
                let letters = dict["letters"] as? [String] ?? []
                pickedLetters = letters.count == 2 && !letters[0].isEmpty
                    ? PickedLetters(text: text, picked: letters[0], after: letters[1]) : nil
            }
            if hasSelection, let point = touchWatch.point {
                pickedUnderFinger = (text, offset, CGFloat(bottom))
                fingerMoved(point)
                onSelectionDrag?()
                return
            }
            pickedUnderFinger = nil
            onSelectionChange?(text, offset, CGFloat(bottom))
        }
    }

    /// The page geometry on its own, so the page count can be tested without a web view.
    nonisolated static let pageMathScript = """
    function fumihaPageOfRect(rect, extent, vertical, rtl, scrollX, scrollY) {
        if (vertical) return Math.floor((rect.top + scrollY + 1) / extent);
        if (rtl) return Math.floor((extent - rect.right - scrollX + 1) / extent);
        return Math.floor((rect.left + scrollX + 1) / extent);
    }
    // The page of a box's far edge, which is where the last content of a chapter ends.
    function fumihaPageOfEdge(rect, extent, vertical, rtl, scrollX, scrollY) {
        if (vertical) return Math.floor((rect.bottom + scrollY + 1) / extent);
        if (rtl) return Math.floor((extent - rect.left - scrollX + 1) / extent);
        return Math.floor((rect.right + scrollX + 1) / extent);
    }
    // A scroll width is not a page count: a trailing margin, the body's padding or the column
    // gap can make it a little longer than the screens that hold something, and rounding that
    // up added a blank screen at the end of every chapter. The last page with content wins.
    function fumihaPagesFor(lastContentPage, scrollSize, extent) {
        if (lastContentPage >= 0) return lastContentPage + 1;
        return Math.max(1, Math.ceil((scrollSize - 1) / extent));
    }
    """

    /// Which mark a tap falls on, on its own, so the answer is tested without a web view. A mark
    /// that cannot compare with the caret (it belongs to another document) is skipped.
    nonisolated static let markHitScript = """
    function fumihaMarkAt(caret, marks) {
        for (var i = 0; i < marks.length; i++) {
            try {
                if (marks[i].range.comparePoint(caret.startContainer, caret.startOffset) === 0) {
                    return marks[i].id;
                }
            } catch (ignored) {}
        }
        return '';
    }
    """

    /// Where a Turkish word may be broken at the end of a line. The system has no Turkish dictionary
    /// for it, so the words are broken by syllable, by the rules Android's `TurkishHyphens` has.
    nonisolated static let turkishScript = """
    function fumihaTurkishCuts(text) {
        var LATIN = /^\\p{Script=Latin}+$/u, WORD = /[\\p{L}\\p{Nd}\\p{Mn}]+/gu;
        var ADDRESS = /:\\/\\/|@|www\\.|[\\p{L}\\p{N}][.\\/\\\\_:][\\p{L}\\p{N}]/u;
        var out = [], piece, pieces = /\\S+/g;
        while ((piece = pieces.exec(text))) {
            var run = piece[0], word;
            if (run.length < 5 || run.indexOf('\\u00ad') >= 0 || ADDRESS.test(run)) continue;
            WORD.lastIndex = 0;
            while ((word = WORD.exec(run))) {
                var w = word[0], vowels = [], i;
                if (w.length < 5 || !LATIN.test(w)) continue;
                for (i = 0; i < w.length; i++) if ('aeıioöuüâîûAEIİOÖUÜÂÎÛ'.indexOf(w.charAt(i)) >= 0) vowels.push(i);
                for (i = 0; i + 1 < vowels.length; i++) {
                    var here = vowels[i], next = vowels[i + 1], gap = next - here - 1;
                    var at = gap === 0 ? next : gap === 1 ? here + 1 : gap === 2 ? here + 2 : next - 1;
                    if (at >= 2 && w.length - at >= 2) out.push(piece.index + word.index + at);
                }
            }
        }
        return out;
    }
    """

    /// Where a chapter's text holds the words asked for, on its own, so that it is tested without a
    /// web view. The text searched and the text shown differ in their spaces and line ends, so
    /// neither is counted: the words are the ones whose surroundings are most alike.
    nonisolated static let findScript = """
    function fumihaFind(text, target) {
        var quote = target.quote || '';
        if (!quote) return null;
        if (target.offset >= 0 && text.startsWith(quote, target.offset)) {
            return { start: target.offset, end: target.offset + quote.length };
        }
        function squeeze(s, places) {
            var out = [];
            for (var i = 0; i < s.length; i++) {
                var c = s.charAt(i);
                if (c === '\\u00ad' || /\\s/.test(c)) continue;
                out.push(c);
                if (places) places.push(i);
            }
            return out.join('');
        }
        var places = [];
        var body = squeeze(text, places), words = squeeze(quote);
        var before = squeeze(target.before || ''), after = squeeze(target.after || '');
        if (!words) return null;
        var expected = (target.share || 0) * body.length, best = -1, bestAlike = -1;
        for (var at = body.indexOf(words); at >= 0; at = body.indexOf(words, at + 1)) {
            var alike = 0, n = 0, end = at + words.length;
            while (n < before.length && at - 1 - n >= 0
                && body.charAt(at - 1 - n) === before.charAt(before.length - 1 - n)) n++;
            alike += n;
            n = 0;
            while (n < after.length && body.charAt(end + n) === after.charAt(n)) n++;
            alike += n;
            if (alike > bestAlike || (alike === bestAlike && Math.abs(at - expected) < Math.abs(best - expected))) {
                best = at;
                bestAlike = alike;
            }
        }
        if (best < 0) return null;
        return { start: places[best], end: places[best + words.length - 1] + 1 };
    }
    """

    private static let bootstrapScript = """
    (function() {
        if (window.__fumihaInstalled) return;
        \(pageMathScript)
        \(markHitScript)
        \(findScript)
        \(turkishScript)
        window.__fumihaInstalled = true;
        window.__fumihaFind = fumihaFind;
        var config = window.__fumihaConfig || {};
        var root = document.documentElement;
        var vertical = !!config.vertical;
        var snap = !!config.snap;
        var snappedHeight = false;
        var rtl = false;
        var page = 0;
        var pages = 1;
        var laidOut = 0;
        // What stands at the head of the page that is shown: the page is found again by it
        // when the screen is turned or the type is changed. 'end' is the chapter's last page.
        var anchor = config.start === 'end' ? 'end' : null;
        var start = typeof config.start === 'number' ? config.start : 0;
        // A screen asked for by its number, until the page is turned from it.
        var wanted = -1;
        // The chapter has all it is laid out with. Before that its words still move from screen to
        // screen, and one taken for the head of a screen would carry the page away with it.
        var settled = false;

        function post(name, body) {
            var handlers = window.webkit && window.webkit.messageHandlers;
            if (handlers && handlers[name]) handlers[name].postMessage(body);
        }
        // Without this the page is laid out 980 units wide and shrunk to fit, whatever the view's width.
        function fitViewport() {
            var others = document.querySelectorAll('meta[name="viewport"]');
            for (var i = 0; i < others.length; i++) {
                if (others[i].id !== '__fumiha_viewport') others[i].remove();
            }
            var meta = document.getElementById('__fumiha_viewport') || document.createElement('meta');
            meta.id = '__fumiha_viewport';
            meta.setAttribute('name', 'viewport');
            meta.setAttribute('content', 'width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no');
            (document.head || root).appendChild(meta);
        }
        // Rows that are read from the right lay their screens to the left, whether or not each
        // chapter says so itself: the package file may be the only place that does.
        function faceRight() {
            if (!config.rtl) return;
            root.setAttribute('dir', 'rtl');
            if (document.body) document.body.setAttribute('dir', 'rtl');
        }
        function setStyle(cssText) {
            var styleEl = document.getElementById('__fumiha_style') || document.createElement('style');
            styleEl.id = '__fumiha_style';
            styleEl.textContent = cssText;
            // Last in the head, so the reader's choices come after the publisher's.
            (document.head || root).appendChild(styleEl);
        }
        function ruled(name) {
            return getComputedStyle(root).getPropertyValue(name).trim() === '1';
        }
        // The system paints no highlight on the words a reading stands over while they lie bare in
        // the ruby; in an element of their own they are painted, and stand where they stood.
        function wrapRubyWords() {
            var readings = document.querySelectorAll('ruby');
            for (var i = 0; i < readings.length; i++) {
                for (var node = readings[i].firstChild; node; node = node.nextSibling) {
                    if (node.nodeType !== 3 || !/\\S/.test(node.data)) continue;
                    var words = document.createElement('span');
                    readings[i].insertBefore(words, node);
                    words.appendChild(node);
                    node = words;
                }
            }
        }
        function turkish(el) {
            for (; el && el.nodeType === 1; el = el.parentNode) {
                var tag = el.getAttribute('lang') || el.getAttribute('xml:lang');
                if (tag) return /^tr(?:[-_]|$)/i.test(tag);
            }
            return /^tr(?:[-_]|$)/i.test(config.lang || '');
        }
        // An empty element stands at each place a Turkish word may be broken: the book's text is
        // left as it is, so marks, searches and copied words still match it. Done once in a page,
        // before any place in it is held. Says whether pieces of text were divided.
        var cut = false;
        function cutTurkish() {
            if (cut) return false;
            cut = true;
            var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), nodes = [], node;
            while ((node = walker.nextNode())) {
                var parent = node.parentElement;
                if (!parent || node.length < 5 || !/\\S/.test(node.data)) continue;
                if (parent.closest('pre,code,kbd,samp,var,script,style,svg,math,textarea') || !turkish(parent)) continue;
                nodes.push(node);
            }
            nodes.forEach(function(text) {
                var cuts = fumihaTurkishCuts(text.data);
                if (!cuts.length) return;
                var pieces = document.createDocumentFragment(), from = 0;
                cuts.forEach(function(at) {
                    pieces.appendChild(document.createTextNode(text.data.slice(from, at)));
                    var mark = document.createElement('span');
                    mark.className = 'fumiha-cut';
                    pieces.appendChild(mark);
                    from = at;
                });
                pieces.appendChild(document.createTextNode(text.data.slice(from)));
                text.parentNode.replaceChild(pieces, text);
            });
            return nodes.length > 0;
        }
        // What the reader's text layout has to know of the publisher's before it goes over it:
        // which lines were centred or set to the far side, whether there is a style at all, and the
        // language, without which no word is broken at a line's end.
        function heedPublisher() {
            if (!document.body || !ruled('--fumiha-reader')) return;
            if (config.lang && !root.getAttribute('lang') && !root.getAttribute('xml:lang')) root.setAttribute('lang', config.lang);
            var styled = document.querySelector('link[rel~="stylesheet"], style:not([id^="__fumiha"]), body [style]');
            root.classList.toggle('fumiha-bare', !styled);
            root.classList.remove('fumiha-aligned');
            var fromRight = getComputedStyle(root).direction === 'rtl';
            var blocks = document.body.querySelectorAll('p, li, dd, dt, div, blockquote, section, article');
            for (var i = 0; i < blocks.length; i++) {
                var side = getComputedStyle(blocks[i]).textAlign.replace('-webkit-', '');
                if (side === 'center' || side === 'end' || side === (fromRight ? 'left' : 'right')) {
                    blocks[i].setAttribute('data-fumiha-align', '');
                } else {
                    blocks[i].removeAttribute('data-fumiha-align');
                }
            }
            root.classList.add('fumiha-aligned');
            var held = anchor && anchor !== 'end' ? offsetOf(anchor) : -1;
            if (cutTurkish() && held >= 0) anchor = rangeAt(held);
        }
        // Whether the lines are long enough to be justified without wide gaps between their words.
        function evenLines() {
            if (!ruled('--fumiha-measure')) { root.classList.remove('fumiha-justify'); return; }
            var pen = document.createElement('canvas').getContext('2d');
            var found = [], all = document.body.querySelectorAll('p, li, blockquote');
            for (var i = 0; pen && i < all.length && found.length < 9; i++) {
                var sample = all[i].textContent.trim().slice(0, 160), box = all[i].getClientRects()[0];
                if (sample.length < 60 || !box || !box.width) continue;
                var font = getComputedStyle(all[i]);
                pen.font = font.fontStyle + ' ' + font.fontWeight + ' ' + font.fontSize + ' ' + font.fontFamily;
                var wide = pen.measureText(sample).width + (parseFloat(font.letterSpacing) || 0) * sample.length;
                if (wide > 0) found.push(box.width / (wide / sample.length));
            }
            found.sort(function(a, b) { return a - b; });
            root.classList.toggle('fumiha-justify', found.length > 0 && found[found.length >> 1] >= config.tidy);
        }
        function veil(on) {
            var el = document.getElementById('__fumiha_veil');
            if (on && !el) {
                el = document.createElement('style');
                el.id = '__fumiha_veil';
                el.textContent = 'html { visibility: hidden !important; }';
                root.appendChild(el);
            } else if (!on && el) {
                el.remove();
            }
        }
        function extent() {
            return vertical ? window.innerHeight : window.innerWidth;
        }
        function pageOf(rect) {
            return fumihaPageOfRect(rect, extent(), vertical, rtl, window.scrollX, window.scrollY);
        }
        function rectOf(range) {
            var rects = range.getClientRects();
            if (rects.length) return rects[0];
            var node = range.startContainer;
            if (node.nodeType === 3 && node.length) {
                var probe = document.createRange();
                var at = Math.min(range.startOffset, node.length - 1);
                probe.setStart(node, at);
                probe.setEnd(node, at + 1);
                rects = probe.getClientRects();
                if (rects.length) return rects[0];
            }
            var el = node.nodeType === 1 ? node : node.parentElement;
            return el ? el.getBoundingClientRect() : null;
        }
        function place(n) {
            page = Math.max(0, Math.min(pages - 1, n));
            var at = page * extent();
            if (vertical) window.scrollTo(0, at);
            else window.scrollTo(rtl ? -at : at, 0);
        }
        function mark() {
            anchor = null;
            wanted = -1;
            start = 0;
            if (!document.body || !document.caretRangeFromPoint) return;
            var style = getComputedStyle(document.body);
            var x = vertical || rtl
                ? window.innerWidth - parseFloat(style.paddingRight) - 2
                : parseFloat(style.paddingLeft) + 2;
            // A picture or a heading's margin may stand at the head; the first words under it will do.
            for (var y = parseFloat(style.paddingTop) + 2; y < window.innerHeight; y += 24) {
                var range = document.caretRangeFromPoint(x, y);
                var rect = range ? rectOf(range) : null;
                if (rect && pageOf(rect) === page) { anchor = range; return; }
                if (vertical) return;
            }
        }
        // The letters of a chapter are counted through its text as it stands in the document.
        function offsetOf(range) {
            var before = document.createRange();
            before.selectNodeContents(document.body);
            before.setEnd(range.startContainer, range.startOffset);
            return before.toString().length;
        }
        function rangeAt(offset) {
            var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            var at = 0, node;
            while ((node = walker.nextNode())) {
                if (offset < at + node.length) {
                    var range = document.createRange();
                    // A letter and not the gap before it: at a line's head that is the end of the line above.
                    range.setStart(node, offset - at);
                    range.setEnd(node, offset - at + 1);
                    return range;
                }
                at += node.length;
            }
            return null;
        }
        // The text ends short of its last screen's far edge, and a page cannot be moved past the
        // end of what there is: a mark at that edge lets the last screen be shown whole.
        function lastEdge() {
            var end = document.getElementById('__fumiha_end');
            if (!end) {
                end = document.createElement('div');
                end.id = '__fumiha_end';
                end.style.cssText = 'position: absolute; width: 1px; height: 1px; visibility: hidden; pointer-events: none;';
                root.appendChild(end);
            }
            return end;
        }
        // Holds the page to the place asked for; says whether the chapter has it.
        function aim(target) {
            if (window.CSS && CSS.highlights) CSS.highlights.delete('fumiha-focus');
            if (!document.body) return false;
            if (!target.quote && target.offset >= 0) {
                anchor = rangeAt(target.offset);
                return !!anchor;
            }
            if (target.screen >= 0) {
                anchor = null;
                start = 0;
                wanted = target.screen;
                return true;
            }
            var text = document.createRange();
            text.selectNodeContents(document.body);
            var found = fumihaFind(text.toString(), target);
            var first = found && rangeAt(found.start), last = found && rangeAt(found.end - 1);
            if (!first || !last) return false;
            anchor = first;
            if ((target.marked || target.lit) && window.CSS && CSS.highlights) {
                var words = document.createRange();
                words.setStart(first.startContainer, first.startOffset);
                words.setEnd(last.endContainer, last.endOffset);
                if (target.marked) CSS.highlights.set('fumiha-focus', new Highlight(words));
                else lightUp(words, target.still);
            }
            return true;
        }
        // Lights words up once the page is at rest, over the highlight they may have, which is kept
        // under a name of its own and is after it as it was.
        var lights = 0;
        function lightUp(words, still) {
            var turn = ++lights, began = 0, last = 0, sheet = document.getElementById('__fumiha_lit');
            if (!sheet) {
                sheet = document.createElement('style');
                sheet.id = '__fumiha_lit';
                (document.head || root).appendChild(sheet);
            }
            function wash(strength) {
                sheet.textContent = '::highlight(fumiha-lit) { background-color: rgba(128, 128, 128, ' + strength.toFixed(2) + '); }';
            }
            var over = new Highlight(words);
            over.priority = 10;
            function step(now) {
                if (turn !== lights) return;
                if (!settled) { requestAnimationFrame(step); return; }
                if (!began) began = now + 350;
                var gone = now - began;
                if (gone >= (still ? 2000 : 1500)) { CSS.highlights.delete('fumiha-lit'); return; }
                if (gone >= 0 && now - last >= 40) {
                    if (!last) CSS.highlights.set('fumiha-lit', over);
                    if (!still || !last) wash(still ? 0.5 : 0.5 * Math.sin(Math.PI * (gone % 750) / 750));
                    last = now;
                }
                requestAnimationFrame(step);
            }
            requestAnimationFrame(step);
        }
        function report() {
            post('fumihaPages', {
                page: page, pages: pages, load: config.load, settled: settled, lone: lone,
                offset: anchor && anchor !== 'end' ? offsetOf(anchor) : -1
            });
        }
        // Whether the last screen of two columns holds something in the first alone. Anything that
        // reaches past the middle, be it one line, a picture or a rule, makes it a page of two.
        var lone = false;
        function endsInOneColumn() {
            if (vertical || rtl || !document.body || getComputedStyle(document.body).columnCount !== '2') return false;
            var head = (pages - 1) * extent() - window.scrollX, middle = head + extent() / 2, first = false, second = false;
            function look(rects) {
                var here = false;
                for (var i = 0; i < rects.length; i++) {
                    var box = rects[i];
                    if (box.width <= 0 || box.height <= 0 || box.right <= head + 1) continue;
                    here = true;
                    if (box.right > middle + 1) second = true; else first = true;
                }
                return here;
            }
            document.body.querySelectorAll('img,svg,video,canvas,hr,table,math,iframe,object,input,button').forEach(function(e) {
                look(e.getClientRects());
            });
            var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), nodes = [], node, before = 0;
            while ((node = walker.nextNode())) if (/[^\\s\\u200B\\u00AD\\uFEFF]/.test(node.data)) nodes.push(node);
            // The text is read from its end; once a good many pieces lie on earlier screens, so does the rest.
            for (var k = nodes.length - 1; k >= 0 && !second && before < 40; k--) {
                var range = document.createRange();
                range.selectNodeContents(nodes[k]);
                if (!look(range.getClientRects())) before++;
            }
            return first && !second;
        }
        // The last screen that holds a line of text or a picture, as a page number. Empty
        // elements, trailing margins and the column gap hold nothing and add no screen.
        function lastContentPage() {
            if (!document.body) return -1;
            var best = -1;
            var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            var candidates = [];
            var node;
            while ((node = walker.nextNode())) {
                if (node.data && /\\S/.test(node.data)) {
                    candidates.push(node);
                    // A hidden last node (a script, an annotation) holds no screen; try the ones before it.
                    if (candidates.length > 8) candidates.shift();
                }
            }
            for (var c = candidates.length - 1; c >= 0 && best < 0; c--) {
                var range = document.createRange();
                range.selectNodeContents(candidates[c]);
                var box = range.getBoundingClientRect();
                if (box.width > 0 && box.height > 0) {
                    best = fumihaPageOfEdge(box, extent(), vertical, rtl, window.scrollX, window.scrollY);
                }
            }
            var media = document.body.querySelectorAll('img, svg, video, canvas, hr');
            for (var j = 0; j < media.length; j++) {
                var rect = media[j].getBoundingClientRect();
                if (rect.width > 0 && rect.height > 0) {
                    best = Math.max(best, fumihaPageOfEdge(rect, extent(), vertical, rtl, window.scrollX, window.scrollY));
                }
            }
            return best;
        }
        // A screen holds whole lines: its height is cut back to a multiple of the line height, so
        // the line at its foot is never half shown and then repeated at the head of the next screen.
        function snapHeight() {
            if (!document.body) return;
            if (!snap || vertical) {
                if (snappedHeight) {
                    document.body.style.removeProperty('height');
                    snappedHeight = false;
                }
                return;
            }
            var bodyStyle = getComputedStyle(document.body);
            var line = parseFloat(bodyStyle.lineHeight);
            var padTop = parseFloat(bodyStyle.paddingTop) || 0;
            var padBottom = parseFloat(bodyStyle.paddingBottom) || 0;
            if (!isFinite(line) || line <= 0) return;
            var available = window.innerHeight - padTop - padBottom;
            if (available <= 0) return;
            var snapped = Math.floor(available / line) * line;
            if (snapped <= 0) return;
            document.body.style.setProperty('height', (snapped + padTop + padBottom) + 'px', 'important');
            snappedHeight = true;
        }
        function layout() {
            if (!document.body) return false;
            var frames = window.__fumihaFrames;
            if (frames) frames.clear();
            rtl = getComputedStyle(root).direction === 'rtl';
            evenLines();
            snapHeight();
            laidOut = extent();
            if (laidOut <= 0) return false;
            var el = document.scrollingElement || root;
            var end = lastEdge();
            end.style.left = '0px';
            end.style.top = '0px';
            pages = fumihaPagesFor(lastContentPage(), vertical ? el.scrollHeight : el.scrollWidth, laidOut);
            lone = endsInOneColumn();
            if (vertical) end.style.top = (pages * laidOut - 1) + 'px';
            else end.style.left = (rtl ? -(pages - 1) * laidOut : pages * laidOut - 1) + 'px';
            var rect = anchor && anchor !== 'end' ? rectOf(anchor) : null;
            // A place kept in other type or on another device lies on the screen it falls in, not the nearest.
            place(anchor === 'end' ? pages - 1 : rect ? pageOf(rect) : wanted >= 0 ? wanted : start > 0 ? Math.floor(start * pages + 0.01) : page);
            if (frames) frames.place();
            report();
            return true;
        }
        function show() {
            // The veil goes as soon as there is a page to show. Lifting it before the body
            // exists is what made the gap before a chapter look blank, and waiting for
            // late fonts made it long; the page is laid out again when they arrive.
            if (!document.body) return;
            layout();
            veil(false);
        }
        window.__fumihaLayout = show;
        window.__fumihaApplyStyle = function(cssText, isVertical, snaps) {
            vertical = !!isVertical;
            snap = !!snaps;
            setStyle(cssText);
            heedPublisher();
            show();
        };
        window.__fumihaReveal = function(target) {
            settled = true;
            // Words that are no longer there leave about where they were.
            if (!aim(target)) { anchor = null; wanted = Math.round((target.share || 0) * pages); }
            layout();
            if (!anchor) { mark(); report(); }
        };
        window.__fumihaTurn = function(n) {
            settled = true;
            place(n);
            mark();
            report();
        };

        fitViewport();
        faceRight();
        if (config.css) setStyle(config.css);
        veil(true);
        document.addEventListener('DOMContentLoaded', function() {
            fitViewport();
            faceRight();
            wrapRubyWords();
            if (config.css) setStyle(config.css);
            heedPublisher();
            if (config.target) aim(config.target);
            else if (config.offset >= 0 && document.body) anchor = rangeAt(config.offset);
            show();
        }, false);
        // The publisher's styles, pictures and fonts that arrive late move the text; the page is
        // counted again. Only then is what stands at its head taken for the place in the book.
        window.addEventListener('load', function() {
            heedPublisher();
            show();
            if (settled) return;
            settled = true;
            if (!anchor || anchor === 'end') mark();
            report();
        }, false);
        if (document.fonts && document.fonts.ready) document.fonts.ready.then(show);
        // A font that arrives after the page is already shown still moves the text, so the
        // pages are counted again once it has loaded.
        if (document.fonts && document.fonts.addEventListener) {
            document.fonts.addEventListener('loadingdone', show, false);
        }
        window.addEventListener('resize', layout, false);
        // A link to a note, a sentence read aloud or a dragged selection leaves the page between
        // two screens; it settles on the nearer one, once the scrolling has stopped.
        var settleTimer = 0;
        window.addEventListener('scroll', function() {
            if (!laidOut || laidOut !== extent()) return;
            var at = Math.abs(vertical ? window.scrollY : window.scrollX);
            var nearest = Math.round(at / laidOut);
            if (Math.abs(at - nearest * laidOut) < 1 && nearest === page) return;
            // The system scrolls under a finger that picks words near an edge; the page is held still.
            if (window.__fumihaPicking) { place(page); return; }
            clearTimeout(settleTimer);
            settleTimer = setTimeout(function() {
                if (!laidOut || laidOut !== extent()) return;
                var settledAt = Math.abs(vertical ? window.scrollY : window.scrollX);
                var settledPage = Math.round(settledAt / laidOut);
                if (Math.abs(settledAt - settledPage * laidOut) < 1 && settledPage === page) return;
                place(settledPage);
                mark();
                report();
            }, 200);
        }, false);
        // A page that never finishes loading is still shown, laid out once more if it can be.
        setTimeout(function() { layout(); veil(false); }, 400);
        // A tap that closes a selection closes the tools with it; it does not turn the page.
        document.addEventListener('click', function(e) {
            if (e.target && e.target.closest && e.target.closest('a[href]')) return;
            var sel = window.getSelection ? window.getSelection() : null;
            if (sel && !sel.isCollapsed && sel.toString().trim().length > 0) {
                sel.removeAllRanges();
                post('fumihaSelection', { text: '', offset: -1, bottom: -1 });
                return;
            }
            // A tap on a marked sentence opens that mark's tools; the page does not turn under it.
            var markRanges = window.__fumihaMarkRanges || [];
            if (markRanges.length && document.caretRangeFromPoint
                && window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fumihaMark) {
                var caret = document.caretRangeFromPoint(e.clientX, e.clientY);
                var marked = caret ? fumihaMarkAt(caret, markRanges) : '';
                if (marked) {
                    var across = markWidth(marked);
                    window.webkit.messageHandlers.fumihaMark.postMessage({
                        id: marked, x: e.clientX / window.innerWidth, y: e.clientY / window.innerHeight,
                        left: across.left / window.innerWidth, right: across.right / window.innerWidth,
                        top: across.top, bottom: across.bottom
                    });
                    return;
                }
            }
            if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fumihaTap) {
                window.webkit.messageHandlers.fumihaTap.postMessage({
                    x: e.clientX,
                    y: e.clientY,
                    w: window.innerWidth,
                    h: window.innerHeight
                });
            }
        }, false);
        // How far a mark reaches from side to side on the screen that is shown, and from where to where down it.
        function markWidth(id) {
            var left = window.innerWidth, right = 0, top = window.innerHeight, bottom = 0;
            (window.__fumihaMarkRanges || []).forEach(function(mark) {
                if (mark.id !== id) return;
                Array.prototype.forEach.call(mark.range.getClientRects(), function(box) {
                    if (box.right <= 0 || box.left >= window.innerWidth || box.bottom <= 0 || box.top >= window.innerHeight) return;
                    left = Math.min(left, Math.max(0, box.left));
                    right = Math.max(right, Math.min(window.innerWidth, box.right));
                    top = Math.min(top, Math.max(0, box.top));
                    bottom = Math.max(bottom, Math.min(window.innerHeight, box.bottom));
                });
            });
            return left < right ? { left: left, right: right, top: top, bottom: bottom } : { left: 0, right: 0, top: -1, bottom: -1 };
        }
        // The last line's bottom puts a selection's end handle where the tools must not sit.
        function selectionBottom(range) {
            var rects = range.getClientRects();
            return rects.length ? rects[rects.length - 1].bottom : -1;
        }
        function selectionTop(range) {
            var rects = range.getClientRects();
            return rects.length ? rects[0].top : -1;
        }
        document.addEventListener('selectionchange', function() {
            var sel = window.getSelection ? window.getSelection() : null;
            if (!sel || !sel.rangeCount) return;
            if (sel.isCollapsed || !document.body) {
                // The words are gone; the reader closes the tools that were about them.
                post('fumihaSelection', { text: '', offset: -1, bottom: -1 });
                return;
            }
            var range = sel.getRangeAt(0);
            var raw = range.toString();
            var text = raw.trim();
            if (!text) return;
            var prefix = document.createRange();
            prefix.selectNodeContents(document.body);
            prefix.setEnd(range.startContainer, range.startOffset);
            var offset = prefix.toString().length + raw.indexOf(text);
            if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fumihaSelection) {
                window.webkit.messageHandlers.fumihaSelection.postMessage({
                    text: text,
                    letters: window.__fumihaPicked ? window.__fumihaPicked() : null,
                    offset: offset,
                    top: selectionTop(range),
                    bottom: selectionBottom(range)
                });
            }
        }, false);
    })();
    """
}

/// The book's page. Words picked on it have the reader's own menu, so the system's is not opened over it.
final class ReaderWebView: WKWebView {
    override func buildMenu(with builder: UIMenuBuilder) {
        super.buildMenu(with: builder)
        guard builder.system == .context else { return }
        for menu in builder.menu(for: .root)?.children.compactMap({ $0 as? UIMenu }) ?? [] { builder.remove(menu: menu.identifier) }
    }
}

/// Follows the finger over the page without taking part in what it does there.
final class PageTouchWatch: UIGestureRecognizer {
    /// Where the finger is, and nil once it is lifted.
    var onTouch: ((CGPoint?) -> Void)?
    private(set) var point: CGPoint?

    init() {
        super.init(target: nil, action: nil)
        cancelsTouchesInView = false
        delaysTouchesBegan = false
        delaysTouchesEnded = false
    }

    override func canPrevent(_ other: UIGestureRecognizer) -> Bool { false }
    override func canBePrevented(by other: UIGestureRecognizer) -> Bool { false }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) { follow(touches) }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) { follow(touches) }
    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) { lift(event) }
    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent) { lift(event) }

    private func follow(_ touches: Set<UITouch>) {
        guard let touch = touches.first else { return }
        point = touch.location(in: view)
        onTouch?(point)
    }

    private func lift(_ event: UIEvent) {
        let left = event.touches(for: self)?.contains { $0.phase != .ended && $0.phase != .cancelled } ?? false
        guard !left else { return }
        point = nil
        onTouch?(nil)
        state = .failed
    }
}

/// Turns one page when the finger that picks words rests at an edge of it, and no other until it has
/// left the edge and come back.
@MainActor
final class EdgeDwell {
    static let wait: TimeInterval = 1
    var onTurn: ((Int) -> Void)?
    private var edge: Int?
    private var waiting: DispatchWorkItem?

    /// The way the page turns at [point]: forwards (1) at its foot and at the lower half of the side
    /// the next page lies on, back (-1) at its head and at the upper half of the other side. The
    /// sides are narrow, as lines begin and end just beside them.
    nonisolated static func edge(at point: CGPoint, in size: CGSize, fromRight: Bool) -> Int? {
        guard size.width > 0, size.height > 0 else { return nil }
        if point.y >= size.height - 36 { return 1 }
        if point.y <= 36 { return -1 }
        let ahead = fromRight ? point.x <= 14 : point.x >= size.width - 14
        let behind = fromRight ? point.x >= size.width - 14 : point.x <= 14
        if ahead, point.y > size.height / 2 { return 1 }
        if behind, point.y < size.height / 2 { return -1 }
        return nil
    }

    func moved(to next: Int?) {
        guard next != edge else { return }
        edge = next
        waiting?.cancel()
        waiting = nil
        guard let next else { return }
        let work = DispatchWorkItem { [weak self] in self?.onTurn?(next) }
        waiting = work
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.wait, execute: work)
    }
}

extension UIColor {
    convenience init?(hexString: String) {
        var hex = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
        if hex.hasPrefix("#") { hex.removeFirst() }
        guard hex.count == 6 || hex.count == 8, let value = UInt64(hex, radix: 16) else { return nil }
        let alpha = hex.count == 8 ? CGFloat(value & 0xFF) / 255.0 : 1.0
        let rgb = hex.count == 8 ? value >> 8 : value
        self.init(
            red: CGFloat((rgb >> 16) & 0xFF) / 255.0,
            green: CGFloat((rgb >> 8) & 0xFF) / 255.0,
            blue: CGFloat(rgb & 0xFF) / 255.0,
            alpha: alpha
        )
    }
}

// MARK: - The tour's sample page

extension FlowWebReaderView {
    /// A flowing page for the tour's sample book. It takes no touch: the tour answers them all.
    static func tourPage() -> FlowWebReaderView {
        let view = FlowWebReaderView(frame: .zero)
        view.isUserInteractionEnabled = false
        return view
    }

    /// Sets one chapter of the tour's book with the reading settings in [state], the way a book's
    /// chapter is set, and marks the sentences the tour names. A held sentence is washed in the
    /// blue of a selection, a highlight is kept as the reader keeps one, and the sentence read
    /// aloud carries the reading mark.
    func showTourPage(
        state: UiState, key: String, html: String,
        selected: String, marked: String, markStyle: String, spoken: String
    ) {
        let style = FlowTypographyStyle(state: state, verticalRTL: false)
        let chapter = FlowChapter(index: 0, title: "", html: html, plainText: "", baseURL: nil, fileURL: nil)
        let book = FlowBook(
            title: "", author: "", language: "", chapters: [chapter], toc: [],
            coverData: nil, ownVertical: false, cacheDir: nil
        )
        load(book: book, chapterIndex: 0, cacheKey: "tour:" + key, style: style)
        var next: [Mark] = []
        if !marked.isEmpty {
            next.append(Mark(quote: marked, style: ["line": "underline", "strike": "strike"][markStyle] ?? "0"))
        }
        if !selected.isEmpty { next.append(Mark(quote: selected, style: "1")) }
        setMarks(next)
        setSpeech(spoken.isEmpty ? nil : Mark(spokenText: spoken, offset: -1))
    }
}
