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
        let added = try await TandemAutomation.add(
            amount: text,
            payee: payee?.name,
            category: category?.id,
            account: account.id,
            date: date.map(AutomationDateText.make),
            notes: notes,
            cleared: cleared,
            externalId: externalId,
            budget: budget?.id
        )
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
        let added = try await TandemAutomation.transfer(
            amount: text,
            fromAccount: fromAccount.id,
            toAccount: toAccount.id,
            date: date.map(AutomationDateText.make),
            notes: notes,
            externalId: externalId,
            budget: budget?.id
        )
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
        ask is one of: left (money left to spend), spent, budgeted, balance (the balance of an account), ready (money ready to assign), overspent (which categories are or went over budget), bills (bills due soon), average (spending compared with the average of earlier months), top (the biggest spending categories).
        category is the budget category named in the question, in the words the question used, or empty.
        account is the account named in the question, in the words the question used, or empty.
        period is "this" (this month), "last" (last month), a month as YYYY-MM, "last-N" for the last N months such as last-3, "year" (this year), "last-year", a year as YYYY, or empty for this month.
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
    static func add(
        amount: String,
        payee: String?,
        category: String?,
        account: String,
        date: String?,
        notes: String?,
        cleared: Bool,
        externalId: String?,
        budget: String?
    ) async throws -> IosAutomationAdded {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.add(
                amount: amount,
                payee: payee,
                category: category,
                account: account,
                date: date,
                notes: notes,
                cleared: cleared,
                externalId: externalId,
                budget: budget
            ) { added, failure in
                TandemAutomation.resume(continuation, with: added, failure)
            }
        }
    }

    static func logCardPayment(amount: String, merchant: String?, card: String?) async throws -> IosAutomationAdded {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.logCardPayment(amount: amount, merchant: merchant, card: card) { added, failure in
                TandemAutomation.resume(continuation, with: added, failure)
            }
        }
    }

    static func transfer(
        amount: String,
        fromAccount: String,
        toAccount: String,
        date: String?,
        notes: String?,
        externalId: String?,
        budget: String?
    ) async throws -> IosAutomationAdded {
        try await withCheckedThrowingContinuation { continuation in
            IosAutomation.shared.transfer(
                amount: amount,
                fromAccount: fromAccount,
                toAccount: toAccount,
                date: date,
                notes: notes,
                externalId: externalId,
                budget: budget
            ) { added, failure in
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

    private static func resume<T>(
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
