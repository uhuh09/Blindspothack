#if DEBUG && targetEnvironment(simulator)
import XCTest

/// Run on a disposable Watch simulator. The demo arguments never open HealthKit.
final class PulseFlowTests: XCTestCase {
    @MainActor private func launch(_ mode: String? = nil) -> XCUIApplication {
        continueAfterFailure = false
        let app = XCUIApplication()
        if let mode { app.launchArguments = ["-CovePulseDemo", mode] }
        app.launch()
        return app
    }

    @MainActor func testAskFirstWaitsForAChoice() {
        let app = launch("ask")
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 15))
        XCTAssertFalse(app.buttons["End"].exists)
        app.buttons["Unsure"].tap()
        XCTAssertTrue(app.buttons["Start taps"].waitForExistence(timeout: 3))
        XCTAssertFalse(app.buttons["End"].exists)
        app.buttons["Not now"].tap()
        XCTAssertTrue(app.buttons["Check in"].waitForExistence(timeout: 3))
    }

    @MainActor func testCancelDuringCountdownDoesNotPlayLater() {
        let app = launch("auto")
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 15))
        app.buttons["Cancel"].tap()
        XCTAssertTrue(app.buttons["Check in"].waitForExistence(timeout: 3))
        XCTAssertFalse(app.buttons["End"].waitForExistence(timeout: 6))
    }

    @MainActor func testAutomaticStartsWristSessionAndEndWins() {
        let app = launch("auto")
        XCTAssertTrue(app.staticTexts["Simulated readings"].waitForExistence(timeout: 6))
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 12))
        XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 9))
        XCTAssertTrue(app.staticTexts["Notice each tap"].exists)
        app.buttons["End"].tap()
        XCTAssertTrue(app.buttons["Check in"].waitForExistence(timeout: 4))
        XCTAssertFalse(app.buttons["End"].exists)
    }

    @MainActor func testManualCheckInStillOffersWristOnly() {
        let app = launch()
        XCTAssertTrue(app.buttons["Check in"].waitForExistence(timeout: 6))
        app.buttons["Check in"].tap()
        app.buttons["Yes"].tap()
        let start = app.buttons["Start taps"]
        XCTAssertTrue(start.waitForExistence(timeout: 3))
        let enabled = XCTNSPredicateExpectation(predicate: NSPredicate(format: "enabled == true"), object: start)
        wait(for: [enabled], timeout: 3)
        start.tap()
        XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 3))
        app.buttons["End"].tap()
        XCTAssertTrue(app.buttons["Check in"].waitForExistence(timeout: 4))
    }
}
#endif
