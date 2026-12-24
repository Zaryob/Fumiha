import Foundation

/// Where in a chapter of a flowing book its page begins.
struct ChapterPlace: Equatable, Sendable {
    /// How far into the chapter, from 0 to 1, counted in screens.
    var at: Double
    /// The letter of the chapter's text, which no layout moves. Nil in a place kept before it was
    /// remembered, and on a screen with no text.
    var offset: Int?
}

/// The positions of an EPUB: how far into it one is, in numbers that do not change with the type and
/// are the same on every device. They are counted as the EPUB engine on Android counts them, one to
/// each kilobyte a chapter takes in the file.
struct BookPositions: Equatable, Sendable {
    /// How many each chapter holds; one that stands outside the reading order holds none.
    let counts: [Int]
    /// The number each chapter begins at, from 1.
    let starts: [Int]
    let total: Int

    init?(counts: [Int]) {
        let total = counts.reduce(0, +)
        guard total > 0 else { return nil }
        var next = 1
        self.counts = counts
        starts = counts.map { count in
            defer { next += count }
            return min(next, total)
        }
        self.total = total
    }

    /// How many a chapter of [bytes] in the file has.
    static func count(bytes: Int) -> Int { max(1, Int((Double(bytes) / 1024).rounded(.up))) }

    /// The number of the place [at], from 0 to 1, in the chapter that is [page] of the book.
    func number(page: Int, at: Double) -> Int {
        guard counts.indices.contains(page - 1) else { return min(max(1, page), total) }
        let inside = Int((min(1, max(0, at)) * Double(max(0, counts[page - 1] - 1))).rounded(.up))
        return min(total, starts[page - 1] + inside)
    }

    /// The chapter and the place in it that [number] stands for.
    func place(of number: Int) -> (page: Int, at: Double) {
        place(before: Double(min(total, max(1, number)) - 1))
    }

    /// The place [share] of the way through the book.
    func place(share: Double) -> (page: Int, at: Double) {
        place(before: min(1, max(0, share)) * Double(total))
    }

    private func place(before passed: Double) -> (page: Int, at: Double) {
        let wanted = min(total, Int(passed) + 1)
        let index = counts.indices.last { counts[$0] > 0 && starts[$0] <= wanted } ?? 0
        return (index + 1, min(1, (passed - Double(starts[index] - 1)) / Double(max(1, counts[index]))))
    }

    /// The share of the book read once [through] of the chapter that is [page] is, both from 0 to 1.
    func share(page: Int, through: Double) -> Double {
        guard counts.indices.contains(page - 1) else { return 0 }
        return (Double(starts[page - 1] - 1) + Double(counts[page - 1]) * through) / Double(total)
    }
}

/// Where the reader is in a book, kept in one place so that the label, the percent and the saved place always agree.
struct ReadingPosition: Equatable, Sendable {
    /// 1-based: the page of a fixed-layout book, or the chapter of a flowing book.
    var page: Int
    var pages: Int
    /// 0-based screen inside a flowing chapter; always 0 for fixed-layout pages.
    var screen: Int
    var screens: Int
    var isFlowing: Bool
    /// The positions of an EPUB; without them every chapter counts the same.
    var positions: BookPositions?

    init(page: Int, pages: Int, screen: Int = 0, screens: Int = 1, isFlowing: Bool, positions: BookPositions? = nil) {
        self.positions = positions
        let pageCount = max(1, pages)
        let screenCount = max(1, screens)
        self.pages = pageCount
        self.page = min(max(1, page), pageCount)
        self.screens = screenCount
        self.screen = min(max(0, screen), screenCount - 1)
        self.isFlowing = isFlowing
    }

    /// How far into the chapter the reader is, 0 at its first screen. Saved beside the page so that it holds
    /// when the type size or the screen changes.
    var placeInChapter: Double {
        Double(screen) / Double(screens)
    }

    /// Whether the place [at], from 0 to 1, in the chapter that is [page] lies on the screen shown.
    func shows(page: Int, at: Double) -> Bool {
        page == self.page && ((placeInChapter - 0.0005)..<(placeInChapter + 1 / Double(screens) - 0.0005)).contains(at)
    }

    /// Share of the book read, counting the screen being shown as read.
    var fractionRead: Double {
        if isFlowing, let positions {
            return positions.share(page: page, through: Double(screen + 1) / Double(screens))
        }
        if isFlowing {
            return (Double(page - 1) + Double(screen + 1) / Double(screens)) / Double(pages)
        }
        return Double(page) / Double(pages)
    }

    /// The number shown for this place: its position in an EPUB, its page elsewhere.
    var shownNumber: Int { positions?.number(page: page, at: placeInChapter) ?? page }

