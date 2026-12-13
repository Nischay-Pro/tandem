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
    static func make<Entity>(
        _ typed: String,
        known: [Entity],
        name: (Entity) -> String,
        typedEntity: (String) -> Entity
    ) -> [Entity] {
        let text = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        let matches = known.filter { name($0).localizedCaseInsensitiveContains(text) }
        if text.isEmpty || matches.contains(where: { name($0).caseInsensitiveCompare(text) == .orderedSame }) {
            return matches
        }
        return matches + [typedEntity(text)]
    }
}

enum PayeeMatches {
    static func make(_ typed: String, known: [PayeeEntity]) -> [PayeeEntity] {
        let name = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        let matches = known.filter { $0.name.localizedCaseInsensitiveContains(name) }
        if name.isEmpty || matches.contains(where: { $0.name.caseInsensitiveCompare(name) == .orderedSame }) {
            return matches
        }
        return matches + [PayeeEntity(id: name, name: name)]
    }
}

struct CategoryQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [CategoryEntity] {
        let known = try await suggestedEntities()
        return identifiers.map { id in known.first { $0.id == id } ?? CategoryEntity(id: id, name: id) }
    }

    func entities(matching string: String) async throws -> [CategoryEntity] {
        NameMatches.make(string, known: try await suggestedEntities(), name: \.name) {
            CategoryEntity(id: $0, name: $0)
        }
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

/// The amount Shortcuts or Siri gave, as signed text with a dot and no grouping; the type, not the sign, says which
/// way.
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

    static func accountBalance(
        accountId: String,
        accountName: String,
        budget: String?
    ) async throws -> AutomationAccountBalance {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomationReads.shared.accountBalance(
                accountId: accountId,
                accountName: accountName,
                budget: budget
            ) { balance, failure in
                TandemAutomation.resume(continuation, with: balance, failure)
            }
        }
    }

    static func leftToSpend(
        categoryId: String,
        categoryName: String,
        budget: String?
    ) async throws -> AutomationLeftToSpend {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomationReads.shared.leftToSpend(
                categoryId: categoryId,
                categoryName: categoryName,
                budget: budget
            ) { left, failure in
                TandemAutomation.resume(continuation, with: left, failure)
            }
        }
    }

    static func ask(_ question: ShapedQuestion, budget: String?) async throws -> AutomationAnswer {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomationReads.shared.ask(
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
            IosAutomationReads.shared.questionNames(budget: budget) { records, failure in
                TandemAutomation.resume(continuation, with: records, failure)
            }
        }
    }

    static func spotlightRecords() async -> AutomationRecords {
        await withCheckedContinuation { continuation in
            IosAutomationReads.shared.spotlightRecords { continuation.resume(returning: $0) }
        }
    }

    static func records() async -> AutomationRecords {
        await withCheckedContinuation { continuation in
            IosAutomationReads.shared.records(budget: nil) { continuation.resume(returning: $0) }
        }
    }

    static func budgets() async -> [AutomationBudget] {
        await withCheckedContinuation { continuation in
            IosAutomationReads.shared.budgets { continuation.resume(returning: $0) }
        }
    }

    static func approve(budgetId: String, transactionId: String, completion: @escaping (String) -> Void) {
        IosAutomation.shared.approve(budgetId: budgetId, transactionId: transactionId, completion: completion)
    }

    static func undo(budgetId: String, transactionId: String) async -> IosAutomationUndone {
        await withCheckedContinuation { continuation in
            IosAutomation.shared.undo(budgetId: budgetId, transactionId: transactionId) {
                continuation.resume(returning: $0)
            }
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
            continuation.resume(
                throwing: TandemIntentError(message: failure?.message ?? "Tandem couldn’t open this budget.")
            )
        }
    }
}
