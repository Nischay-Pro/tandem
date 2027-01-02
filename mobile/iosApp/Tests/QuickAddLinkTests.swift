@testable import TandemForActual
import XCTest

final class QuickAddLinkTests: XCTestCase {
    func testAmountAndPayeeAreEncodedIntoTheAddLink() {
        XCTAssertEqual(
            QuickAddLink.make(amount: -1234.5, payee: " Café & Bar "),
            "app.tandemforactual://open/add-transaction?amount=1234.5&payee=Caf%C3%A9%20%26%20Bar"
        )
    }

    func testAFailedCardPaymentOpensAsANewTransaction() {
        XCTAssertEqual(
            CardPaymentLink.make(amount: "$4.50", merchant: " Café "),
            "app.tandemforactual://open/add-transaction?amount=4.50&payee=Caf%C3%A9"
        )
        XCTAssertEqual(CardPaymentLink.make(amount: "n/a", merchant: nil), "app.tandemforactual://open/add-transaction")
    }

    func testMissingOrUnusableValuesAreLeftOut() {
        XCTAssertEqual(QuickAddLink.make(amount: nil, payee: "  "), "app.tandemforactual://open/add-transaction")
        XCTAssertEqual(QuickAddLink.make(amount: .infinity, payee: nil), "app.tandemforactual://open/add-transaction")
        XCTAssertEqual(
            QuickAddLink.make(amount: 12, payee: nil),
            "app.tandemforactual://open/add-transaction?amount=12"
        )
    }

    func testMoveMoneyLinkCarriesCategoriesAndAmount() {
        XCTAssertEqual(
            MoveMoneyLink.make(amount: 12.5, fromCategory: "fun", toCategory: "car fund"),
            "app.tandemforactual://open/move-money?amount=12.5&from=fun&to=car%20fund"
        )
        XCTAssertEqual(
            MoveMoneyLink.make(amount: 0, fromCategory: nil, toCategory: ""),
            "app.tandemforactual://open/move-money"
        )
        XCTAssertEqual(
            MoveMoneyLink.make(amount: nil, fromCategory: nil, toCategory: "car"),
            "app.tandemforactual://open/move-money?to=car"
        )
    }

    func testOnlyStatementFilesAreTakenFromADrop() {
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/March.OFX")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/bank.csv")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/bank.tsv")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/card.qfx")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/old.qif")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/statement.xlsx")))
        XCTAssertTrue(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/camt.XML")))
        XCTAssertFalse(StatementDrop.accepts(URL(fileURLWithPath: "/tmp/photo.jpg")))
        XCTAssertFalse(StatementDrop.accepts(URL(string: "https://example.com/bank.csv")!))
    }
}
