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
        _ = restore.navigationBars[testSite].waitForNonExistence(timeout: 10)
        restore.terminate()
    }

    func testTonightShowsTheNightAtTheChosenSite() {
        XCTAssertTrue(app.navigationBars[testSite].waitForExistence(timeout: 10))
        // The night header, with its arrows to other nights, appears once the catalog is loaded.
        XCTAssertTrue(app.buttons["Next night"].waitForExistence(timeout: 60))
    }

    func testSearchingTonightOpensAnObjectsDetails() {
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
        // The button on an empty tab, or the search icon once targets are added.
        let find = app.buttons["Find a variable star"].firstMatch
        XCTAssertTrue(find.waitForExistence(timeout: 10))
        find.tap()
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.typeText("MP UMa")
        // The first launch downloads the index (about 0.7 MB) before it can search.
        XCTAssertTrue(app.staticTexts["MP UMa"].waitForExistence(timeout: 120))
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
