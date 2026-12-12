import AppIntents
import ComposeApp
import CoreSpotlight
import Foundation
import SwiftUI
import UserNotifications

enum TransactionDirection: String, AppEnum {
    case moneyOut
    case moneyIn

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Type"
    static let caseDisplayRepresentations: [TransactionDirection: DisplayRepresentation] = [
        .moneyOut: "Money out",
        .moneyIn: "Money in",
    ]
}

enum TandemFeature: String, AppEnum, CaseIterable {
    case scanReceipt = "scan-receipt"
    case budgetCheckup = "budget-checkup"
    case accounts
    case reviewTransactions = "review-transactions"

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Screen"
    static let caseDisplayRepresentations: [TandemFeature: DisplayRepresentation] = [
        .scanReceipt: "Scan receipt",
        .budgetCheckup: "Budget checkup",
        .accounts: "Accounts",
        .reviewTransactions: "Review transactions",
    ]

    var link: String { "app.tandemforactual://open/\(rawValue)" }
}

struct AccountEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Account"
    static let defaultQuery = AccountQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

struct BudgetEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Budget"
    static let defaultQuery = BudgetQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

/// The budgets Tandem last listed on this device; a typed name is matched when the action runs.
struct BudgetQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [BudgetEntity] {
        let known = try await suggestedEntities()
        return identifiers.map { id in known.first { $0.id == id } ?? BudgetEntity(id: id, name: id) }
    }

    func entities(matching string: String) async throws -> [BudgetEntity] {
        NameMatches.make(string, known: try await suggestedEntities(), name: \.name) { BudgetEntity(id: $0, name: $0) }
    }

    func suggestedEntities() async throws -> [BudgetEntity] {
        await TandemAutomation.budgets().map { BudgetEntity(id: $0.id, name: $0.name) }
    }
}

struct PayeeEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Payee"
    static let defaultQuery = PayeeQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

struct CategoryEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Category"
    static let defaultQuery = CategoryQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

/// An encrypted budget offers no names, so a typed name stands in and is matched once the budget is unlocked.
struct AccountQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [AccountEntity] {
        let known = try await suggestedEntities()
        return identifiers.map { id in known.first { $0.id == id } ?? AccountEntity(id: id, name: id) }
    }

    func entities(matching string: String) async throws -> [AccountEntity] {
        NameMatches.make(string, known: try await suggestedEntities(), name: \.name) { AccountEntity(id: $0, name: $0) }
    }

    func suggestedEntities() async throws -> [AccountEntity] {
        await TandemAutomation.records().accounts.map { AccountEntity(id: $0.id, name: $0.name) }
    }
}

/// Offers the budget's payees; a typed name that matches none is kept as a new payee.
struct PayeeQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [PayeeEntity] {
        let known = try await suggestedEntities()
        return identifiers.map { id in known.first { $0.id == id } ?? PayeeEntity(id: id, name: id) }
    }

    func entities(matching string: String) async throws -> [PayeeEntity] {
        PayeeMatches.make(string, known: try await suggestedEntities())
    }

    func suggestedEntities() async throws -> [PayeeEntity] {
        await TandemAutomation.records().payees.map { PayeeEntity(id: $0.id, name: $0.name) }
    }
}

/// The open budget's matches for a typed name, plus the name itself when none is exact, so a name from another budget
/// chosen with Budget, or from a locked encrypted budget, can still be typed and is matched when the action runs.
enum NameMatches {
    static func make<Entity>(_ typed: String, known: [Entity], name: (Entity) -> String, typedEntity: (String) -> Entity) -> [Entity] {
        let text = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        let matches = known.filter { name($0).localizedCaseInsensitiveContains(text) }
        if text.isEmpty || matches.contains(where: { name($0).caseInsensitiveCompare(text) == .orderedSame }) { return matches }
        return matches + [typedEntity(text)]
    }
}

enum PayeeMatches {
    static func make(_ typed: String, known: [PayeeEntity]) -> [PayeeEntity] {
        let name = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        let matches = known.filter { $0.name.localizedCaseInsensitiveContains(name) }
        if name.isEmpty || matches.contains(where: { $0.name.caseInsensitiveCompare(name) == .orderedSame }) { return matches }
        return matches + [PayeeEntity(id: name, name: name)]
    }
}

struct CategoryQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [CategoryEntity] {
        let known = try await suggestedEntities()
        return identifiers.map { id in known.first { $0.id == id } ?? CategoryEntity(id: id, name: id) }
    }

    func entities(matching string: String) async throws -> [CategoryEntity] {
        NameMatches.make(string, known: try await suggestedEntities(), name: \.name) { CategoryEntity(id: $0, name: $0) }
    }

    func suggestedEntities() async throws -> [CategoryEntity] {
        await TandemAutomation.records().categories.map { CategoryEntity(id: $0.id, name: $0.name) }
    }
}

struct LeftToSpendSnippet: View {
    let title: String
    let left: AutomationLeftToSpend

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(left.amountText)
                    .font(.system(.largeTitle, design: .rounded).weight(.bold))
                    .monospacedDigit()
                    .foregroundStyle(left.overspent ? Color.red : Color.primary)
                Text(left.overspent ? "over" : "left")
                    .font(.headline)
                    .foregroundStyle(.secondary)
            }
            Text(left.detail)
                .font(.footnote)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding()
    }
}

struct TandemIntentError: Error, CustomLocalizedStringResourceConvertible {
    let message: String

    var localizedStringResource: LocalizedStringResource { "\(message)" }
}

