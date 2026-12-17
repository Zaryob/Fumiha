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

struct FlowTypographyStyle: Equatable {
    let fontSize: Double
    let fontFamily: String
    let fontWeight: String
    let lineHeight: Double
    let margin: Double
    let align: String
    let hyphenate: Bool
    let indent: Double
    let paragraphSpacing: Double
    let letterSpacing: Double
    let ignorePublisher: Bool
    let background: String
    let night: Bool
    let verticalRTL: Bool
    let customFontName: String
    let customFontPath: String
    let customFacesJson: String

    static let `default` = FlowTypographyStyle(
        fontSize: 18,
        fontFamily: "serif",
        fontWeight: "400",
        lineHeight: 1.55,
        margin: 24,
        align: "left",
        hyphenate: false,
        indent: 0,
        paragraphSpacing: 0.6,
        letterSpacing: 0,
        ignorePublisher: false,
        background: "paper",
        night: false,
        verticalRTL: false,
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
        align: String,
        hyphenate: Bool,
        indent: Double,
        paragraphSpacing: Double,
        letterSpacing: Double,
        ignorePublisher: Bool,
        background: String,
        night: Bool,
        verticalRTL: Bool,
        customFontName: String = "",
        customFontPath: String = "",
        customFacesJson: String = ""
    ) {
        self.fontSize = fontSize
        self.fontFamily = fontFamily
        self.fontWeight = fontWeight
        self.lineHeight = lineHeight
        self.margin = margin
        self.align = align
        self.hyphenate = hyphenate
        self.indent = indent
        self.paragraphSpacing = paragraphSpacing
        self.letterSpacing = letterSpacing
        self.ignorePublisher = ignorePublisher
        self.background = background
        self.night = night
        self.verticalRTL = verticalRTL
        self.customFontName = customFontName
        self.customFontPath = customFontPath
        self.customFacesJson = customFacesJson
    }

    init(state: UiState, verticalRTL: Bool) {
        self.fontSize = state.n(path: "r.f.size", default: 18)
        self.fontFamily = state.s(path: "r.f.family", default: "serif")
        self.fontWeight = state.s(path: "r.f.weight", default: "400")
        self.lineHeight = state.n(path: "r.f.line", default: 1.55)
        self.margin = state.n(path: "r.f.margin", default: 24)
        self.align = state.s(path: "r.a.align", default: "left")
        self.hyphenate = state.b(path: "r.a.hyph", default: false)
        self.indent = state.n(path: "r.a.indent", default: 0)
        self.paragraphSpacing = state.n(path: "r.a.para", default: 0.6)
        self.letterSpacing = state.n(path: "r.a.letter", default: 0)
        self.ignorePublisher = state.b(path: "r.a.nopub", default: false)
        self.background = state.readingBackground()
        self.night = state.b(path: "r.night", default: false)
        self.verticalRTL = verticalRTL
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
            return ("#F4ECD8", "#3B2F23", "#8B4513")
        case "green":
            return ("#E4EFE4", "#1F2E22", "#1B6B3A")
        case "ink", "slate":
            return ("#1F242B", "#D9DFE7", "#8EC5FC")
        default:
            return ("#FAF8F4", "#1C1B19", "#2457A7")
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

    func buildCssText() -> String {
        let palette = colors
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
            ? "writing-mode: vertical-rl; -webkit-writing-mode: vertical-rl;"
            : ""

        return """
        \(customCss)
        :root {
            color-scheme: \(night || background.lowercased() == "night" || background.lowercased() == "oled" || background.lowercased() == "ink" ? "dark" : "light");
        }
        html, body {
            background-color: \(palette.bg) !important;
            color: \(palette.fg)\(imp);
            font-family: \(cssFontStack)\(imp);
            font-size: \(fontSize)px\(imp);
            font-weight: \(weightNum)\(imp);
            line-height: \(lineHeight)\(imp);
            padding: 72px \(max(12, margin))px 84px \(max(12, margin))px !important;
            margin: 0 !important;
            text-align: \(textAlign)\(imp);
            hyphens: \(hyp);
            -webkit-hyphens: \(hyp);
            letter-spacing: \(letterSpacing)em\(imp);
            box-sizing: border-box;
            max-width: 100%;
            overflow-wrap: break-word;
            \(writingMode)
        }
        body p {
            margin-top: 0;
            margin-bottom: \(paragraphSpacing)em\(imp);
            text-indent: \(indent)em\(imp);
        }
        a {
            color: \(palette.link)\(imp);
        }
        img, svg {
            max-width: 100% !important;
            height: auto !important;
        }
        ruby rt {
            font-size: 0.55em;
        }
        ::highlight(fumiha-0) { background-color: #D4A01773; }
        ::highlight(fumiha-1) { background-color: #2E5E8E73; }
        ::highlight(fumiha-2) { background-color: #3D705173; }
        ::highlight(fumiha-3) { background-color: #B5527A73; }
        ::highlight(fumiha-underline) { text-decoration: underline; }
        ::highlight(fumiha-strike) { text-decoration: line-through; }
        ::highlight(fumiha-wavy) { text-decoration: underline wavy; }
        ::highlight(fumiha-speech) { background-color: #FFD60A66; }
        """
    }
}

final class FlowWebReaderView: UIView, WKNavigationDelegate, WKScriptMessageHandler {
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
    var onSelectionChange: ((String, Int32) -> Void)?

