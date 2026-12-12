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
        "Adds a transaction to the open budget without opening Tandem. Turn on Allow automation apps to add transactions in Tandem’s settings first."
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

/// For a Wallet tap-to-pay automation: logs the purchase in the account linked to the card in Tandem's settings. When it
/// can't, a notification offers the payment as a new transaction so nothing is lost.
struct LogCardPaymentIntent: AppIntent {
    static let title: LocalizedStringResource = "Log card payment"
    static let description: IntentDescription? = IntentDescription(
        "For a Wallet automation: logs a tap-to-pay purchase in the account linked to the card under Settings › Automation › Tap to pay. If it can’t, a notification opens it as a new transaction."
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
        "Moves money from one account to another in the open budget without opening Tandem. Turn on Allow automation apps to add transactions in Tandem’s settings first."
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
        "Marks a transaction cleared, such as the result of Log transaction. Needs Allow automation apps to add transactions on."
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
        "Shows how much is left this month in a category. Turn on Allow automation apps to read balances in Tandem’s settings first."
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
        let left = try await TandemAutomation.leftToSpend(categoryId: category.id, categoryName: category.name, budget: budget?.id)
        return .result(
            value: Double(left.value) ?? 0,
            dialog: "\(left.sentence)",
            view: LeftToSpendSnippet(title: category.name, left: left)
        )
    }
}

/// Answers a budget question in someone's own words. Apple's on-device model only works out what's being asked; the
/// answer comes from this device's copy of the budget, under the same rules as the other read actions.
struct AskTandemIntent: AppIntent {
    static let title: LocalizedStringResource = "Ask Tandem"
    static let description: IntentDescription? = IntentDescription(
        "Answers a question about your budget, such as how much you spent on dining last month, how this month compares with your average or where most of your money went this year. Needs on-device intelligence turned on and Allow automation apps to read balances in Tandem’s settings."
    )
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresAuthentication

    @Parameter(title: "Question", requestValueDialog: "What would you like to know?")
    var question: String

    @Parameter(title: "Budget", description: "Leave empty for the budget open in Tandem.")
    var budget: BudgetEntity?

    static var parameterSummary: some ParameterSummary {
        Summary("Ask Tandem \(\.$question)") {
            \.$budget
        }
    }

    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let shaped = try await BudgetQuestionReader.read(question, budget: budget?.id)
        let answer = try await TandemAutomation.ask(shaped, budget: budget?.id)
        return .result(value: answer.text, dialog: "\(answer.sentence)")
    }
}

/// A question as the model shaped it, in the fields Tandem answers from.
struct ShapedQuestion: Equatable {
    let ask: String
    let category: String?
    let account: String?
    let period: String?
    let average: String?

    init(ask: String, category: String, account: String, period: String, average: String = "") {
        self.ask = ask.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        self.category = Self.optional(category)
        self.account = Self.optional(account)
        self.period = Self.optional(period).map { $0.lowercased().replacingOccurrences(of: " ", with: "-") }
        self.average = Self.optional(average)
    }

    private static func optional(_ text: String) -> String? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }
}

enum BudgetQuestionReader {
    static let unavailable = "Ask Tandem needs Apple Intelligence. Use Left to spend or Account balance instead."
    static let unclear = "Tandem couldn’t tell what you asked. Try “How much is left for groceries?”"

    static func read(_ text: String, budget: String?) async throws -> ShapedQuestion {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *), SystemLanguageModel.default.availability == .available {
            let records = try await TandemAutomation.questionNames(budget: budget)
            let session = LanguageModelSession(instructions: instructions)
            guard let shaped = try? await session.respond(to: text, generating: BudgetQuestion.self).content,
                  let question = checked(
                      ShapedQuestion(
                          ask: shaped.ask,
                          category: shaped.category,
                          account: shaped.account,
                          period: shaped.period,
                          average: shaped.average
                      ),
                      categories: records.categories.map(\.name),
                      accounts: records.accounts.map(\.name)
                  ) else {
                throw TandemIntentError(message: unclear)
            }
            return question
        }
        #endif
        throw TandemIntentError(message: unavailable)
    }

    static let instructions = """
        Turn one question about a personal budget into fields. Never answer it and never invent numbers.
        ask is one of: left (money left to spend), spent, budgeted, balance (the balance of an account), \
        ready (money ready to assign), overspent (which categories are or went over budget), bills (bills due soon), \
        average (spending compared with the average of earlier months), top (the biggest spending categories).
        category is the budget category named in the question, in the words the question used, or empty.
        account is the account named in the question, in the words the question used, or empty.
        period is "this" (this month), "last" (last month), a month as YYYY-MM, "last-N" for the last N months such as last-3, \
        "year" (this year), "last-year", a year as YYYY, or empty for this month.
        average is how many earlier months an average covers, such as 3 or 6, or empty. Only for ask average.
        """

    static func checked(_ question: ShapedQuestion, categories: [String], accounts: [String]) -> ShapedQuestion? {
        let category = question.category.flatMap { known($0, in: categories) }
        let account = question.account.flatMap { known($0, in: accounts) }
        guard asks.contains(question.ask),
              question.period.map(isPeriod) ?? true,
              question.average.map(isAverage) ?? true,
              (category == nil) == (question.category == nil),
              (account == nil) == (question.account == nil) else { return nil }
        return ShapedQuestion(
            ask: question.ask,
            category: category ?? "",
            account: account ?? "",
            period: question.period ?? "",
            average: question.average ?? ""
        )
    }

    private static let asks: Set<String> = ["left", "spent", "budgeted", "balance", "ready", "overspent", "bills", "average", "top"]

    /// The budget name the words point to: an exact match, or the only name that contains them or that they contain.
    static func known(_ words: String, in names: [String]) -> String? {
        let wanted = plain(words)
        let named = names.filter { !plain($0).isEmpty }
        if let exact = named.first(where: { plain($0) == wanted }) { return exact }
        let close = named.filter { plain($0).contains(wanted) || wanted.contains(plain($0)) }
        return close.count == 1 ? close.first : nil
    }

    private static func plain(_ text: String) -> String {
        text.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func isPeriod(_ period: String) -> Bool {
        ["this", "last", "year", "this-year", "last-year"].contains(period)
            || period.range(of: "^([0-9]{4}(-[0-9]{2})?|last-[0-9]{1,2}(-months?)?)$", options: .regularExpression) != nil
    }

    private static func isAverage(_ average: String) -> Bool {
        Int(average).map { (1...24).contains($0) } ?? false
    }
}

#if canImport(FoundationModels)
@available(iOS 26.0, *)
@Generable
struct BudgetQuestion {
    @Guide(description: "One of: left, spent, budgeted, balance, ready, overspent, bills, average, top")
    var ask: String

    @Guide(description: "The category named in the question, in its own words, or empty")
    var category: String

    @Guide(description: "The account named in the question, in its own words, or empty")
    var account: String

    @Guide(description: "this, last, a month as YYYY-MM, last-N for the last N months, year, last-year, a year as YYYY, or empty")
    var period: String

    @Guide(description: "How many earlier months an average covers, such as 3, 6 or 12, or empty")
    var average: String
}
#endif

/// Reads an account's balance from this device's copy of the budget.
struct AccountBalanceIntent: AppIntent {
    static let title: LocalizedStringResource = "Account balance"
    static let description: IntentDescription? = IntentDescription(
        "Shows an account’s balance, including changes not yet synced. Turn on Allow automation apps to read balances in Tandem’s settings first."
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
        let balance = try await TandemAutomation.accountBalance(accountId: account.id, accountName: account.name, budget: budget?.id)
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
