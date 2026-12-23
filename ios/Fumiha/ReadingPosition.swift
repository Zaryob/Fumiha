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