    /// Whole percent, as every screen shows it. 100 only on the last screen of the last page, as on Android.
    var percent: Int {
        let value = Int((fractionRead * 100).rounded())
        if isAtEnd {
            return 100
        }
        return min(99, max(0, value))
    }

    /// True on the last screen of the last page.
    var isAtEnd: Bool {
        page == pages && screen == screens - 1
    }
}

/// A place in an EPUB in the form Android keeps it, which both apps write and read: the chapter's file
/// in the book, how far into it the place lies, and the words it picks out with the ones around them.
struct BookLocator: Equatable, Sendable {
    /// The chapter's file as the book names it, its letters not escaped.
    var file: String
    /// How far into the file, from 0 to 1.
    var share: Double
    /// The number of the place in the book; see [BookPositions].
    var number: Int?
    /// How far into the whole book, from 0 to 1.
    var bookShare: Double?
    var before = ""
    var words = ""
    var after = ""

    init(file: String, share: Double, number: Int?, bookShare: Double?) {
        self.file = file
        self.share = share
        self.number = number
        self.bookShare = bookShare
    }

    /// Reads a place either app kept. A quote in a notebook keeps its place inside a record of its own.
    init?(_ raw: String?) {
        func read(_ text: String?) -> [String: Any]? {
            text.flatMap { try? JSONSerialization.jsonObject(with: Data($0.utf8)) as? [String: Any] }
        }
        guard let outer = read(raw), let fields = outer["href"] == nil ? read(outer["locator"] as? String) : outer,
              let href = fields["href"] as? String else { return nil }
        let path = href.prefix { $0 != "#" && $0 != "?" }
        file = String((path.removingPercentEncoding ?? String(path)).drop { $0 == "/" })
        let places = fields["locations"] as? [String: Any] ?? [:]
        let inside = (places["progression"] as? NSNumber)?.doubleValue ?? 0
        share = inside.isFinite ? min(1, max(0, inside)) : 0
        number = (places["position"] as? NSNumber)?.intValue
        bookShare = (places["totalProgression"] as? NSNumber)?.doubleValue
        let text = fields["text"] as? [String: Any] ?? [:]
        before = text["before"] as? String ?? ""
        words = text["highlight"] as? String ?? ""
        after = text["after"] as? String ?? ""
    }

    var json: String {
        var places: [String: Any] = ["progression": share]
        if let number { places["position"] = number }
        if let bookShare { places["totalProgression"] = bookShare }
        var fields: [String: Any] = [
            "href": file.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? file,
            "type": "application/xhtml+xml",
            "locations": places,
        ]
        if !words.isEmpty { fields["text"] = ["before": before, "highlight": words, "after": after] }
        let data = try? JSONSerialization.data(withJSONObject: fields, options: [.sortedKeys, .withoutEscapingSlashes])
        return data.map { String(decoding: $0, as: UTF8.self) } ?? ""
    }

    /// The place of a quote in a notebook, as Android keeps it beside the quote.
    func citation(text: String) -> String {
        let fields: [String: Any] = ["page": number ?? 1, "text": text, "locator": json, "boxes": [Any]()]
        let data = try? JSONSerialization.data(withJSONObject: fields, options: [.sortedKeys, .withoutEscapingSlashes])
        return data.map { String(decoding: $0, as: UTF8.self) } ?? ""
    }
}

/// What of a book has been read, as Android counts it: the parts of it that stayed on the screen for
/// two seconds. A page of a book of fixed pages is a part; a flowing book has a thousand.
struct ReadingCoverage {
    static let flowSlots = 1_000
    private static let settle: TimeInterval = 2

    private(set) var visited: Set<Int> = []
    private var shown: (slot: Int, since: TimeInterval)?

    init(data: Data) {
        for (index, byte) in data.enumerated() where byte != 0 {
            for bit in 0..<8 where byte & (1 << bit) != 0 { visited.insert(index * 8 + bit) }
        }
    }

    var data: Data {
        var bytes = [UInt8](repeating: 0, count: (visited.max() ?? -1) / 8 + 1)
        for slot in visited { bytes[slot / 8] |= 1 << (slot % 8) }
        return Data(bytes)
    }

    /// Takes the part on the screen now. Says whether the one before it has been read since.
    mutating func show(_ slot: Int, now: TimeInterval) -> Bool {
        if shown?.slot == slot { return false }
        let changed = rest(now: now)
        shown = (max(0, slot), now)
        return changed
    }

    /// Counts the part on the screen when it has stayed long enough. Says whether it is new.
    mutating func rest(now: TimeInterval) -> Bool {
        guard let shown, now - shown.since >= Self.settle else { return false }
        return visited.insert(shown.slot).inserted
    }
}
