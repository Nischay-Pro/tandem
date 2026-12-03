package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class LoanPaymentTest {
    private fun record(
        type: String,
        id: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = type,
        recordId = id,
        remoteJson = json,
        remoteRevision = null,
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "1",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = Regex("\"name\":\"([^\"]+)\"").find(json)?.groupValues?.get(1),
    )

    @Test
    fun thePaymentSplitsAsTheScheduleFirstMonthPlusEscrow() {
        val payment = loanPayment(100_000, 1_200, 10_000, 2_500)!!
        assertEquals(LoanPayment(9_000, 1_000, 2_500), payment)
        assertEquals(12_500L, payment.totalMinor)
        assertEquals(0L, loanPayment(100_000, 1_200, 10_000, -5)!!.escrowMinor)
        assertNull(loanPayment(100_000, 2_400, 2_000, 0))
    }

    @Test
    fun theTransferGoesThroughTheLoansOwnPayee() {
        val payees =
            listOf(
                record("payee", "shop", """{"name":"Shop"}"""),
                record("payee", "to-loan", """{"name":"Transfer: Car loan","transfer_acct":"loan"}"""),
            )
        assertEquals("to-loan", transferPayeeFor(payees, "loan"))
        assertNull(transferPayeeFor(payees, "savings"))
    }

    @Test
    fun paymentsComeFromOpenOnBudgetAccountsOtherThanTheLoan() {
        val accounts =
            listOf(
                record("account", "checking", """{"name":"Checking"}"""),
                record("account", "loan", """{"name":"Car loan","offbudget":true}"""),
                record("account", "old", """{"name":"Old","closed":true}"""),
                record("account", "brokerage", """{"name":"Brokerage","offbudget":true}"""),
            )
        assertEquals(listOf("checking" to "Checking"), paymentSources(accounts, "loan"))
    }

    @Test
    fun aRetryAfterAPartlyRecordedPaymentOnlyMakesTheMissingWrites(): Unit =
        runBlocking {
            val payment = LoanPayment(9_000, 1_000, 2_500)
            val writes = mutableListOf<LoanPaymentStep>()
            var failInterest = true
            val write: suspend (LoanPaymentStep) -> Boolean = { step ->
                writes += step
                !(step == LoanPaymentStep.INTEREST && failInterest)
            }
            val first = LoanPaymentAttempt("checking", payment).continueWith(write)
            assertEquals(setOf(LoanPaymentStep.TRANSFER), first.done)
            assertFalse(first.complete)
            failInterest = false
            val second = first.continueWith(write)
            assertTrue(second.complete)
            assertEquals(
                listOf(LoanPaymentStep.TRANSFER, LoanPaymentStep.INTEREST, LoanPaymentStep.INTEREST, LoanPaymentStep.ESCROW),
                writes,
            )
            assertEquals(listOf(LoanPaymentStep.TRANSFER), LoanPayment(9_000, 0, 0).steps())
        }

    @Test
    fun aPartlyRecordedPaymentOutlivesTheSheetUntilItIsComplete() {
        val payment = LoanPayment(9_000, 1_000, 0)
        val fresh = LoanPaymentAttempt("checking", payment)
        assertEquals(fresh, PendingLoanPayments.start("budget", "loan", fresh))
        assertTrue(PendingLoanPayments.isRunning("budget", "loan"))
        assertNull(PendingLoanPayments.start("budget", "loan", fresh))
        val partly = fresh.copy(done = setOf(LoanPaymentStep.TRANSFER))
        PendingLoanPayments.finish("budget", "loan", partly)
        assertFalse(PendingLoanPayments.isRunning("budget", "loan"))
        assertEquals(partly, PendingLoanPayments.attempt("budget", "loan"))
        assertNull(PendingLoanPayments.attempt("other", "loan"))
        assertEquals(partly, PendingLoanPayments.start("budget", "loan", LoanPaymentAttempt("savings", payment)))
        PendingLoanPayments.finish("budget", "loan", partly.copy(done = setOf(LoanPaymentStep.TRANSFER, LoanPaymentStep.INTEREST)))
        assertNull(PendingLoanPayments.attempt("budget", "loan"))
        PendingLoanPayments.start("budget", "loan", fresh)
        PendingLoanPayments.finish("budget", "loan", fresh)
        assertNull(PendingLoanPayments.attempt("budget", "loan"))
    }
}
