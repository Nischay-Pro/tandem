import AppIntents
import ComposeApp
import CoreSpotlight
import Foundation
#if canImport(FoundationModels)
import FoundationModels
#endif
import SwiftUI
import UserNotifications

/// Answers a budget question in someone's own words. Apple's on-device model only works out what's being asked; the
/// answer comes from this device's copy of the budget, under the same rules as the other read actions.
struct AskTandemIntent: AppIntent {
    static let title: LocalizedStringResource = "Ask Tandem"
    static let description: IntentDescription? = IntentDescription(
        """
        Answers a question about your budget, such as how much you spent on dining last month, how this month \
        compares with your average or where most of your money went this year. Needs on-device intelligence turned on \
        and Allow automation apps to read balances in Tandem’s settings.
        """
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
        period is "this" (this month), "last" (last month), a month as YYYY-MM, \
        "last-N" for the last N months such as last-3, \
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

    private static let asks: Set<String> = [
        "left", "spent", "budgeted", "balance", "ready", "overspent", "bills", "average", "top",
    ]

    /// The budget name the words point to: an exact match, or the only name that contains them or that they contain.
    static func known(_ words: String, in names: [String]) -> String? {
        let wanted = plain(words)
        let named = names.filter { !plain($0).isEmpty }
        if let exact = named.first(where: { plain($0) == wanted }) { return exact }
        let close = named.filter { plain($0).contains(wanted) || wanted.contains(plain($0)) }
        return close.count == 1 ? close.first : nil
    }

    private static func plain(_ text: String) -> String {
        text.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func isPeriod(_ period: String) -> Bool {
        ["this", "last", "year", "this-year", "last-year"].contains(period)
            || period.range(
                of: "^([0-9]{4}(-[0-9]{2})?|last-[0-9]{1,2}(-months?)?)$",
                options: .regularExpression
            ) != nil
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

    // swiftlint:disable:next line_length
    @Guide(description: "this, last, a month as YYYY-MM, last-N for the last N months, year, last-year, a year as YYYY, or empty")
    var period: String

    @Guide(description: "How many earlier months an average covers, such as 3, 6 or 12, or empty")
    var average: String
}
#endif
