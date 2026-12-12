@testable import TandemForActual
import XCTest

final class AutomationIntentTests: XCTestCase {
    func testAmountsAreSignedByTypeWithADotAndNoGrouping() {
        XCTAssertEqual(AutomationAmountText.make(1234.5, moneyIn: false), "-1234.5")
        XCTAssertEqual(AutomationAmountText.make(-12.4, moneyIn: true), "+12.4")
        XCTAssertEqual(AutomationAmountText.make(12, moneyIn: false), "-12")
        XCTAssertNil(AutomationAmountText.make(0, moneyIn: false))
        XCTAssertNil(AutomationAmountText.make(.nan, moneyIn: true))
        XCTAssertNil(AutomationAmountText.make(.infinity, moneyIn: false))
    }

    func testDatesAreSentAsLocalYearMonthDay() throws {
        let date = try XCTUnwrap(
            Calendar.current.date(from: DateComponents(year: 2026, month: 3, day: 7, hour: 23, minute: 30))
        )
        XCTAssertEqual(AutomationDateText.make(date), "2026-03-07")

        var buddhist = Calendar(identifier: .buddhist)
        buddhist.timeZone = .current
        let buddhistDate = try XCTUnwrap(buddhist.date(from: DateComponents(year: 2569, month: 3, day: 7, hour: 12)))
        XCTAssertEqual(AutomationDateText.make(buddhistDate), "2026-03-07")
    }

    func testEveryScreenOpensItsFeatureLink() {
        XCTAssertEqual(
            TandemFeature.allCases.map(\.link),
            [
                "app.tandemforactual://open/scan-receipt",
                "app.tandemforactual://open/budget-checkup",
                "app.tandemforactual://open/accounts",
                "app.tandemforactual://open/review-transactions",
            ]
        )
        XCTAssertEqual(Set(TandemFeature.caseDisplayRepresentations.keys), Set(TandemFeature.allCases))
    }

    func testHeldAddsSayTheyWaitForApproval() {
        XCTAssertEqual(
            AutomationNotificationText.body(sealed: false, held: false),
            "Added by Shortcuts. Undo removes it."
        )
        XCTAssertTrue(AutomationNotificationText.body(sealed: false, held: true).contains("To approve"))
        XCTAssertEqual(
            AutomationNotificationText.body(sealed: true, held: true),
            "From Shortcuts. Added when you open Tandem."
        )
    }

    func testTypedNamesStayAvailableForOtherBudgets() {
        let known = [AccountEntity(id: "a1", name: "Checking"), AccountEntity(id: "a2", name: "Savings")]
        let make = { (typed: String) in
            NameMatches.make(typed, known: known, name: \.name) { AccountEntity(id: $0, name: $0) }.map(\.id)
        }
        XCTAssertEqual(make("check"), ["a1", "check"])
        XCTAssertEqual(make("Checking"), ["a1"])
        XCTAssertEqual(make(" Joint card "), ["Joint card"])
    }

    func testShapedQuestionsTrimAndDropEmptyFields() {
        let shaped = ShapedQuestion(ask: " Spent ", category: " Dining out ", account: "", period: "  ")
        XCTAssertEqual(shaped.ask, "spent")
        XCTAssertEqual(shaped.category, "Dining out")
        XCTAssertNil(shaped.account)
        XCTAssertNil(shaped.period)
        XCTAssertNil(shaped.average)
        XCTAssertEqual(ShapedQuestion(ask: "top", category: "", account: "", period: " Last Year ").period, "last-year")
    }

    func testTheQuestionsWordsAreMatchedToBudgetNamesInCode() {
        let names = ["Dining out", "Eating out", "Café", "Groceries"]
        XCTAssertEqual(BudgetQuestionReader.known("groceries", in: names), "Groceries")
        XCTAssertEqual(BudgetQuestionReader.known("cafe", in: names), "Café")
        XCTAssertEqual(BudgetQuestionReader.known("dining", in: names), "Dining out")
        XCTAssertNil(BudgetQuestionReader.known("out", in: names))
        XCTAssertNil(BudgetQuestionReader.known("rent", in: names))
    }

    func testModelAnswersMustUseKnownNamesAndValues() {
        let categories = ["Dining out", "Rent"]
        let accounts = ["Checking"]
        func check(
            _ ask: String,
            _ category: String = "",
            _ account: String = "",
            _ period: String = "",
            average: String = ""
        ) -> ShapedQuestion? {
            BudgetQuestionReader.checked(
                ShapedQuestion(ask: ask, category: category, account: account, period: period, average: average),
                categories: categories,
                accounts: accounts
            )
        }
        XCTAssertEqual(check("spent", "dining OUT", "", "last")?.category, "Dining out")
        XCTAssertEqual(check("balance", "", "checking", "2026-10")?.account, "Checking")
        XCTAssertNotNil(check("ready"))
        XCTAssertNil(check("delete"))
        XCTAssertNil(check("left", "Holidays"))
        XCTAssertNil(check("balance", "", "Savings"))
        XCTAssertNil(check("spent", "Rent", "", "next year"))
        XCTAssertEqual(check("spent", "rent", "", "year")?.period, "year")
        XCTAssertEqual(check("overspent", "", "", "last 3 months")?.period, "last-3-months")
        XCTAssertEqual(check("top", "", "", "2025")?.period, "2025")
        XCTAssertEqual(check("average", "dining out", "", "", average: "6")?.average, "6")
        XCTAssertNil(check("average", "dining out", "", "", average: "forever"))
        XCTAssertNil(check("average", "", "", "", average: "40"))
        XCTAssertNil(check("top", "", "", "someday"))
    }

    func testUndoNeedsBothTheBudgetAndTheTransaction() {
        let info = AutomationUndoInfo.make(budgetId: "budget-1", transactionId: "tandem:1")
        XCTAssertEqual(
            AutomationUndoInfo.read(info),
            AutomationUndoInfo(budgetId: "budget-1", transactionId: "tandem:1")
        )
        XCTAssertNil(AutomationUndoInfo.read(["budget": "budget-1"]))
        XCTAssertNil(AutomationUndoInfo.read(["budget": "", "transaction": "tandem:1"]))
    }

    func testAnUnusableAmountFailsWithAClearMessage() {
        let error = TandemIntentError(message: "Enter an amount other than zero.")
        XCTAssertEqual(String(localized: error.localizedStringResource), "Enter an amount other than zero.")
    }

    func testTypedPayeesMatchKnownOnesOrStayAsNewNames() {
        let known = [PayeeEntity(id: "cafe", name: "Corner Café"), PayeeEntity(id: "grocer", name: "Green Grocer")]
        XCTAssertEqual(PayeeMatches.make("corner café", known: known).map(\.id), ["cafe"])
        XCTAssertEqual(PayeeMatches.make("Corner", known: known).map(\.id), ["cafe", "Corner"])
        XCTAssertEqual(PayeeMatches.make(" Bakery ", known: known).map(\.name), ["Bakery"])
        XCTAssertEqual(PayeeMatches.make("  ", known: known).map(\.id), [])
    }
}
