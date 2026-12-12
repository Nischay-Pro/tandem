import AppIntents
import ComposeApp
import CoreSpotlight
import Foundation
#if canImport(FoundationModels)
import FoundationModels
#endif
import SwiftUI
import UserNotifications

/// Adds a transaction straight to the open budget, under the same Settings › Automation rules as other automation apps.
struct LogTransactionIntent: AppIntent {
    static let title: LocalizedStringResource = "Log transaction"
    static let description: IntentDescription? = IntentDescription(
        """
        Adds a transaction to the open budget without opening Tandem. Turn on Allow automation apps to add \
        transactions in Tandem’s settings first.
        """
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Amount")
    var amount: Double

    @Parameter(title: "Type", default: .moneyOut)
    var direction: TransactionDirection

    @Parameter(title: "Account")
    var account: AccountEntity

    @Parameter(title: "Payee")
    var payee: PayeeEntity?

    @Parameter(title: "Category")
    var category: CategoryEntity?

    @Parameter(title: "Date")
    var date: Date?

    @Parameter(title: "Notes")
    var notes: String?

    @Parameter(title: "Cleared", default: false)
    var cleared: Bool

    @Parameter(title: "External ID", description: "Repeats with the same ID within 30 days add nothing.")
    var externalId: String?

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Log \(\.$direction) of \(\.$amount) in \(\.$account)") {
            \.$payee
            \.$category
            \.$date
            \.$notes
            \.$cleared
            \.$externalId
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        guard let text = AutomationAmountText.make(amount, moneyIn: direction == .moneyIn) else {
            throw TandemIntentError(message: "Enter an amount other than zero.")
        }
        let added: IosAutomationAdded = try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.add(
                amount: text,
                payee: payee?.name,
                category: category?.id,
                account: account.id,
                date: date.map(AutomationDateText.make),
                notes: notes,
                cleared: cleared,
                externalId: externalId,
                budget: budget?.id
            ) { added, failure in
                TandemAutomation.resume(continuation, with: added, failure)
            }
        }
        if added.repeated {
            return .result(value: added.transactionId, dialog: "Already added, so nothing new was added.")
        }
        TandemAutomationNotifications.shared.added(added)
        if !added.sealed {
            IosBackgroundSyncScheduler.shared.requestAfterAutomation()
        }
        return .result(value: added.transactionId, dialog: "\(added.summary)")
    }
}

/// For a Wallet tap-to-pay automation: logs the purchase in the account linked to the card in Tandem's settings. When
/// it can't, a notification offers the payment as a new transaction so nothing is lost.
struct LogCardPaymentIntent: AppIntent {
    static let title: LocalizedStringResource = "Log card payment"
    static let description: IntentDescription? = IntentDescription(
        """
        For a Wallet automation: logs a tap-to-pay purchase in the account linked to the card under Settings › \
        Automation › Tap to pay. If it can’t, a notification opens it as a new transaction.
        """
    )

    @Parameter(title: "Amount", description: "The Amount from the Wallet automation, such as $4.50.")
    var amount: String

    @Parameter(title: "Merchant")
    var merchant: String?

    @Parameter(title: "Card", description: "The Card or Pass name from the Wallet automation.")
    var card: String?

    static var parameterSummary: some ParameterSummary {
        Summary("Log \(\.$amount) at \(\.$merchant) with \(\.$card)")
    }

    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        do {
            let added = try await TandemAutomation.logCardPayment(amount: amount, merchant: merchant, card: card)
            if added.repeated {
                return .result(value: added.transactionId, dialog: "Already added, so nothing new was added.")
            }
            TandemAutomationNotifications.shared.added(added)
            if !added.sealed {
                IosBackgroundSyncScheduler.shared.requestAfterAutomation()
            }
            return .result(value: added.transactionId, dialog: "\(added.summary)")
        } catch {
            TandemAutomationNotifications.shared.cardPaymentFailed(
                reason: (error as? TandemIntentError)?.message ?? "Tandem couldn’t log it.",
                link: CardPaymentLink.make(amount: amount, merchant: merchant)
            )
            throw error
        }
    }
}

/// The new-transaction link a failed card payment opens, with the amount Wallet gave read as plain money out.
enum CardPaymentLink {
    static func make(amount: String, merchant: String?) -> String {
        var query: [String] = []
        if let plain = WalletCardsKt.walletAmountText(text: amount) {
            query.append("amount=\(QuickAddLink.encode(String(plain.drop { $0 == "-" })))")
        }
        if let merchant = merchant?.trimmingCharacters(in: .whitespacesAndNewlines), !merchant.isEmpty {
            query.append("payee=\(QuickAddLink.encode(merchant))")
        }
        let base = "app.tandemforactual://open/add-transaction"
        return query.isEmpty ? base : "\(base)?\(query.joined(separator: "&"))"
    }
}

