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

    func testGrantedPermissionsDoNotRepeatTheRequest() {
        var prompt = IosNotificationPermissionPrompt()
        XCTAssertEqual(prompt.action(for: .authorized), .none)
        XCTAssertEqual(prompt.action(for: .provisional), .none)
        XCTAssertEqual(prompt.action(for: .ephemeral), .none)
    }
}
