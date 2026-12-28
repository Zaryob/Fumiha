import XCTest
@testable import Fumiha

final class BookLoadingTests: XCTestCase {
    private struct Broken: Error {}

    func testOnlyTheLastBookAskedForIsOpened() {
        var turns = OpeningTurns()
        let first = turns.ask()
        let second = turns.ask()
        XCTAssertFalse(turns.take(first))
        XCTAssertTrue(turns.isOpen)
        XCTAssertTrue(turns.take(second))
        XCTAssertFalse(turns.isOpen)
        XCTAssertFalse(turns.take(second))
    }

    func testABookGivenUpIsNotOpenedWhenItIsReady() {
        var turns = OpeningTurns()
        let given = turns.ask()
        turns.giveUp()
        XCTAssertFalse(turns.isOpen)
        XCTAssertFalse(turns.take(given))
        let next = turns.ask()
        XCTAssertFalse(turns.take(given))
        XCTAssertTrue(turns.take(next))
    }

    @MainActor
    func testABookReadInTimeIsThereAtOnce() {
        var waited = false
        var outcomes = 0
        BookLoading.start(patience: 10, read: { throw Broken() }, waiting: { waited = true }, finished: { outcome in
            if case .failure = outcome { outcomes += 1 }
        })
        XCTAssertFalse(waited)
        XCTAssertEqual(outcomes, 1)
    }

    @MainActor
    func testALargeBookLeavesTheScreenFreeAndComesOnce() async {
        let gate = DispatchSemaphore(value: 0)
        let came = expectation(description: "the book is read")
        came.assertForOverFulfill = true
        var waited = false
        BookLoading.start(patience: 0.01, read: { gate.wait(); throw Broken() }, waiting: { waited = true }, finished: { _ in
            XCTAssertTrue(Thread.isMainThread)
            came.fulfill()
        })
        XCTAssertTrue(waited)
        gate.signal()
        await fulfillment(of: [came], timeout: 10)
    }
}
