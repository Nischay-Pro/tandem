import AppIntents
import ComposeApp
import CoreSpotlight
import Foundation
import SwiftUI
import UserNotifications

/// Every transaction Shortcuts or Siri adds gets a notification with Undo; uncategorized alerts offer Categorize.
final class TandemAutomationNotifications: NSObject, UNUserNotificationCenterDelegate {
    static let shared = TandemAutomationNotifications()

    static let category = "tandem-automation-added"
    static let undoAction = "undo"
    static let heldCategory = "tandem-automation-held"
    static let approveAction = "approve"
    static let uncategorizedCategory = "tandem-uncategorized"
    /// Each is recorded as given when posted, so one a sync posts while Tandem is open must show then or never.
    private static let openAppAlerts: Set = [
        uncategorizedCategory,
        "tandem-upcoming_bills",
        "tandem-bank_sync_failure",
        "tandem-card_due",
        "tandem-large_transaction",
        "tandem-price_rise",
        "tandem-other_device_changes",
        "tandem-receipt_photos",
        "tandem-overspending",
    ]
    static let categorizeAction = "categorize"
    static let reviewLink = "app.tandemforactual://open/review-transactions"

    private let center = UNUserNotificationCenter.current()

    func install() {
        let undo = UNNotificationAction(
            identifier: Self.undoAction,
            title: "Undo",
            options: [.authenticationRequired, .destructive]
        )
        let categorize = UNNotificationAction(
            identifier: Self.categorizeAction,
            title: "Categorize",
            options: [.foreground]
        )
        center.setNotificationCategories([
            UNNotificationCategory(identifier: Self.category, actions: [undo], intentIdentifiers: [], options: []),
            UNNotificationCategory(
                identifier: Self.heldCategory,
                actions: [
                    UNNotificationAction(
                        identifier: Self.approveAction,
                        title: "Approve",
                        options: [.authenticationRequired]
                    ),
                    undo,
                ],
                intentIdentifiers: [],
                options: []
            ),
            UNNotificationCategory(
                identifier: Self.uncategorizedCategory,
                actions: [categorize],
                intentIdentifiers: [],
                options: []
            ),
        ])
        center.delegate = self
    }

    func added(_ added: IosAutomationAdded) {
        let content = UNMutableNotificationContent()
        content.title = added.sealed ? "Transaction saved" : added.summary
        content.body = AutomationNotificationText.body(sealed: added.sealed, held: added.held)
        content.categoryIdentifier = added.held ? Self.heldCategory : Self.category
        content.userInfo = AutomationUndoInfo.make(budgetId: added.budgetId, transactionId: added.transactionId)
        center.add(UNNotificationRequest(identifier: added.transactionId, content: content, trigger: nil)) { error in
            if let error {
                NSLog("Tandem notification could not be scheduled: %@", String(describing: error))
            }
        }
    }

    func cardPaymentFailed(reason: String, link: String) {
        let content = UNMutableNotificationContent()
        content.title = "Card payment not logged"
        content.body = "\(reason) Tap to add it."
        content.userInfo = ["link": link]
        center.add(UNNotificationRequest(
            identifier: "tandem-card-payment-\(UUID().uuidString)",
            content: content,
            trigger: nil
        ))
    }

    /// Shows what automation added and alerts given only once; the app itself shows rejected edits and failed syncs.
    static func presentation(category: String, identifier: String) -> UNNotificationPresentationOptions {
        let shown = category == Self.category || category == heldCategory || openAppAlerts.contains(identifier)
        return shown ? [.banner, .list] : []
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        let request = notification.request
        completionHandler(Self.presentation(
            category: request.content.categoryIdentifier,
            identifier: request.identifier
        ))
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if response.notification.request.content.categoryIdentifier == Self.uncategorizedCategory,
           response.actionIdentifier != UNNotificationDismissActionIdentifier {
            DispatchQueue.main.async {
                _ = QuickActionEvents.shared.openLink(link: Self.reviewLink)
                completionHandler()
            }
            return
        }
        if response.actionIdentifier == UNNotificationDefaultActionIdentifier,
           let link = response.notification.request.content.userInfo["link"] as? String {
            DispatchQueue.main.async {
                _ = QuickActionEvents.shared.openLink(link: link)
                completionHandler()
            }
            return
        }
        if response.actionIdentifier == Self.approveAction,
           let info = AutomationUndoInfo.read(response.notification.request.content.userInfo) {
            TandemAutomation.approve(budgetId: info.budgetId, transactionId: info.transactionId) { message in
                let content = UNMutableNotificationContent()
                content.title = message
                center.add(UNNotificationRequest(identifier: info.transactionId, content: content, trigger: nil)) { _ in
                    completionHandler()
                }
            }
            return
        }
        guard response.actionIdentifier == Self.undoAction,
              let info = AutomationUndoInfo.read(response.notification.request.content.userInfo)
        else {
            completionHandler()
            return
        }
        Task {
            let undone = await TandemAutomation.undo(budgetId: info.budgetId, transactionId: info.transactionId)
            if undone.syncNeeded {
                IosBackgroundSyncScheduler.shared.requestAfterAutomation()
            }
            let content = UNMutableNotificationContent()
            content.title = undone.message
            try? await center.add(UNNotificationRequest(identifier: info.transactionId, content: content, trigger: nil))
            completionHandler()
        }
    }
}

/// The line under an automation notification's summary: when it's added, and what the buttons do.
enum AutomationNotificationText {
    static func body(sealed: Bool, held: Bool) -> String {
        if sealed { return "From Shortcuts. Added when you open Tandem." }
        if held { return "Added by Shortcuts and waiting under To approve. Approve lets it in; Undo removes it." }
        return "Added by Shortcuts. Undo removes it."
    }
}

struct AutomationUndoInfo: Equatable {
    let budgetId: String
    let transactionId: String

    static func make(budgetId: String, transactionId: String) -> [String: String] {
        ["budget": budgetId, "transaction": transactionId]
    }

    static func read(_ userInfo: [AnyHashable: Any]) -> AutomationUndoInfo? {
        guard let budgetId = userInfo["budget"] as? String, !budgetId.isEmpty,
              let transactionId = userInfo["transaction"] as? String, !transactionId.isEmpty
        else { return nil }
        return AutomationUndoInfo(budgetId: budgetId, transactionId: transactionId)
    }
}

/// Keeps Spotlight's copy of the open budget's account, category and payee names in step with what Shortcuts may read,
/// so searching a category offers its left to spend. An encrypted budget's names are never indexed.
enum SpotlightEntities {
    static func refresh() {
        guard #available(iOS 18, *) else { return }
        Task {
            let records = await TandemAutomation.spotlightRecords()
            let index = CSSearchableIndex.default()
            try? await index.deleteAppEntities(ofType: AccountEntity.self)
            try? await index.deleteAppEntities(ofType: CategoryEntity.self)
            try? await index.deleteAppEntities(ofType: PayeeEntity.self)
            try? await index.indexAppEntities(records.accounts.map { AccountEntity(id: $0.id, name: $0.name) })
            try? await index.indexAppEntities(records.categories.map { CategoryEntity(id: $0.id, name: $0.name) })
            try? await index.indexAppEntities(records.payees.map { PayeeEntity(id: $0.id, name: $0.name) })
        }
    }
}

@available(iOS 18, *)
extension AccountEntity: IndexedEntity {}

@available(iOS 18, *)
extension CategoryEntity: IndexedEntity {}

@available(iOS 18, *)
extension PayeeEntity: IndexedEntity {}
