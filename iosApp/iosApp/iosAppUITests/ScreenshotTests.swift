import XCTest

final class ScreenshotTests: XCTestCase {
    private func capture(_ app: XCUIApplication, _ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.lifetime = .keepAlways
        attachment.name = name
        add(attachment)
    }

    private func tapNormalized(_ app: XCUIApplication, _ x: CGFloat, _ y: CGFloat) {
        let coordinate = app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
        coordinate.tap()
    }

    func testCaptureFlow() {
        let app = XCUIApplication()
        app.launch()
        sleep(10)
        capture(app, "01-home")

        // "BEGIN THIS WEEK" button.
        tapNormalized(app, 0.5, 0.403)
        sleep(2)
        capture(app, "02-play")

        // Answer option "d" (the correct answer for Q1 of this pack).
        tapNormalized(app, 0.5, 0.504)
        sleep(1)

        // CONFIRM button.
        tapNormalized(app, 0.5, 0.594)
        sleep(2)
        capture(app, "03-reveal")
    }
}
