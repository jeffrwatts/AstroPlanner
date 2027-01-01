import XCTest

/// Journeys through the real app, network included, matching Android's AppJourneysTest
/// (docs/testing.md). The app is launched with `-uiTestSite`, so it observes from a fixed site;
/// each test puts the previous site back when it ends. Nothing here calls the lookup service.
final class AppJourneysUITests: XCTestCase {
    private let testSite = "Journey test site"
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-uiTestSite"]
        app.launch()
    }

    override func tearDownWithError() throws {
        // Relaunch to put back the site selected before, and wait until it is.
        app.terminate()
        let restore = XCUIApplication()
        restore.launchArguments = ["-uiTestRestore"]
        restore.launch()
        _ = restore.buttons["Next night"].waitForExistence(timeout: 60)
        _ = restore.buttons["Change observing site: \(testSite)"].waitForNonExistence(timeout: 10)
        restore.terminate()
    }

    func testSkyShowsTheNightAtTheChosenSite() {
        // The date header, with its arrows to other nights, appears once the catalog is loaded,
        // with the site on its first line.
        XCTAssertTrue(app.buttons["Next night"].waitForExistence(timeout: 60))
        XCTAssertTrue(app.buttons["Change observing site: \(testSite)"].waitForExistence(timeout: 10))
    }

    func testTheSiteLineOpensTheSiteSheet() {
        XCTAssertTrue(app.buttons["Next night"].waitForExistence(timeout: 60))
        app.buttons["Change observing site: \(testSite)"].tap()
        XCTAssertTrue(app.navigationBars["Observing site"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["Add or edit sites"].waitForExistence(timeout: 10))
    }

    func testSearchingSkyOpensAnObjectsDetails() {
        XCTAssertTrue(app.buttons["Next night"].waitForExistence(timeout: 60))
        app.buttons["Search"].tap()
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.typeText("Andromeda")
        let row = app.staticTexts["Andromeda Galaxy"]
        XCTAssertTrue(row.waitForExistence(timeout: 10))
        row.tap()
        // Object Details: its Field of view button, and the night's dark hours at the test site.
        XCTAssertTrue(app.buttons["Field of view"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label BEGINSWITH 'Dark '")).firstMatch.waitForExistence(timeout: 10))
    }

    func testPhotometrySearchFindsAVariableStar() {
        app.tabBars.buttons["Photometry"].tap()
        openAddScreen(emptyTabButton: "Find a variable star", choice: "Variable star")
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.typeText("MP UMa")
        // The first launch downloads the index (about 0.7 MB) before it can search.
        XCTAssertTrue(app.staticTexts["MP UMa"].waitForExistence(timeout: 120))
    }

    func testPhotometryAddOffersCampaigns() {
        app.tabBars.buttons["Photometry"].tap()
        openAddScreen(emptyTabButton: "AAVSO campaigns", choice: "AAVSO campaign")
        XCTAssertTrue(app.navigationBars["AAVSO campaigns"].waitForExistence(timeout: 10))
    }

    /// One of the ways to add: the empty tab's own button, or the + menu's choice once targets are added.
    private func openAddScreen(emptyTabButton: String, choice: String) {
        let onEmptyTab = app.buttons[emptyTabButton].firstMatch
        let add = app.buttons["Add target"].firstMatch
        let deadline = Date().addingTimeInterval(10)
        while !onEmptyTab.exists && !add.exists && Date() < deadline { _ = onEmptyTab.waitForExistence(timeout: 1) }
        if onEmptyTab.exists {
            onEmptyTab.tap()
        } else {
            XCTAssertTrue(add.exists)
            add.tap()
            let item = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", choice)).firstMatch
            XCTAssertTrue(item.waitForExistence(timeout: 5))
            item.tap()
        }
    }

    func testFeedbackIsTypedAndSent() {
        app.tabBars.buttons["Tools"].tap()
        let feedback = app.buttons["Send feedback"]
        XCTAssertTrue(feedback.waitForExistence(timeout: 10))
        for _ in 0..<5 where !feedback.isHittable { app.swipeUp() }
        feedback.tap()
        let editor = app.textViews.firstMatch
        XCTAssertTrue(editor.waitForExistence(timeout: 10))
        editor.tap()
        editor.typeText("A test from the UI tests.")
        app.buttons["Send"].tap()
        // Debug builds have no crash-reporting DSN, so nothing leaves the phone.
        XCTAssertTrue(app.staticTexts["Development builds don't send feedback."].waitForExistence(timeout: 10))
        app.buttons["Done"].tap()
        XCTAssertTrue(app.buttons["Send feedback"].waitForExistence(timeout: 10))
    }

    func testBackupOpensTheSystemSaveSheet() {
        app.tabBars.buttons["Tools"].tap()
        let backup = app.buttons["Back up and restore"]
        XCTAssertTrue(backup.waitForExistence(timeout: 10))
        for _ in 0..<5 where !backup.isHittable { app.swipeUp() }
        backup.tap()
        let save = app.buttons["Save a backup"]
        XCTAssertTrue(save.waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["Restore from a backup"].exists)
        save.tap()
        // The system's export sheet, with the suggested name; closing it leaves the screen as it was.
        // Newer iOS gives it a Cancel button. iOS 18 has none: its toolbar is Browse, More and Move,
        // and a "Cancel" element there is not a button and shares More's frame. So the sheet counts
        // as shown by either, and an iOS 18 sheet is swiped down from its navigation bar.
        let cancel = app.buttons["Cancel"]
        let move = app.buttons["Move"]
        let sheetShown = XCTNSPredicateExpectation(predicate: NSPredicate { _, _ in cancel.exists || move.exists }, object: nil)
        XCTAssertEqual(XCTWaiter.wait(for: [sheetShown], timeout: 15), .completed, "the system's export sheet didn't open")
        if cancel.exists {
            cancel.tap()
        } else {
            app.navigationBars["FullDocumentManagerViewControllerNavigationBar"].swipeDown(velocity: .fast)
        }
        // Hittable, not only present: the screen stays in the tree behind an open sheet.
        let closed = XCTNSPredicateExpectation(predicate: NSPredicate { _, _ in save.isHittable }, object: nil)
        XCTAssertEqual(XCTWaiter.wait(for: [closed], timeout: 10), .completed, "the export sheet didn't close")
    }

    func testAddSiteOpensTheMapAndCancels() {
        app.tabBars.buttons["Tools"].tap()
        let sites = app.buttons["Sites"].firstMatch
        XCTAssertTrue(sites.waitForExistence(timeout: 10))
        sites.tap()
        let addSite = app.buttons["Add site"]
        XCTAssertTrue(addSite.waitForExistence(timeout: 10))
        for _ in 0..<5 where !addSite.isHittable { app.swipeUp() }
        addSite.tap()
        XCTAssertTrue(app.textFields["Search for a place"].waitForExistence(timeout: 10))
        app.buttons["Cancel"].tap()
        XCTAssertTrue(addSite.waitForExistence(timeout: 10))
    }
}
