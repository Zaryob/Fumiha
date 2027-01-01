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
        let statusPen = app.buttons["reader-pen"]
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
            app.buttons["reader-pen"].waitForExistence(timeout: 30)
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
            app.buttons["reader-pen"].waitForExistence(timeout: 45) || app.buttons["reader-pen"].waitForExistence(timeout: 5),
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
        // The round pen button is the pen's one way in on every screen.
        let pen = app.buttons["reader-pen"]
        let statusPen = app.buttons["reader-pen"]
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
        XCTAssertTrue(app.buttons["reader-pen"].waitForExistence(timeout: 30))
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
        // The round pen button is the pen's one way in, on a notebook as on a book.
        let penMode = app.buttons["reader-pen"]
        XCTAssertTrue(penMode.waitForExistence(timeout: 10), "pen button")
        // The pen button and its bar stand at the page's edge, so the counted area starts inside them.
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
        let readerPen = app.buttons["reader-pen"]
        let readerPenPlain = app.buttons["reader-pen"]
        XCTAssertTrue(
            readerPen.waitForExistence(timeout: 20) || readerPenPlain.waitForExistence(timeout: 5),
            "the main window shows the book"
        )
        XCTAssertFalse(app.otherElements["scrapbook-elsewhere"].exists,
                       "no dead-end line in the main window")
        sleep(1)
        let penMode = app.buttons["reader-pen"]
        XCTAssertTrue(penMode.waitForExistence(timeout: 10), "pen button in the window")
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

    func testCroppedPagePositionDuringTurn() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .phone, "Phone quick bar")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", "-croppedTurns", "-quickCrop", "-AppleLanguages", "(en)"]
        app.launch()
        let status = app.buttons["reader-page-indicator"]
        XCTAssertTrue(status.waitForExistence(timeout: 20))
        sleep(2)
        // The fixture has a solid heading and full text rows with no marks in the margins.
        // Measure the block in screen points, ignoring the status and shortcut bars.
        func midpoint(_ shot: XCUIScreenshot) throws -> CGFloat {
            let cg = try XCTUnwrap(shot.image.cgImage)
            let width = Int(app.frame.width), height = Int(app.frame.height)
            var pixels = [UInt8](repeating: 255, count: width * height)
            let context = try XCTUnwrap(CGContext(data: &pixels, width: width, height: height,
                bitsPerComponent: 8, bytesPerRow: width, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0))
            context.draw(cg, in: app.frame)
            let rows = (Int(height * 8 / 100)..<Int(height * 82 / 100)).filter { y in
                pixels[(y * width)..<(y * width + width * 9 / 10)].filter { $0 < 145 }.count > 12
            }
            return CGFloat(try XCTUnwrap(rows.first) + XCTUnwrap(rows.last)) / 2
        }
        let center = try midpoint(app.screenshot())
        XCTAssertEqual(center, app.frame.height * 0.45, accuracy: 14)
        var current = 1
        for page in [2, 3, 4, 5, 4, 3] {
            let forward = page > current
            current = page
            app.coordinate(withNormalizedOffset: CGVector(dx: forward ? 0.88 : 0.12, dy: 0.5)).tap()
            let early = app.screenshot()
            usleep(750_000)
            XCTAssertEqual(status.label, "\(page) / 8")
            let settled = app.screenshot()
            for (stage, frame) in [("early", early), ("settled", settled)] {
                XCTAssertEqual(try midpoint(frame), center, accuracy: 6, "\(stage) on page \(page)")
                let a = XCTAttachment(screenshot: frame)
                a.name = "\(stage)-\(page)-\(forward)"
                a.lifetime = .keepAlways
                add(a)
            }
        }
    }

    func testBottomPenPresets() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .phone, "Phone bottom toolbar")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", "-croppedTurns", "-bottomPen", "-AppleLanguages", "(tr)", "-AppleLocale", "tr_TR"]
        app.launch()
        XCTAssertTrue(app.buttons["reader-page-indicator"].waitForExistence(timeout: 20))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        let entry = app.buttons["reader-menu-pen"]
        XCTAssertTrue(entry.waitForExistence(timeout: 4))
        entry.tap()
        let first = app.buttons["phone-pen-pen"]
        XCTAssertTrue(first.waitForExistence(timeout: 4))
        first.tap()
        let left = app.buttons["pen-tip-calligraphyLeft"]
        XCTAssertTrue(left.waitForExistence(timeout: 4))
        left.tap()
        XCTAssertTrue(left.isSelected)
        XCTAssertGreaterThan(first.frame.minY, app.frame.height * 0.75)
        for n in 3...4 {
            app.buttons["phone-preset-add"].tap()
            XCTAssertTrue(app.buttons["phone-preset-\(n)"].isSelected)
        }
        XCTAssertFalse(app.buttons["phone-preset-add"].exists)
        app.buttons["phone-preset-0"].tap()
        XCTAssertTrue(left.isSelected)
        sleep(1)
        let a = XCTAttachment(screenshot: app.screenshot())
        a.name = "bottom"
        a.lifetime = .keepAlways
        add(a)
    }

    func testCroppedTurnsAndPenShortcuts() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .phone, "Phone side toolbar")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", "-croppedTurns", "-AppleLanguages", "(en)"]
        app.launch()
        let status = app.buttons["reader-page-indicator"]
        XCTAssertTrue(status.waitForExistence(timeout: 20))
        func shot(_ name: String) {
            let a = XCTAttachment(screenshot: app.screenshot())
            a.name = name
            a.lifetime = .keepAlways
            add(a)
        }
        sleep(2)
        XCTAssertEqual(status.label, "1 / 8")
        shot("first")
        for n in 2...6 {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.88, dy: 0.5)).tap()
            usleep(530_000)
            XCTAssertEqual(status.label, "\(n) / 8")
            shot("page-\(n)")
        }
        // Consecutive taps leave less time than the idle snapshot delay.
        for x in [0.88, 0.88, 0.12, 0.12] {
            app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: 0.5)).tap()
            usleep(180_000)
        }
        sleep(1)
        XCTAssertEqual(status.label, "6 / 8")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        sleep(1)
        app.buttons["reader-menu-pen"].tap()
        sleep(1)
        shot("pen")
        func button(_ id: String) -> XCUIElement { app.buttons[id].firstMatch }
        let first = button("phone-pen-pen")
        let second = button("phone-pen-marker")
        XCTAssertTrue(first.waitForExistence(timeout: 4))
        first.tap()
        let brush = button("pen-tip-brush")
        XCTAssertTrue(brush.waitForExistence(timeout: 3))
        func checkTip(_ tip: String, slot: Int) {
            let tips = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH %@", "pen-tip-"))
            XCTAssertEqual(tips.count, 8)
            XCTAssertEqual(tips.matching(NSPredicate(format: "selected == true")).count, 1)
            XCTAssertTrue(button("pen-tip-\(tip)").isSelected)
            XCTAssertTrue(button("phone-preset-\(slot)").isSelected)
            // Accessibility state can lead the rendered frame during the selection transition.
            usleep(360_000)
        }
        checkTip("pen", slot: 0)
        shot("settings")
        button("pen-tip-calligraphyLeft").tap()
        checkTip("calligraphyLeft", slot: 0)
        shot("calligraphy")
        button("phone-preset-1").tap()
        checkTip("marker", slot: 1)
        shot("marker")
        button("phone-preset-0").tap()
        checkTip("calligraphyLeft", slot: 0)
        brush.tap()
        XCTAssertTrue(first.label.contains("Brush"))
        checkTip("brush", slot: 0)
        second.tap()
        button("pen-tip-pencil").tap()
        checkTip("pencil", slot: 1)
        shot("pencil")
        XCTAssertTrue(second.label.contains("Pencil"))
        // Tapping the first shortcut while settings are open switches settings to slot 0; a second tap closes settings.
        first.tap()
        checkTip("brush", slot: 0)
        first.tap()
        sleep(1)
        XCTAssertTrue(first.isSelected)
        shot("brush")
        func draw(_ y: CGFloat) {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.38, dy: y)).press(forDuration: 0.15,
                thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.79, dy: y + 0.09)))
        }
        draw(0.28)
        second.tap()
        XCTAssertTrue(second.isSelected)
        draw(0.44)
        XCTAssertTrue(button("phone-pen-undo").isEnabled)
        shot("strokes")
        let tools = button("phone-pen-tools")
        tools.tap()
        shot("tools")
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Trapezoid")).firstMatch.tap()
        let colour = button("phone-tool-colour")
        XCTAssertTrue(colour.waitForExistence(timeout: 3))
        sleep(1)
        XCTAssertLessThan(colour.frame.maxX, app.frame.width * 0.4)
        draw(0.59)
        shot("shape")
        let area = CGRect(x: app.frame.width * 0.48, y: app.frame.height * 0.61,
                          width: app.frame.width * 0.20, height: app.frame.height * 0.05)
        let empty = darkPixels(in: app.screenshot().image, rect: area, below: 0.94)
        tools.tap()
        button("phone-tool-fill").tap()
        sleep(1)
        XCTAssertLessThan(colour.frame.maxX, app.frame.width * 0.4)
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.58, dy: 0.635)).tap()
        usleep(350_000)
        XCTAssertGreaterThan(darkPixels(in: app.screenshot().image, rect: area, below: 0.94), empty)
        shot("fill")
        first.tap()
        XCTAssertTrue(first.isSelected)
        XCTAssertTrue(first.label.contains("Brush"))
        XCTAssertTrue(second.label.contains("Pencil"))
        XCTAssertFalse(colour.exists)
        shot("return")
    }

    private func screenshots(at delays: [TimeInterval], during gesture: () -> Void) -> [XCUIScreenshot] {
        var frames: [XCUIScreenshot] = []
        for delay in delays {
            DispatchQueue.main.asyncAfter(deadline: .now() + delay) {
                frames.append(XCUIScreen.main.screenshot())
            }
        }
        gesture()
        XCTAssertEqual(frames.count, delays.count)
        return frames
    }

    func testCroppedPdfStaysUnderFingerUntilRelease() throws {
        try checkHeldPdfPage("-croppedTurns")
    }

    func testPlainPdfStaysUnderFingerUntilRelease() throws {
        try checkHeldPdfPage("-plainTurns")
    }

    func testWidthFittedPdfCurlsHorizontallyAndScrollsVertically() throws {
        try checkHeldPdfPage("-widthTurns")
    }

    private func checkHeldPdfPage(_ layout: String) throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .phone, "Phone reader")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", layout, "-quickCrop", "-AppleLanguages", "(en)"]
        app.launch()
        let status = app.buttons["reader-page-indicator"]
        XCTAssertTrue(status.waitForExistence(timeout: 20))
        sleep(1)
        let frame = app.frame
        let counter = status.frame
        func pixels(_ shot: XCUIScreenshot, _ area: CGRect) throws -> [UInt8] {
            let cg = try XCTUnwrap(shot.image.cgImage)
            let scale = CGFloat(cg.width) / frame.width
            let crop = try XCTUnwrap(cg.cropping(to: area.applying(.init(scaleX: scale, y: scale))))
            let w = Int(area.width), h = Int(area.height)
            var gray = [UInt8](repeating: 255, count: w * h)
            let context = try XCTUnwrap(CGContext(data: &gray, width: w, height: h, bitsPerComponent: 8,
                bytesPerRow: w, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0))
            context.draw(crop, in: CGRect(x: 0, y: 0, width: w, height: h))
            return gray
        }
        func held(from: CGFloat, to: CGFloat, page: Int, bandY: CGFloat = 0.10) throws -> CGFloat {
            let before = try pixels(app.screenshot(), counter)
            let start = app.coordinate(withNormalizedOffset: .init(dx: from, dy: 0.45))
            let end = app.coordinate(withNormalizedOffset: .init(dx: to, dy: 0.45))
            // XCTest interpolates the touch through the hold. Sample twice, farther apart than
            // an automatic turn, and check that the fold tracks the direction of the gesture.
            let frames = screenshots(at: [0.70, 1.25]) {
                start.press(forDuration: 0, thenDragTo: end, withVelocity: .fast, thenHoldForDuration: 1.5)
            }
            var folds: [CGFloat] = []
            for shot in frames {
                let attachment = XCTAttachment(screenshot: shot)
                attachment.lifetime = .keepAlways
                add(attachment)
                // A blank margin band where only the fold shadow darkens the sheet.
                let band = CGRect(x: 0, y: frame.height * bandY, width: frame.width, height: 5)
                let gray = try pixels(shot, band)
                let dark = try XCTUnwrap(gray.min())
                XCTAssertLessThan(dark, 222, "The page must still be folded while held")
                let x = try XCTUnwrap(gray.firstIndex(of: dark)) % Int(frame.width)
                folds.append(CGFloat(x) / frame.width)
                let during = try pixels(shot, counter)
                XCTAssertTrue(before == during, "The book must stay on the original page until release")
            }
            let first = try XCTUnwrap(folds.first), last = try XCTUnwrap(folds.last)
            XCTAssertGreaterThan((last - first) * (to > from ? 1 : -1), 0.06)
            usleep(500_000)
            XCTAssertEqual(status.label, "\(page) / 8")
            return last
        }
        let short = try held(from: 0.85, to: 0.58, page: 1)
        let long = try held(from: 0.85, to: 0.25, page: 2)
        XCTAssertGreaterThan(short - long, 0.18, "The fold must follow the distance dragged")
        _ = try held(from: 0.15, to: 0.75, page: 1)
        if layout == "-widthTurns" {
            // The bottom lines of this tall sheet move up out of the band while the finger is still down.
            let band = CGRect(x: 20, y: frame.height * 0.40, width: frame.width - 40, height: 60)
            let before = try pixels(app.screenshot(), band).filter { $0 < 150 }.count
            XCTAssertGreaterThan(before, 150)
            let midFrames = screenshots(at: [0.55]) {
                app.coordinate(withNormalizedOffset: .init(dx: 0.75, dy: 0.70)).press(
                    forDuration: 0,
                    thenDragTo: app.coordinate(withNormalizedOffset: .init(dx: 0.70, dy: 0.36)),
                    withVelocity: .fast,
                    thenHoldForDuration: 0.8
                )
            }
            let midShot = try XCTUnwrap(midFrames.first)
            let midAtt = XCTAttachment(screenshot: midShot)
            midAtt.name = "width-vertical-scroll-mid-drag"
            midAtt.lifetime = .keepAlways
            add(midAtt)
            XCTAssertLessThan(try pixels(midShot, band).filter { $0 < 150 }.count, before / 4,
                              "Vertical drag must scroll live while the finger is still held")
            usleep(400_000)
            XCTAssertEqual(status.label, "1 / 8")
            XCTAssertLessThan(try pixels(app.screenshot(), band).filter { $0 < 150 }.count, before / 4)
            _ = try held(from: 0.85, to: 0.25, page: 2, bandY: 0.72)
        }
    }

    func testCroppedPdfDragFollowsFingerAndFallsBack() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .phone, "Phone reader")
        let app = XCUIApplication()
        app.launchArguments = ["-readerUITest", "-croppedTurns", "-quickCrop", "-AppleLanguages", "(en)"]
        app.launch()
        let status = app.buttons["reader-page-indicator"]
        XCTAssertTrue(status.waitForExistence(timeout: 20))
        sleep(2)
        func shot(_ name: String) {
            let a = XCTAttachment(screenshot: app.screenshot())
            a.name = name
            a.lifetime = .keepAlways
            add(a)
        }
        XCTAssertEqual(status.label, "1 / 8")

        // 0. Cropped PAGE 1 must have no horizontal gray hairline below the text block.
        let initialShot = app.screenshot()
        shot("pdf-initial-page1")
        do {
            let cg = try XCTUnwrap(initialShot.image.cgImage)
            let w = Int(app.frame.width), h = Int(app.frame.height)
            var gray = [UInt8](repeating: 255, count: w * h)
            let ctx = try XCTUnwrap(CGContext(data: &gray, width: w, height: h,
                bitsPerComponent: 8, bytesPerRow: w, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0))
            ctx.draw(cg, in: CGRect(x: 0, y: 0, width: w, height: h))
            let xStart = w / 10, xEnd = w * 9 / 10
            let spanWidth = xEnd - xStart
            let textRows = (Int(h * 10 / 100)..<Int(h * 80 / 100)).filter { y in
                gray[(y * w + xStart)..<(y * w + xEnd)].filter { $0 < 100 }.count > 10
            }
            let lastTextRow = try XCTUnwrap(textRows.last, "Expected text rows on cropped PAGE 1")
            for y in (lastTextRow + 2)..<Int(h * 80 / 100) {
                let rowDark = gray[(y * w + xStart)..<(y * w + xEnd)].filter { $0 < 245 }.count
                XCTAssertLessThan(Double(rowDark) / Double(spanWidth), 0.6,
                                  "Unexpected horizontal gray hairline at y=\(y)pt on cropped PAGE 1 (lastTextRow=\(lastTextRow))")
            }
        }

        // 1. Short drag (< 40%): falls back to 1 / 8 and does not pollute Back trail.
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.50))
        let shortEnd = app.coordinate(withNormalizedOffset: CGVector(dx: 0.58, dy: 0.50))
        start.press(forDuration: 0.05, thenDragTo: shortEnd, withVelocity: .slow, thenHoldForDuration: 0.4)
        usleep(450_000)
        XCTAssertEqual(status.label, "1 / 8")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.50, dy: 0.50)).tap()
        sleep(1)
        XCTAssertFalse(app.buttons["reader-trail-back"].exists, "Cancelled drag must not create a Back trail")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.50, dy: 0.25)).tap()
        sleep(1)

        // 2. Slow forward drag (> 55%): capture mid-curl while finger is down, then settle on 2 / 8.
        let longEnd = app.coordinate(withNormalizedOffset: CGVector(dx: 0.25, dy: 0.50))
        let midShot = screenshots(at: [0.6]) {
            start.press(forDuration: 0.05, thenDragTo: longEnd, withVelocity: .slow, thenHoldForDuration: 0.8)
        }.first
        if let midShot {
            let a = XCTAttachment(screenshot: midShot)
            a.name = "pdf-mid-drag-forward"
            a.lifetime = .keepAlways
            add(a)
        }
        usleep(450_000)
        XCTAssertEqual(status.label, "2 / 8")
        shot("pdf-after-forward")

        // 3. Immediate drag right after turn (< 350ms, before rest() completes).
        start.press(forDuration: 0.02, thenDragTo: longEnd, withVelocity: .slow, thenHoldForDuration: 0.6)
        usleep(450_000)
        XCTAssertEqual(status.label, "3 / 8")

        // 4. Zero-hold drag (duration 0.0, default velocity): must visibly curl while finger is still held!
        let beforeZeroHold = app.screenshot()
        let zeroHoldMidShot = screenshots(at: [0.6]) {
            start.press(forDuration: 0.0, thenDragTo: longEnd, withVelocity: .default, thenHoldForDuration: 0.7)
        }.first
        let unwrappedZeroMid = try XCTUnwrap(zeroHoldMidShot, "Expected mid-drag screenshot for zero-hold drag")
        let zeroAtt = XCTAttachment(screenshot: unwrappedZeroMid)
        zeroAtt.name = "pdf-mid-drag-zero-hold"
        zeroAtt.lifetime = .keepAlways
        add(zeroAtt)
        do {
            let cgBefore = try XCTUnwrap(beforeZeroHold.image.cgImage)
            let cgMid = try XCTUnwrap(unwrappedZeroMid.image.cgImage)
            let w = Int(app.frame.width), h = Int(app.frame.height)
            var p0 = [UInt8](repeating: 255, count: w * h)
            var p1 = [UInt8](repeating: 255, count: w * h)
            let space = CGColorSpaceCreateDeviceGray()
            let c0 = try XCTUnwrap(CGContext(data: &p0, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w, space: space, bitmapInfo: 0))
            let c1 = try XCTUnwrap(CGContext(data: &p1, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w, space: space, bitmapInfo: 0))
            c0.draw(cgBefore, in: CGRect(x: 0, y: 0, width: w, height: h))
            c1.draw(cgMid, in: CGRect(x: 0, y: 0, width: w, height: h))
            var changed = 0
            for y in Int(h * 15 / 100)..<Int(h * 75 / 100) {
                for x in Int(w * 20 / 100)..<Int(w * 80 / 100) {
                    if abs(Int(p0[y * w + x]) - Int(p1[y * w + x])) > 20 { changed += 1 }
                }
            }
            XCTAssertGreaterThan(changed, 1500, "Zero-hold drag must visibly curl the page while finger is still held (changed=\(changed))")
        }
        usleep(450_000)
        XCTAssertEqual(status.label, "4 / 8")
        shot("pdf-after-zero-hold")

        // 5. Backward drag (left -> right) curls back to 3 / 8.
        let backStart = app.coordinate(withNormalizedOffset: CGVector(dx: 0.18, dy: 0.50))
        let backEnd = app.coordinate(withNormalizedOffset: CGVector(dx: 0.78, dy: 0.50))
        let backMidShot = screenshots(at: [0.6]) {
            backStart.press(forDuration: 0.05, thenDragTo: backEnd, withVelocity: .slow, thenHoldForDuration: 0.8)
        }.first
        if let backMidShot {
            let a = XCTAttachment(screenshot: backMidShot)
            a.name = "pdf-mid-drag-back"
            a.lifetime = .keepAlways
            add(a)
        }
        usleep(450_000)
        XCTAssertEqual(status.label, "3 / 8")
        shot("pdf-after-back")
    }
}