    struct Mark: Equatable {
        let quote: String
        let offset: Int
        let style: String

        init(spokenText: String, offset: Int) {
            quote = spokenText
            self.offset = offset
            style = "speech"
        }

        init(_ row: CatalogAnnotationRecord) {
            quote = row.quote
            offset = (row.fields["flowOffset"] as? NSNumber)?.intValue ?? -1
            style = ["underline", "strike", "wavy"].contains(row.style)
                ? row.style : String((0...3).contains(row.colorIndex) ? row.colorIndex : 0)
        }
    }

    private var marks: [Mark] = []
    private var speech: Mark?

    private var loadedChapterKey: String?
    private var currentStyle: FlowTypographyStyle = .default
    private var isPageLoaded = false

    override init(frame: CGRect) {
        let controller = WKUserContentController()
        let config = WKWebViewConfiguration()
        config.userContentController = controller
        config.defaultWebpagePreferences.allowsContentJavaScript = true

        let wv = WKWebView(frame: .zero, configuration: config)
        wv.isOpaque = false
        wv.backgroundColor = .clear
        wv.scrollView.backgroundColor = .clear
        wv.scrollView.contentInsetAdjustmentBehavior = .never
        self.webView = wv
        super.init(frame: frame)

        let weakProxy = WeakScriptHandler(target: self)
        controller.add(weakProxy, name: "fumihaTap")
        controller.add(weakProxy, name: "fumihaSelection")

        let bridgeScript = WKUserScript(
            source: Self.bootstrapScript,
            injectionTime: .atDocumentEnd,
            forMainFrameOnly: true
        )
        controller.addUserScript(bridgeScript)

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
        webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaTap")
        webView.configuration.userContentController.removeScriptMessageHandler(forName: "fumihaSelection")
    }

    func invalidateChapter() {
        loadedChapterKey = nil
    }

