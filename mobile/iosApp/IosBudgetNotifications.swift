import Foundation
import UIKit
import UserNotifications

enum IosNotificationPermissionAction: Equatable {
    case requestAuthorization
    case openSettings
    case none
}

struct IosNotificationPermissionPrompt {
    private(set) var openedSettingsAfterDenial = false

    mutating func action(for status: UNAuthorizationStatus) -> IosNotificationPermissionAction {
        switch status {
        case .notDetermined:
            openedSettingsAfterDenial = false
            return .requestAuthorization
        case .denied:
            guard !openedSettingsAfterDenial else { return .none }
            openedSettingsAfterDenial = true
            return .openSettings
        case .authorized, .provisional, .ephemeral:
            openedSettingsAfterDenial = false
            return .none
        @unknown default:
            return .none
        }
    }
}

final class IosBudgetNotifications {
    static let shared = IosBudgetNotifications()
    private static let settingsPromptAfterDenialKey = "notificationSettingsPromptedAfterDenial"

    private let center = UNUserNotificationCenter.current()
    private var permissionPrompt: IosNotificationPermissionPrompt

    private init() {
        permissionPrompt =
            IosNotificationPermissionPrompt(
                openedSettingsAfterDenial: UserDefaults.standard.bool(forKey: Self.settingsPromptAfterDenialKey)
            )
    }

    func requestPermission() {
        center.getNotificationSettings { settings in
            DispatchQueue.main.async {
                let action = self.permissionPrompt.action(for: settings.authorizationStatus)
                UserDefaults.standard.set(
                    self.permissionPrompt.openedSettingsAfterDenial,
                    forKey: Self.settingsPromptAfterDenialKey
                )
                switch action {
                case .requestAuthorization:
                    self.center.requestAuthorization(options: [.alert, .badge, .sound]) { granted, error in
                        if let error {
                            NSLog("Tandem notification permission request failed: %@", String(describing: error))
                        } else if !granted {
                            NSLog("Tandem notifications remain disabled until enabled in Settings.")
                        }
                    }
                case .openSettings:
                    self.openSettings()
                case .none:
                    break
                }
            }
        }
    }

    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        DispatchQueue.main.async {
            UIApplication.shared.open(url)
        }
    }

    /// Notifications about a budget whose owner signed out, or handed the device to someone else, go with it.
    func clearDelivered() {
        center.removeAllDeliveredNotifications()
    }

    func syncFailed() {
        post(
            identifier: "tandem-sync-failed",
            title: "Budget sync needs attention",
            body: "Tandem couldn’t refresh your budget. Open Tandem and try again."
        )
    }

    func updateRequired() {
        post(
            identifier: "tandem-sync-failed",
            title: "Update Tandem",
            body: "Tandem can’t read this budget’s encryption key. Update Tandem to sync it again."
        )
    }

    func conflicts(_ count: Int32) {
        guard count > 0 else { return }
        let noun = count == 1 ? "budget change" : "budget changes"
        let verb = count == 1 ? "needs" : "need"
        post(
            identifier: "tandem-conflicts",
            title: "Needs review",
            body: "\(count) \(noun) \(verb) review in Tandem. Open Tandem to choose which version to keep."
        )
    }

    func rejected(_ count: Int32) {
        guard count > 0 else { return }
        let noun = count == 1 ? "edit" : "edits"
        let verb = count == 1 ? "needs" : "need"
        let review = count == 1 ? "Review the edit" : "Review the edits"
        post(
            identifier: "tandem-rejected-edits",
            title: "Rejected",
            body: "\(count) rejected \(noun) \(verb) review. \(review) in Tandem."
        )
    }

    func overspending(_ message: String) {
        post(identifier: "tandem-overspending", title: "Over budget", body: message)
    }

    private func post(identifier: String, title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        center.add(UNNotificationRequest(identifier: identifier, content: content, trigger: nil)) { error in
            if let error {
                NSLog("Tandem notification could not be scheduled: %@", String(describing: error))
            }
        }
    }
}
