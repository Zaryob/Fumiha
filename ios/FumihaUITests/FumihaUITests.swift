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

    private func attach(_ app: XCUIApplication, _ name: String) {
        let shot = XCTAttachment(screenshot: app.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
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
}
