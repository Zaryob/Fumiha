import Foundation
import FumihaKit
import UIKit
import WebKit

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
        verticalRTL: false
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
        verticalRTL: Bool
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
        default:
            return "Georgia, 'Iowan Old Style', serif"
        }
    }

    func buildCssText() -> String {
        let palette = colors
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
    var onSelectionChange: ((String, CGRect) -> Void)?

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
            let x = (dict["x"] as? NSNumber)?.doubleValue ?? 0
            let y = (dict["y"] as? NSNumber)?.doubleValue ?? 0
            let w = (dict["w"] as? NSNumber)?.doubleValue ?? 0
            let h = (dict["h"] as? NSNumber)?.doubleValue ?? 0
            onSelectionChange?(text, CGRect(x: x, y: y, width: w, height: h))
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
            var text = sel ? sel.toString().trim() : '';
            var rect = { x: 0, y: 0, w: 0, h: 0 };
            if (text.length > 0 && sel.rangeCount > 0) {
                var r = sel.getRangeAt(0).getBoundingClientRect();
                rect = { x: r.left, y: r.top, w: r.width, h: r.height };
            }
            if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fumihaSelection) {
                window.webkit.messageHandlers.fumihaSelection.postMessage({
                    text: text,
                    x: rect.x,
                    y: rect.y,
                    w: rect.w,
                    h: rect.h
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