/// Moves money between two accounts in the open budget; Actual adds the matching transaction in the other account.
struct TransferMoneyIntent: AppIntent {
    static let title: LocalizedStringResource = "Transfer money"
    static let description: IntentDescription? = IntentDescription(
        """
        Moves money from one account to another in the open budget without opening Tandem. Turn on Allow automation \
        apps to add transactions in Tandem’s settings first.
        """
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Amount")
    var amount: Double

    @Parameter(title: "From account")
    var fromAccount: AccountEntity

    @Parameter(title: "To account")
    var toAccount: AccountEntity

    @Parameter(title: "Date")
    var date: Date?

    @Parameter(title: "Notes")
    var notes: String?

    @Parameter(title: "External ID", description: "Repeats with the same ID within 30 days add nothing.")
    var externalId: String?

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Transfer \(\.$amount) from \(\.$fromAccount) to \(\.$toAccount)") {
            \.$date
            \.$notes
            \.$externalId
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        guard let text = AutomationAmountText.make(amount, moneyIn: false) else {
            throw TandemIntentError(message: "Enter an amount other than zero.")
        }
        let added: IosAutomationAdded = try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.transfer(
                amount: text,
                fromAccount: fromAccount.id,
                toAccount: toAccount.id,
                date: date.map(AutomationDateText.make),
                notes: notes,
                externalId: externalId,
                budget: budget?.id
            ) { added, failure in
                TandemAutomation.resume(continuation, with: added, failure)
            }
        }
        if added.repeated {
            return .result(value: added.transactionId, dialog: "Already added, so nothing new was added.")
        }
        TandemAutomationNotifications.shared.added(added)
        if !added.sealed {
            IosBackgroundSyncScheduler.shared.requestAfterAutomation()
        }
        return .result(value: added.transactionId, dialog: "\(added.summary)")
    }
}

/// Reads a category's left to spend from this device's copy of the budget.
/// Marks a transaction cleared, such as one Log transaction returned earlier in the same shortcut.
struct MarkClearedIntent: AppIntent {
    static let title: LocalizedStringResource = "Mark transaction cleared"
    static let description: IntentDescription? = IntentDescription(
        """
        Marks a transaction cleared, such as the result of Log transaction. Needs Allow automation apps to add \
        transactions on.
        """
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Transaction ID")
    var transactionId: String

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Mark \(\.$transactionId) cleared") {
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ProvidesDialog {
        let id = transactionId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !id.isEmpty else { throw TandemIntentError(message: "Give it the ID of a transaction.") }
        let message = try await TandemAutomation.markCleared(transactionId: id, budget: budget?.id)
        IosBackgroundSyncScheduler.shared.requestAfterAutomation()
        return .result(dialog: "\(message)")
    }
}

struct LeftToSpendIntent: AppIntent {
    static let title: LocalizedStringResource = "Left to spend"
    static let description: IntentDescription? = IntentDescription(
        """
        Shows how much is left this month in a category. Turn on Allow automation apps to read balances in Tandem’s \
        settings first.
        """
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Category")
    var category: CategoryEntity

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Left to spend in \(\.$category)") {
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ReturnsValue<Double> & ProvidesDialog & ShowsSnippetView {
        let left = try await TandemAutomation.leftToSpend(
            categoryId: category.id,
            categoryName: category.name,
            budget: budget?.id
        )
        return .result(
            value: Double(left.value) ?? 0,
            dialog: "\(left.sentence)",
            view: LeftToSpendSnippet(title: category.name, left: left)
        )
    }
}

/// Reads an account's balance from this device's copy of the budget.
struct AccountBalanceIntent: AppIntent {
    static let title: LocalizedStringResource = "Account balance"
    static let description: IntentDescription? = IntentDescription(
        """
        Shows an account’s balance, including changes not yet synced. Turn on Allow automation apps to read balances \
        in Tandem’s settings first.
        """
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Account")
    var account: AccountEntity

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Balance of \(\.$account)") {
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ReturnsValue<Double> & ProvidesDialog {
        let balance = try await TandemAutomation.accountBalance(
            accountId: account.id,
            accountName: account.name,
            budget: budget?.id
        )
        return .result(value: Double(balance.value) ?? 0, dialog: "\(balance.sentence)")
    }
}

/// Opens one of Tandem's main screens.
struct OpenFeatureIntent: AppIntent {
    static let title: LocalizedStringResource = "Open in Tandem"
    static let openAppWhenRun = true

    @Parameter(title: "Screen")
    var feature: TandemFeature

    static var parameterSummary: some ParameterSummary {
        Summary("Open \(\.$feature)")
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        _ = QuickActionEvents.shared.openLink(link: feature.link)
        return .result()
    }
}
