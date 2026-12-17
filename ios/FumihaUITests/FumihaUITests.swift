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
}
