package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.SignFlipReason
import app.tandemforactual.data.actual.SignVerdict
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.signCheckAccounts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

private const val WORKERS = 4
private const val ROUNDS = 10_000

class SignCheckFlagsTest {
    private fun finding(
        accountId: String,
        newestDate: String = "2026-11-20",
    ) = SignCheckFinding(accountId, SignVerdict(SignFlipReason.CARD_SPENDING_POSITIVE, 5, 5), listOf("t"), newestDate)

    @Test
    fun theFirstCheckMarksAccountsWithoutReportingThem() {
        val flags = SignCheckFlags()
        flags.update("budget", listOf(finding("card")))
        assertEquals(setOf("card"), flags.state.value.flagged("budget"))
        assertEquals(emptyList(), flags.state.value.reported("budget"))
        assertEquals(emptySet(), flags.state.value.flagged("other"))
    }

    @Test
    fun newlyReversedImportsAreReportedUntilResolvedOrClosed() {
        val flags = SignCheckFlags()
        flags.update("budget", emptyList())
        flags.update("budget", listOf(finding("card"), finding("visa")))
        assertEquals(listOf("card", "visa"), flags.state.value.reported("budget"))
        assertEquals(emptyList(), flags.state.value.reported("other"))
        flags.put("budget", "card", null)
        assertEquals(setOf("visa"), flags.state.value.flagged("budget"))
        assertEquals(listOf("visa"), flags.state.value.reported("budget"))
        flags.dismissReport("budget")
        assertEquals(emptyList(), flags.state.value.reported("budget"))
        assertEquals(setOf("visa"), flags.state.value.flagged("budget"))
    }

    @Test
    fun importsAlreadySeenAreNotReportedAgainButNewerOnesAre() {
        val flags = SignCheckFlags()
        flags.update("budget", emptyList())
        flags.put("budget", "card", finding("card"))
        flags.update("budget", listOf(finding("card")))
        assertEquals(emptyList(), flags.state.value.reported("budget"))
        flags.put("budget", "card", null)
        flags.update("budget", listOf(finding("card")))
        assertEquals(emptyList(), flags.state.value.reported("budget"))
        flags.update("budget", listOf(finding("card", "2026-11-21")))
        assertEquals(listOf("card"), flags.state.value.reported("budget"))
        flags.update("budget", emptyList())
        assertEquals(emptyList(), flags.state.value.reported("budget"))
        flags.update("budget", listOf(finding("card", "2026-11-21")))
        assertEquals(emptyList(), flags.state.value.reported("budget"))
    }

    @Test
    fun anotherBudgetStartsFreshAndIgnoresStaleUpdates() {
        val flags = SignCheckFlags()
        flags.update("budget", emptyList())
        flags.update("budget", listOf(finding("card")))
        flags.update("next", listOf(finding("card")))
        assertEquals(emptyList(), flags.state.value.reported("next"))
        flags.put("budget", "card", null)
        flags.dismissReport("budget")
        assertEquals(setOf("card"), flags.state.value.flagged("next"))
    }

    @Test
    fun concurrentPutsFromSeveralThreadsKeepEveryChange(): Unit =
        runBlocking {
            val flags = SignCheckFlags()
            flags.update("budget", emptyList())
            List(WORKERS) { worker ->
                async(Dispatchers.Default) {
                    repeat(ROUNDS) {
                        flags.put("budget", "card-$worker", finding("card-$worker"))
                        assertTrue("card-$worker" in flags.state.value.flagged("budget"))
                        flags.put("budget", "card-$worker", null)
                    }
                }
            }.awaitAll()

            assertEquals(emptySet(), flags.state.value.flagged("budget"))
            assertEquals(List(WORKERS) { "card-$it" }.toSet(), flags.state.value.seen.keys)
        }

    @Test
    fun onlyOpenAccountsAreCheckedAndCardsAreKnownByKindOrTerms() {
        val accounts =
            listOf(
                LiveAccountSummary("visa", "Visa", -100, AccountKind.CREDIT_CARD, false),
                LiveAccountSummary("store", "Store", -100, AccountKind.OTHER, false),
                LiveAccountSummary("checking", "Checking", 100, AccountKind.BANK, false),
                LiveAccountSummary("old", "Old", 0, AccountKind.CREDIT_CARD, false, closed = true),
            )
        assertEquals(
            mapOf("visa" to true, "store" to true, "checking" to false),
            signCheckAccounts(accounts, listOf(DebtTerms("t", "store", kind = DebtKind.CARD))),
        )
    }
}
