package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.state.LiveAccountSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class RunningBalanceTest {
    @Test
    fun eachRowShowsTheBalanceRightAfterIt() {
        assertEquals(listOf(1_000L, 1_200L, 700L), runningBalances(listOf(-200L, 500L, -300L), 1_000))
        assertEquals(emptyList(), runningBalances(emptyList(), 1_000))
    }

    @Test
    fun aFutureDatedRowIsAlreadyInTheBalanceAsInActual() {
        assertEquals(listOf(50_000L, 100_000L, 101_000L), runningBalances(listOf(-50_000L, -1_000L, 2_000L), 50_000))
    }

    private fun account(
        id: String,
        balance: Long?,
        onDevice: Boolean,
        closed: Boolean = false,
    ) = LiveAccountSummary(id, id, balance, AccountKind.BANK, false, closed, balanceOnDevice = onDevice)

    @Test
    fun theRegisterEndsOnTheDeviceBalanceAlsoForAClosedAccountAndShowsNoneBeforeItIsRead() {
        val accounts = listOf(account("open", -271_000, true), account("old", 500, true, closed = true), account("early", -1_000, false))

        assertEquals(-271_000L, registerBalanceNow(accounts, "open"))
        assertEquals(500L, registerBalanceNow(accounts, "old"))
        assertEquals(null, registerBalanceNow(accounts, "early"))
        assertEquals(null, registerBalanceNow(accounts, "missing"))
    }

    private fun row(
        id: String,
        amount: Long,
        parts: List<String>? = null,
    ) = ActivitySearchRecord("Shop", null, "Checking", null, "Food", null, "", "2026-12-01", amount, recordId = id, splitPartIds = parts)

    @Test
    fun aSplitWhosePartsDontAddUpTakesItsOwnTotalOffOnceAtItsLastLine() {
        val split = row("split", -3_000, listOf("a", "b"))
        val rows = listOf(row("plain", -500), row("a", -1_900), row("b", -600), row("old", -100))
        val steps = registerSteps(rows, rows + split)
        assertEquals(listOf(-500L, 0L, -3_000L, -100L), steps)
        assertEquals(listOf(10_000L, 10_500L, 10_500L, 13_500L), runningBalances(steps, 10_000))
        assertEquals(10_000 + 500 + 3_000 + 100L, runningBalances(steps, 10_000).last() - steps.last())
    }
}