    func load(book: FlowBook, chapterIndex: Int, cacheKey: String, style: FlowTypographyStyle) {
        let safeIndex = max(0, min(chapterIndex, book.chapters.count - 1))
        let fullKey = "\(cacheKey)#\(safeIndex)"
        let styleChanged = style != currentStyle
        currentStyle = style

        if loadedChapterKey == fullKey {
            if styleChanged && isPageLoaded {
                applyStyle(style)
            }
            return
        }

        speech = nil
        loadedChapterKey = fullKey
        isPageLoaded = false
        applyBackgroundColor(style)

        let chapter = book.chapters[safeIndex]
        if let fileURL = chapter.fileURL, FileManager.default.fileExists(atPath: fileURL.path),
           let rootDir = book.cacheDir
        {
            webView.loadFileURL(fileURL, allowingReadAccessTo: rootDir)
        } else {
            webView.loadHTMLString(chapter.html, baseURL: chapter.baseURL)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        isPageLoaded = true
        applyStyle(currentStyle)
        if !marks.isEmpty { renderMarks() }
        if speech != nil { renderMarks(speechOnly: true) }
    }

    func setMarks(_ next: [Mark]) {
        guard marks != next else { return }
        marks = next
        if isPageLoaded { renderMarks() }
    }

    func setSpeech(_ next: Mark?) {
        guard speech != next else { return }
        speech = next
        if isPageLoaded { renderMarks(speechOnly: true) }
    }

    func clearSelection() {
        webView.evaluateJavaScript("window.getSelection()?.removeAllRanges()", completionHandler: nil)
    }

    private func renderMarks(speechOnly: Bool = false) {
        // Keep the document's text nodes intact so selection offsets survive font and layout changes.
        let active = speechOnly ? [speech].compactMap { $0 } : marks
        let rows: [[String: Any]] = active.map { ["quote": $0.quote, "offset": $0.offset, "style": $0.style] }
        webView.callAsyncJavaScript("""
            if (!CSS.highlights || !document.body) return;
            const keys = speechOnly ? ['speech'] : ['0', '1', '2', '3', 'underline', 'strike', 'wavy'];
            for (const key of keys) {
                CSS.highlights.delete('fumiha-' + key);
            }
            if (!rows.length) return;
            const nodes = [];
            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            let text = '';
            while (walker.nextNode()) {
                const node = walker.currentNode;
                if (node.length) nodes.push({node, start: text.length});
                text += node.data;
            }
            const norm = s => s.replace(/\\s+/g, ' ').trim();
            for (const {quote, offset, style} of rows) {
                if (!quote) continue;
                let start = offset;
                let matchLen = quote.length;
                if (start < 0 || !text.startsWith(quote, start)) {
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
                const key = 'fumiha-' + style;
                if (!CSS.highlights.has(key)) CSS.highlights.set(key, new Highlight());
                CSS.highlights.get(key).add(range);
                if (speechOnly) {
                    const rect = range.getClientRects()[0];
                    if (rect && (rect.top < 0 || rect.bottom > innerHeight || rect.left < 0 || rect.right > innerWidth)) {
                        window.scrollBy(rect.left + rect.width / 2 - innerWidth / 2,
                                        rect.top + rect.height / 2 - innerHeight / 2);
                    }
                }
            }
            """, arguments: ["rows": rows, "speechOnly": speechOnly], in: nil, in: .defaultClient, completionHandler: nil)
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
        webView.evaluateJavaScript("window.__fumihaApplyStyle(\(cssLiteral));", completionHandler: nil)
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
            let size = bounds.size
            if size.width > 0, size.height > 0 {
                onTap?(CGPoint(x: x, y: y), size)
            }
        } else if message.name == "fumihaSelection" {
            let text = (dict["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let offset = (dict["offset"] as? NSNumber)?.int32Value ?? -1
            onSelectionChange?(text, offset)
        }
    }

    private static let bootstrapScript = """
    (function() {
        if (window.__fumihaInstalled) return;
        window.__fumihaInstalled = true;
        window.__fumihaApplyStyle = function(cssText) {
            var styleEl = document.getElementById('__fumiha_style');
            if (!styleEl) {
                styleEl = document.createElement('style');
                styleEl.id = '__fumiha_style';
                (document.head || document.documentElement).appendChild(styleEl);
            }
            styleEl.textContent = cssText;
        };
        document.addEventListener('click', function(e) {
            if (e.target && e.target.closest && e.target.closest('a[href]')) return;
            var sel = window.getSelection ? window.getSelection().toString().trim() : '';
            if (sel.length > 0) return;
            if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fumihaTap) {
                window.webkit.messageHandlers.fumihaTap.postMessage({
                    x: e.clientX,
                    y: e.clientY,
                    w: window.innerWidth,
                    h: window.innerHeight
                });
            }
        }, false);
        document.addEventListener('selectionchange', function() {
            var sel = window.getSelection ? window.getSelection() : null;
            if (!sel || sel.isCollapsed || !sel.rangeCount || !document.body) return;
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
                    offset: offset
                });
            }
        }, false);
    })();
    """
}

private extension UIColor {
    convenience init?(hexString: String) {
        var hex = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
        if hex.hasPrefix("#") { hex.removeFirst() }
        guard hex.count == 6, let value = UInt64(hex, radix: 16) else { return nil }
        self.init(
            red: CGFloat((value >> 16) & 0xFF) / 255.0,
            green: CGFloat((value >> 8) & 0xFF) / 255.0,
            blue: CGFloat(value & 0xFF) / 255.0,
            alpha: 1.0
        )
    }
}
