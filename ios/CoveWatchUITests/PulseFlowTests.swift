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

    @MainActor func testOneActionAndMenu() throws {
        let app = launch()
        let menu = app.buttons["Menu"]
        let start = app.buttons["Start wrist only"]
        XCTAssertTrue(menu.waitForExistence(timeout: 7))
        XCTAssertEqual(app.buttons.count, 2)
        XCTAssertFalse(app.buttons["Check in"].exists)
        XCTAssertFalse(app.buttons["Pulse check"].exists)
        guard start.exists else {
            XCTAssertTrue(app.buttons["Start both"].exists)
            menu.tap()
            app.buttons["Wrist only"].tap()
            XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 4))
            app.buttons["End"].tap()
            return
        }
        let initial = start.frame
        start.tap()
        let stop = app.buttons["End"]
        XCTAssertTrue(stop.waitForExistence(timeout: 4))
        XCTAssertEqual(initial.midX, stop.frame.midX, accuracy: 1)
        XCTAssertEqual(initial.midY, stop.frame.midY, accuracy: 1)
        XCTAssertEqual(app.buttons.count, 2)
        XCTAssertTrue(app.staticTexts["Notice each tap"].exists)
        stop.tap()
        XCTAssertTrue(start.waitForExistence(timeout: 4))
    }

    @MainActor func testMenuPauseResumeAndNext() {
        let app = launch()
        let menu = app.buttons["Menu"]
        XCTAssertTrue(menu.waitForExistence(timeout: 7))
        if app.buttons["Start wrist only"].exists {
            app.buttons["Start wrist only"].tap()
        } else {
            menu.tap()
            app.buttons["Wrist only"].tap()
        }
        XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 4))
        menu.tap()
        app.buttons["Pause"].tap()
        XCTAssertTrue(app.buttons["End"].exists)
        app.buttons["Resume"].tap()
        menu.tap()
        app.buttons["Next"].tap()
        XCTAssertTrue(app.staticTexts["Feel your hands"].waitForExistence(timeout: 3))
        app.buttons["End"].tap()
        XCTAssertTrue(menu.waitForExistence(timeout: 3))
        menu.tap()
        app.buttons["Pulse check"].tap()
        XCTAssertTrue(app.staticTexts["Simulated readings"].waitForExistence(timeout: 4))
    }

    @MainActor func testAskFirstWaitsForAChoice() {
        let app = launch("ask")
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 15))
        XCTAssertFalse(app.buttons["End"].exists)
        app.buttons["Unsure"].tap()
        XCTAssertTrue(app.buttons["Start taps"].waitForExistence(timeout: 3))
        XCTAssertFalse(app.buttons["End"].exists)
        app.buttons["Not now"].tap()
        XCTAssertTrue(app.buttons["Menu"].waitForExistence(timeout: 3))
    }

    @MainActor func testCancelDuringCountdownDoesNotPlayLater() {
        let app = launch("auto")
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 15))
        app.buttons["Cancel"].tap()
        XCTAssertTrue(app.buttons["Menu"].waitForExistence(timeout: 3))
        XCTAssertFalse(app.buttons["End"].waitForExistence(timeout: 6))
    }

    @MainActor func testAutomaticStartsWristSessionAndEndWins() {
        let app = launch("auto")
        XCTAssertTrue(app.staticTexts["Simulated readings"].waitForExistence(timeout: 6))
        XCTAssertTrue(app.staticTexts["Pulse changed"].waitForExistence(timeout: 12))
        XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 9))
        XCTAssertTrue(app.staticTexts["Notice each tap"].exists)
        app.buttons["End"].tap()
        XCTAssertTrue(app.buttons["Menu"].waitForExistence(timeout: 4))
        XCTAssertFalse(app.buttons["End"].exists)
    }

    @MainActor func testManualCheckInStillOffersWristOnly() {
        let app = launch()
        XCTAssertTrue(app.buttons["Menu"].waitForExistence(timeout: 6))
        app.buttons["Menu"].tap()
        app.buttons["Check in"].tap()
        app.buttons["Yes"].tap()
        let start = app.buttons["Start taps"]
        XCTAssertTrue(start.waitForExistence(timeout: 3))
        let enabled = XCTNSPredicateExpectation(predicate: NSPredicate(format: "enabled == true"), object: start)
        wait(for: [enabled], timeout: 3)
        start.tap()
        XCTAssertTrue(app.buttons["End"].waitForExistence(timeout: 3))
        app.buttons["End"].tap()
        XCTAssertTrue(app.buttons["Menu"].waitForExistence(timeout: 4))
    }
}
#endif