/// The amount Shortcuts or Siri gave, as signed text with a dot and no grouping; the type, not the sign, says which way.
enum AutomationAmountText {
    static func make(_ amount: Double, moneyIn: Bool) -> String? {
        guard amount.isFinite, amount != 0 else { return nil }
        let formatter = NumberFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.numberStyle = .decimal
        formatter.usesGroupingSeparator = false
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = 6
        guard let text = formatter.string(from: NSNumber(value: abs(amount))) else { return nil }
        return (moneyIn ? "+" : "-") + text
    }
}

enum AutomationDateText {
    static func make(_ date: Date) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }
}

/// Swift's view of the shared automation calls; each Kotlin call answers once through its callback.
enum TandemAutomation {
    static func logCardPayment(amount: String, merchant: String?, card: String?) async throws -> IosAutomationAdded {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.logCardPayment(amount: amount, merchant: merchant, card: card) { added, failure in
                TandemAutomation.resume(continuation, with: added, failure)
            }
        }
    }

    static func markCleared(transactionId: String, budget: String?) async throws -> String {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.markCleared(transactionId: transactionId, budget: budget) { message, failure in
                TandemAutomation.resume(continuation, with: message, failure)
            }
        }
    }

    static func accountBalance(accountId: String, accountName: String, budget: String?) async throws -> AutomationAccountBalance {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.accountBalance(accountId: accountId, accountName: accountName, budget: budget) { balance, failure in
                TandemAutomation.resume(continuation, with: balance, failure)
            }
        }
    }

    static func leftToSpend(categoryId: String, categoryName: String, budget: String?) async throws -> AutomationLeftToSpend {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.leftToSpend(categoryId: categoryId, categoryName: categoryName, budget: budget) { left, failure in
                TandemAutomation.resume(continuation, with: left, failure)
            }
        }
    }

    static func ask(_ question: ShapedQuestion, budget: String?) async throws -> AutomationAnswer {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.ask(
                ask: question.ask,
                category: question.category,
                account: question.account,
                period: question.period,
                averageMonths: question.average,
                budget: budget
            ) { answer, failure in
                TandemAutomation.resume(continuation, with: answer, failure)
            }
        }
    }

    static func questionNames(budget: String?) async throws -> AutomationRecords {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.questionNames(budget: budget) { records, failure in
                TandemAutomation.resume(continuation, with: records, failure)
            }
        }
    }

    static func spotlightRecords() async -> AutomationRecords {
        await withCheckedContinuation { continuation in
            IosAutomation.shared.spotlightRecords { continuation.resume(returning: $0) }
        }
    }

    static func records() async -> AutomationRecords {
        await withCheckedContinuation { continuation in
            IosAutomation.shared.records(budget: nil) { continuation.resume(returning: $0) }
        }
    }

    static func budgets() async -> [AutomationBudget] {
        await withCheckedContinuation { continuation in
            IosAutomation.shared.budgets { continuation.resume(returning: $0) }
        }
    }

    static func approve(budgetId: String, transactionId: String, completion: @escaping (String) -> Void) {
        IosAutomation.shared.approve(budgetId: budgetId, transactionId: transactionId, completion: completion)
    }

    static func undo(budgetId: String, transactionId: String) async -> IosAutomationUndone {
        await withCheckedContinuation { continuation in
            IosAutomation.shared.undo(budgetId: budgetId, transactionId: transactionId) { continuation.resume(returning: $0) }
        }
    }

    static func resume<T>(
        _ continuation: CheckedContinuation<T, Error>,
        with value: T?,
        _ failure: IosAutomationFailure?
    ) {
        if let value {
            continuation.resume(returning: value)
        } else {
            continuation.resume(throwing: TandemIntentError(message: failure?.message ?? "Tandem couldn’t open this budget."))
        }
    }
}

/// Every transaction Shortcuts or Siri adds gets a notification with Undo; uncategorized alerts offer Categorize.
final class TandemAutomationNotifications: NSObject, UNUserNotificationCenterDelegate {
    static let shared = TandemAutomationNotifications()

    static let category = "tandem-automation-added"
    static let undoAction = "undo"
    static let heldCategory = "tandem-automation-held"
    static let approveAction = "approve"
    static let uncategorizedCategory = "tandem-uncategorized"
    static let categorizeAction = "categorize"
    static let reviewLink = "app.tandemforactual://open/review-transactions"

    private let center = UNUserNotificationCenter.current()

    func install() {
        let undo = UNNotificationAction(identifier: Self.undoAction, title: "Undo", options: [.authenticationRequired, .destructive])
        let categorize = UNNotificationAction(identifier: Self.categorizeAction, title: "Categorize", options: [.foreground])
        center.setNotificationCategories([
            UNNotificationCategory(identifier: Self.category, actions: [undo], intentIdentifiers: [], options: []),
            UNNotificationCategory(
                identifier: Self.heldCategory,
                actions: [
                    UNNotificationAction(identifier: Self.approveAction, title: "Approve", options: [.authenticationRequired]),
                    undo,
                ],
                intentIdentifiers: [],
                options: []
            ),
            UNNotificationCategory(identifier: Self.uncategorizedCategory, actions: [categorize], intentIdentifiers: [], options: []),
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
        center.add(UNNotificationRequest(identifier: "tandem-card-payment-\(UUID().uuidString)", content: content, trigger: nil))
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        let category = notification.request.content.categoryIdentifier
        completionHandler(category == Self.category || category == Self.heldCategory ? [.banner, .list] : [])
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

/// Keeps Spotlight's copy of the open budget's account, category and payee names in step with what Shortcuts may read, so
/// searching a category offers its left to spend. An encrypted budget's names are never indexed.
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
