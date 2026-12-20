import XCTest

@MainActor
final class FumihaUITests: XCTestCase {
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
        let pen = app.buttons["reader-pen"]
        XCTAssertTrue(pen.waitForExistence(timeout: 15))
        point(0.13, 0.201).press(forDuration: 0.9)
        shot("word")
        point(0.216, 0.229).press(forDuration: 0.2, thenDragTo: point(0.489, 0.229))
        shot("extended")
        point(0.45, 0.44).tap()
        pen.tap()
        shot("pen")
        point(0.2, 0.45).press(forDuration: 0.12, thenDragTo: point(0.75, 0.54))
        shot("stroke")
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
}
