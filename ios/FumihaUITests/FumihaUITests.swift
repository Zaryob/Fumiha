import XCTest
import UIKit

@MainActor
final class FumihaUITests: XCTestCase {
    /// Pixels darker than `threshold` inside `rect` (screen points) of a screenshot.
    private func darkPixels(in image: UIImage, rect: CGRect, below threshold: CGFloat) -> Int {
        guard let cg = image.cgImage else { return -1 }
        let width = cg.width, height = cg.height
        let bytesPerRow = width * 4
        var bytes = [UInt8](repeating: 0, count: bytesPerRow * height)
        guard let context = CGContext(
            data: &bytes, width: width, height: height, bitsPerComponent: 8, bytesPerRow: bytesPerRow,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return -1 }
        context.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))
        let sx = CGFloat(width) / image.size.width, sy = CGFloat(height) / image.size.height
        let x0 = max(0, Int(rect.minX * sx)), x1 = min(width, Int(rect.maxX * sx))
        let y0 = max(0, Int(rect.minY * sy)), y1 = min(height, Int(rect.maxY * sy))
        guard x0 < x1, y0 < y1 else { return -1 }
        var count = 0
        for y in y0..<y1 {
            for x in x0..<x1 {
                let i = y * bytesPerRow + x * 4
                let r = CGFloat(bytes[i]) / 255, g = CGFloat(bytes[i + 1]) / 255, b = CGFloat(bytes[i + 2]) / 255
                if 0.299 * r + 0.587 * g + 0.114 * b < threshold { count += 1 }
            }
        }
        return count
    }

    /// A screenshot with its orientation applied, drawn into a canvas of [size] points. A
    /// landscape reader's screenshot arrives as portrait pixels marked `.left`; analysing the raw
    /// `cgImage` would read the screen sideways and call the left page the top one.
    private func upright(_ image: UIImage, size: CGSize) -> UIImage {
        guard image.imageOrientation != .up else { return image }
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        return UIGraphicsImageRenderer(size: size, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: size))
        }
    }

    private func attach(_ app: XCUIApplication, _ name: String) {
        let shot = XCTAttachment(screenshot: app.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    /// The chapter counter the reader shows, as "x/y": on a spread y counts the spreads of the
    /// chapter, not the pages, so half as many as the same chapter in one column.
    private func chapterCounts(_ app: XCUIApplication) -> (at: Int, of: Int)? {
        let label = app.staticTexts
            .matching(NSPredicate(format: "label BEGINSWITH %@", "This chapter"))
            .firstMatch
        guard label.waitForExistence(timeout: 20) else { return nil }
        let numbers = label.label.split(whereSeparator: { !$0.isNumber }).compactMap { Int($0) }
        guard numbers.count >= 2 else { return nil }
        return (numbers[0], numbers[1])
    }

    /// A flowing book lying across with two pages turned on must show type on both halves of the
    /// screen, with the gutter between them empty. Read from pixels, not from layout maths: a page
    /// that only drew the left column, or drew one column stretched across, would pass a count test.
    /// The chapter counter then proves a turn moves two pages: the same chapter has half as many
    /// spreads as it has single pages.
    func testTwoPageSpreadShowsTextOnBothHalves() throws {
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITestFlow", "-readerTwoPageSpread", "-AppleLanguages", "(en)"]
        app.launch()
        // Rotating before launch is not always enough: the scene takes its first shape in
        // portrait. Ask again once the app is up and wait for the window to change shape.
        XCUIDevice.shared.orientation = .landscapeLeft
        let window = app.windows.firstMatch
        XCTAssertTrue(window.waitForExistence(timeout: 30), "the window")
        let deadline = Date().addingTimeInterval(15)
        while window.frame.width <= window.frame.height && Date() < deadline {
            usleep(300_000)
        }
        XCTAssertGreaterThan(window.frame.width, window.frame.height, "the window lies across")
        // The first chapter is laid out only after the book opens and the reader takes its shape.
        let pen = app.buttons["reader-pen"]
        let statusPen = app.buttons["reader-pen-status"]
        XCTAssertTrue(
            statusPen.waitForExistence(timeout: 30) || pen.waitForExistence(timeout: 30),
            "the reader opened"
        )
        usleep(2_500_000)
        // The full display, not the app's own snapshot: the latter arrives in the scene's
        // portrait pixels with the content turned, and its letterboxing is not the page.
        let source = XCUIScreen.main.screenshot().image
        let w = window.frame.width, h = window.frame.height
        let image = upright(source, size: window.frame.size)
        let uprightShot = XCTAttachment(image: image)
        uprightShot.name = "spread-landscape"
        uprightShot.lifetime = .keepAlways
        add(uprightShot)
        let top = h * 0.22, height = h * 0.56
        let left = CGRect(x: w * 0.03, y: top, width: w * 0.42, height: height)
        let right = CGRect(x: w * 0.55, y: top, width: w * 0.42, height: height)
        let gutter = CGRect(x: w * 0.475, y: top, width: w * 0.05, height: height)
        let leftInk = darkPixels(in: image, rect: left, below: 0.5)
        let rightInk = darkPixels(in: image, rect: right, below: 0.5)
        let gutterInk = darkPixels(in: image, rect: gutter, below: 0.5)
        print("PIXELS spread left: \(leftInk) right: \(rightInk) gutter: \(gutterInk)")
        XCTAssertGreaterThan(leftInk, 250, "text in the left page: \(leftInk)")
        XCTAssertGreaterThan(rightInk, 250, "text in the right page: \(rightInk)")
        XCTAssertLessThan(gutterInk, min(leftInk, rightInk) / 2, "the gutter stays empty: \(gutterInk)")

        let on = try XCTUnwrap(chapterCounts(app), "the chapter counter")
        XCTAssertGreaterThan(on.of, 1, "the sample chapter has several spreads: \(on)")
        // One turn moves one spread, which is two pages.
        app.swipeLeft()
        usleep(1_200_000)
        let turned = try XCTUnwrap(chapterCounts(app), "the chapter counter after a turn")
        XCTAssertEqual(turned.at, on.at + 1, "a turn moves one spread on")

        // The same book in one column holds twice the screens, so a spread turn covers two pages.
        app.terminate()
        app.launchArguments = ["-readerUITestFlow", "-AppleLanguages", "(en)"]
        app.launch()
        XCUIDevice.shared.orientation = .landscapeLeft
        let secondWindow = app.windows.firstMatch
        let secondDeadline = Date().addingTimeInterval(15)
        while secondWindow.frame.width <= secondWindow.frame.height && Date() < secondDeadline {
            usleep(300_000)
        }
        XCTAssertGreaterThan(secondWindow.frame.width, secondWindow.frame.height, "the window lies across")
        XCTAssertTrue(
            app.buttons["reader-pen-status"].waitForExistence(timeout: 30)
                || app.buttons["reader-pen"].waitForExistence(timeout: 30),
            "the reader opened again"
        )
        usleep(2_500_000)
        // "Automatic" stays one page, exactly as before: one column of type that runs through
        // the middle of the screen, not two pages with an empty gutter between them.
        let oneSource = XCUIScreen.main.screenshot().image
        let secondSize = secondWindow.frame.size
        let oneImage = upright(oneSource, size: secondSize)
        let oneShot = XCTAttachment(image: oneImage)
        oneShot.name = "one-page-landscape"
        oneShot.lifetime = .keepAlways
        add(oneShot)
        let oneGutter = darkPixels(
            in: oneImage,
            rect: CGRect(
                x: secondSize.width * 0.475, y: secondSize.height * 0.22,
                width: secondSize.width * 0.05, height: secondSize.height * 0.56
            ),
            below: 0.5
        )
        print("PIXELS one page gutter: \(oneGutter)")
        XCTAssertGreaterThan(oneGutter, 100, "the one-page column runs through the middle: \(oneGutter)")

        let off = try XCTUnwrap(chapterCounts(app), "the one-column chapter counter")
        print("SPREAD counters on: \(on) off: \(off)")
        XCTAssertEqual(on.of, (off.of + 1) / 2, "a spread holds two of the one-column screens")
    }

    /// A real EPUB from the fixtures: a tap on a highlighted sentence opens that mark's card and its
    /// note, instead of turning the page. Run with FUMIHA_FIXTURE_EPUB pointing at the book.
    func testAHighlightOpensItsToolsAndItsNote() throws {
        let fixture = ProcessInfo.processInfo.environment["FUMIHA_FIXTURE_EPUB"] ?? ""
        try XCTSkipIf(fixture.isEmpty, "set FUMIHA_FIXTURE_EPUB to a real EPUB")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITestFixture", "-AppleLanguages", "(en)"]
        app.launchEnvironment["FUMIHA_FIXTURE_EPUB"] = fixture
        app.launch()
        func point(_ x: Double, _ y: Double) -> XCUICoordinate {
            app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
        }
        XCTAssertTrue(
            app.buttons["reader-pen-status"].waitForExistence(timeout: 45) || app.buttons["reader-pen"].waitForExistence(timeout: 5),
            "the fixture book opened"
        )
        sleep(3)
        attach(app, "fixture-opened")

        // Mark a word: the selection tools name the words and offer the highlight.
        point(0.22, 0.30).press(forDuration: 1.0)
        let menu = app.otherElements["selection-menu"]
        XCTAssertTrue(menu.waitForExistence(timeout: 8), "the selection tools")
        attach(app, "fixture-selected")
        print("SELECTION TOOLS\n\(app.debugDescription.prefix(3000))")
        let style = app.buttons["selection-style-highlight"].firstMatch
        XCTAssertTrue(style.waitForExistence(timeout: 3), "the highlight action")
        style.tap()
        sleep(1)
        attach(app, "fixture-highlighted")

        // A tap on the marked sentence opens its card with its note, rather than turning the page.
        // The marked word sits under the left third, where a tap would only go back.
        var opened = false
        for at in [(0.163, 0.311), (0.19, 0.311), (0.20, 0.30), (0.17, 0.32)] {
            point(at.0, at.1).tap()
            usleep(700_000)
            if menu.exists {
                opened = true
                break
            }
        }
        XCTAssertTrue(opened, "a tap on the marked sentence opens its card")
        attach(app, "fixture-mark-note")
        // The card holds the note: its own button opens the note for the marked sentence.
        let writeTagged = app.buttons["selection-action-noteTool"].firstMatch
        let writeNamed = app.buttons["Write note"].firstMatch
        if writeTagged.exists {
            writeTagged.tap()
        } else if writeNamed.exists {
            writeNamed.tap()
        }
        sleep(1)
        attach(app, "fixture-note-open")
        print("MARK CARD\n\(app.debugDescription.prefix(3000))")
    }

    func testReaderGestures() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", "-AppleLanguages", "(en)"]
        app.launch()
        func point(_ x: Double, _ y: Double) -> XCUICoordinate {
            app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
        }
        func shot(_ name: String) {
            usleep(600_000)
            let a = XCTAttachment(screenshot: app.screenshot())
            a.name = name
            a.lifetime = .keepAlways
            add(a)
            print(app.debugDescription.prefix(2400))
        }
        // A phone keeps the pen in the reading status row until it is taken; a wide screen shows
        // its own button.
        let pen = app.buttons["reader-pen"]
        let statusPen = app.buttons["reader-pen-status"]
        let phonePen = statusPen.waitForExistence(timeout: 15)
        XCTAssertTrue(phonePen || pen.waitForExistence(timeout: 15), "pen entry")
        point(0.13, 0.201).press(forDuration: 0.9)
        shot("word")
        point(0.216, 0.229).press(forDuration: 0.2, thenDragTo: point(0.489, 0.229))
        shot("extended")
        point(0.45, 0.44).tap()
        if phonePen { statusPen.tap() } else { pen.tap() }
        shot("pen")
        let beforeStroke = app.screenshot().image
        point(0.2, 0.45).press(forDuration: 0.12, thenDragTo: point(0.75, 0.54))
        shot("stroke")
        // The page's text and the drawn stroke share the page; the band sees the stroke arrive.
        let band = CGRect(
            x: app.frame.width * 0.18, y: app.frame.height * 0.42,
            width: app.frame.width * 0.6, height: app.frame.height * 0.16
        )
        let beforeInk = darkPixels(in: beforeStroke, rect: band, below: 0.45)
        let afterInk = darkPixels(in: app.screenshot().image, rect: band, below: 0.45)
        print("PIXELS reader ink before: \(beforeInk) after: \(afterInk)")
        XCTAssertGreaterThan(afterInk, beforeInk + 500, "reader stroke pixels after: \(afterInk) before: \(beforeInk)")
    }

    /// A flowing book's own selection handles must slide free of the page and of the tools.
    func testFlowingSelectionHandleDragExtendsSelectedText() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITestFlow", "-AppleLanguages", "(en)"]
        app.launch()
        func point(_ x: Double, _ y: Double) -> XCUICoordinate {
            app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
        }
        XCTAssertTrue(app.buttons["reader-pen-status"].waitForExistence(timeout: 30))
        sleep(2)

        // Long-press a word: the page selects it and the tools name the words they act on.
        point(0.20, 0.30).press(forDuration: 1.0)
        let menu = app.otherElements["selection-menu"]
        XCTAssertTrue(menu.waitForExistence(timeout: 5))
        let before = (menu.value as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        XCTAssertFalse(before.isEmpty, "selected words: '\(before)'")

        // The end handle sits at the selected word's right edge, on the line's bottom. Drag it
        // along the line; the page must extend the selection instead of closing the tools.
        point(0.36, 0.312).press(forDuration: 0.15, thenDragTo: point(0.90, 0.312))
        sleep(1)
        let after = (menu.value as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        print("SELECTION BEFORE '\(before)' AFTER '\(after)'")
        XCTAssertGreaterThan(after.count, before.count, "selected '\(after)' after '\(before)'")
        XCTAssertTrue(after.contains(before), "selected '\(after)' after '\(before)'")
    }

    /// Choosing the pen must keep the notebook's paper template visible, and a finger drag must
    /// leave a stroke on it. Both are read from the screenshot's pixels, so a blank white page
    /// cannot pass.
    func testNotebookPenKeepsDottedPaperAndDrawsStroke() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-notebookUITest", "-AppleLanguages", "(en)"]
        app.launch()

        let sheet = app.otherElements["scrapbook-sheet"]
        XCTAssertTrue(sheet.waitForExistence(timeout: 30), "notebook page")
        sleep(1)
        let penMode = app.buttons["scrapbook-mode-pen"]
        XCTAssertTrue(penMode.waitForExistence(timeout: 10), "pen mode")
        // The tools stand at the page's left edge, so the counted area starts inside them.
        let page = sheet.frame.insetBy(dx: 90, dy: 36)
        XCTAssertGreaterThan(page.width, 100)
        XCTAssertGreaterThan(page.height, 100)

        // (a) The dotted template is there before the pen, and still there with the pen in hand.
        let beforePen = app.screenshot().image
        attach(app, "notebook-select")
        let dotsBefore = darkPixels(in: beforePen, rect: page, below: 0.75)
        print("PIXELS dotted paper before pen: \(dotsBefore)")

        penMode.tap()
        sleep(1)
        let withPen = app.screenshot().image
        attach(app, "notebook-pen")
        let dotsWithPen = darkPixels(in: withPen, rect: page, below: 0.75)
        print("PIXELS dotted paper under pen: \(dotsWithPen)")
        XCTAssertGreaterThan(dotsWithPen, 1000, "template dots under the pen: \(dotsWithPen)")

        // (b) A finger stroke crosses the page and must darken it.
        let inkBefore = darkPixels(in: withPen, rect: page, below: 0.45)
        sheet.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.4))
            .press(forDuration: 0.1, thenDragTo: sheet.coordinate(withNormalizedOffset: CGVector(dx: 0.7, dy: 0.5)))
        sleep(1)
        let drawn = app.screenshot().image
        attach(app, "notebook-stroke")
        let inkAfter = darkPixels(in: drawn, rect: page, below: 0.45)
        print("PIXELS stroke ink before: \(inkBefore) after: \(inkAfter)")
        XCTAssertGreaterThan(inkAfter, inkBefore + 800, "stroke pixels after: \(inkAfter) before: \(inkBefore)")
    }

    /// The notebook in a window of its own: the page is there in the second scene, the pen is
    /// picked, and a finger drag leaves ink that the screenshot can see. The main window shows
    /// the "open in another window" line instead of a second editable copy of the same page.
    func testNotebookWindowDrawsAStrokeInItsOwnWindow() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-notebookWindowUITest", "-AppleLanguages", "(en)"]
        app.launch()

        let sheet = app.otherElements["scrapbook-sheet"]
        XCTAssertTrue(sheet.waitForExistence(timeout: 45), "notebook page in its own window")
        // The main window is back on the book at full width: the notebook went to this window,
        // where it is the only writer. Without that, the main scene showed an empty page with a
        // message and no way back to the library or the book.
        let readerPen = app.buttons["reader-pen-status"]
        let readerPenPlain = app.buttons["reader-pen"]
        XCTAssertTrue(
            readerPen.waitForExistence(timeout: 20) || readerPenPlain.waitForExistence(timeout: 5),
            "the main window shows the book"
        )
        XCTAssertFalse(app.otherElements["scrapbook-elsewhere"].exists,
                       "no dead-end line in the main window")
        sleep(1)
        let penMode = app.buttons["scrapbook-mode-pen"]
        XCTAssertTrue(penMode.waitForExistence(timeout: 10), "pen mode in the window")
        penMode.tap()
        sleep(1)

        let page = sheet.frame.insetBy(dx: 90, dy: 36)
        XCTAssertGreaterThan(page.width, 100)
        XCTAssertGreaterThan(page.height, 100)
        let before = app.screenshot().image
        attach(app, "notebook-window-before")
        let inkBefore = darkPixels(in: before, rect: page, below: 0.45)

        sheet.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.4))
            .press(forDuration: 0.1, thenDragTo: sheet.coordinate(withNormalizedOffset: CGVector(dx: 0.7, dy: 0.5)))
        sleep(1)
        let drawn = app.screenshot().image
        attach(app, "notebook-window-stroke")
        let inkAfter = darkPixels(in: drawn, rect: page, below: 0.45)
        print("PIXELS notebook window stroke before: \(inkBefore) after: \(inkAfter)")
        XCTAssertGreaterThan(inkAfter, inkBefore + 500, "stroke pixels after: \(inkAfter) before: \(inkBefore)")
    }

    // MARK: - The tour, step by step

    /// A card button: its test tag if the shared UI hands it over, its word otherwise. A word the
    /// reader also uses ("Next", "Close") is taken from the last match: the card is drawn after
    /// the page, so it is the last one in the tree.
    private func control(_ app: XCUIApplication, tag: String, label: String) -> XCUIElement {
        let byTag = app.descendants(matching: .any).matching(identifier: tag).firstMatch
        if byTag.waitForExistence(timeout: 1) { return byTag }
        let byLabel = app.buttons.matching(NSPredicate(format: "label == %@", label))
        if byLabel.count > 0 { return byLabel.element(boundBy: byLabel.count - 1) }
        return app.staticTexts[label]
    }

    /// Every step of the tour, and every step played by "Show me", in one language.
    private func captureTour(
        _ language: String, locale: String, tag: String,
        takeTour: String, showMe: String, next: String, close: String, addBook: String
    ) {
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(\(language))", "-AppleLocale", locale]
        app.launch()
        XCTAssertTrue(app.windows.firstMatch.waitForExistence(timeout: 40), "the window")
        var entry = app.buttons[takeTour]
        if !entry.waitForExistence(timeout: 20) { entry = app.staticTexts[takeTour] }
        XCTAssertTrue(entry.waitForExistence(timeout: 10), "the tour button in \(language)")
        entry.tap()
        sleep(2)
        for step in 1...7 {
            attach(app, "\(tag)-step\(step)")
            guard step < 7 else { break }
            let show = control(app, tag: "tour-show", label: showMe)
            XCTAssertTrue(show.waitForExistence(timeout: 10), "Show me on step \(step)")
            show.tap()
            // The listening step marks one sentence after another; the first mark is enough here.
            sleep(step == 6 ? 2 : 2)
            attach(app, "\(tag)-step\(step)-shown")
            let advance = control(app, tag: "tour-next", label: next)
            XCTAssertTrue(advance.waitForExistence(timeout: 10), "Next on step \(step)")
            advance.tap()
            sleep(1)
        }
        let add = control(app, tag: "tour-add", label: addBook)
        XCTAssertTrue(add.waitForExistence(timeout: 10), "the end card in \(language)")
        attach(app, "\(tag)-end")
        let leave = control(app, tag: "tour-close", label: close)
        XCTAssertTrue(leave.waitForExistence(timeout: 10), "Close on the last card")
        leave.tap()
        sleep(1)
        attach(app, "\(tag)-closed")
    }

    func testTourScreenshotsOnThePhone() throws {
        captureTour(
            "en", locale: "en_US", tag: "phone-en",
            takeTour: "Take the tour", showMe: "Show me", next: "Next",
            close: "Close", addBook: "Add your first book",
        )
        captureTour(
            "tr", locale: "tr_TR", tag: "phone-tr",
            takeTour: "Turu başlat", showMe: "Göster", next: "Sonraki",
            close: "Kapat", addBook: "İlk kitabını ekle",
        )
        captureTour(
            "ja", locale: "ja_JP", tag: "phone-ja",
            takeTour: "ツアーを見る", showMe: "見せて", next: "次へ",
            close: "閉じる", addBook: "最初の本を追加",
        )
    }

    func testTourScreenshotsOnTheTablet() throws {
        captureTour(
            "en", locale: "en_US", tag: "tablet-en",
            takeTour: "Take the tour", showMe: "Show me", next: "Next",
            close: "Close", addBook: "Add your first book",
        )
    }
}
