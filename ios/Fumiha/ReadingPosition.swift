/// Where in a chapter of a flowing book its page begins.
struct ChapterPlace: Equatable, Sendable {
    /// How far into the chapter, from 0 to 1, counted in screens.
    var at: Double
    /// The letter of the chapter's text, which no layout moves. Nil in a place kept before it was
    /// remembered, and on a screen with no text.
    var offset: Int?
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

    init(page: Int, pages: Int, screen: Int = 0, screens: Int = 1, isFlowing: Bool) {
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
        if isFlowing {
            return (Double(page - 1) + Double(screen + 1) / Double(screens)) / Double(pages)
        }
        return Double(page) / Double(pages)
    }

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
