import XCTest
@testable import TandemForActual

final class IosNotificationPermissionTests: XCTestCase {
    func testUndeterminedPermissionRequestsAuthorization() {
        var prompt = IosNotificationPermissionPrompt()
        XCTAssertEqual(prompt.action(for: .notDetermined), .requestAuthorization)
    }

    func testDeniedPermissionOpensSettingsOnlyOnceUntilAccessIsGranted() {
        var prompt = IosNotificationPermissionPrompt()
        XCTAssertEqual(prompt.action(for: .denied), .openSettings)
        XCTAssertEqual(prompt.action(for: .denied), .none)
        var nextLaunchPrompt = IosNotificationPermissionPrompt(
            openedSettingsAfterDenial: prompt.openedSettingsAfterDenial
        )
        XCTAssertEqual(nextLaunchPrompt.action(for: .denied), .none)
        XCTAssertEqual(prompt.action(for: .authorized), .none)
        XCTAssertEqual(prompt.action(for: .denied), .openSettings)
    }

    func testAlertsPostedWhileTandemIsOpenAreShown() {
        let shown = { (category: String, identifier: String) in
            TandemAutomationNotifications.presentation(category: category, identifier: identifier)
        }
        XCTAssertEqual(shown("", "tandem-upcoming_bills"), [.banner, .list])
        XCTAssertEqual(shown("", "tandem-bank_sync_failure"), [.banner, .list])
        XCTAssertEqual(shown("", "tandem-large_transaction"), [.banner, .list])
        XCTAssertEqual(shown("", "tandem-overspending"), [.banner, .list])
        XCTAssertEqual(shown("tandem-uncategorized", "tandem-uncategorized"), [.banner, .list])
        XCTAssertEqual(shown(TandemAutomationNotifications.category, "added"), [.banner, .list])
        XCTAssertEqual(shown("", "tandem-conflicts"), [])
    }

    func testGrantedPermissionsDoNotRepeatTheRequest() {
        var prompt = IosNotificationPermissionPrompt()
        XCTAssertEqual(prompt.action(for: .authorized), .none)
        XCTAssertEqual(prompt.action(for: .provisional), .none)
        XCTAssertEqual(prompt.action(for: .ephemeral), .none)
    }
}
