import XCTest
@testable import TandemForActual

final class IosNotificationPermissionTests: XCTestCase {
    func testUndeterminedPermissionRequestsAuthorization() {
        XCTAssertEqual(IosBudgetNotifications.permissionAction(for: .notDetermined), .requestAuthorization)
    }

    func testDeniedPermissionOpensSettings() {
        XCTAssertEqual(IosBudgetNotifications.permissionAction(for: .denied), .openSettings)
    }

    func testGrantedPermissionsDoNotRepeatTheRequest() {
        XCTAssertEqual(IosBudgetNotifications.permissionAction(for: .authorized), .none)
        XCTAssertEqual(IosBudgetNotifications.permissionAction(for: .provisional), .none)
        XCTAssertEqual(IosBudgetNotifications.permissionAction(for: .ephemeral), .none)
    }
}
