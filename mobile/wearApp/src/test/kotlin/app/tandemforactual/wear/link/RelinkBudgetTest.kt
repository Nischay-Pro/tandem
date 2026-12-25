package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.LostEntries
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.data.WatchStore
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RelinkBudgetTest {
    private val context = RuntimeEnvironment.getApplication()
    private val own = context.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE)

    @Before
    fun clean() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor {}.build())
        WatchLink.environment =
            LinkEnvironment(
                keys = { WatchLinkStore(context.getSharedPreferences("no-link", Context.MODE_PRIVATE), PlainWrapper()) },
                transport = { _, _ -> throw IOException("no phone") },
            )
        WatchStore.load(context).restoreFrom(own)
        WatchStore.linked(1_000L)
        WatchStore.unlinkLosses.dismiss()
        WatchStore.refusals.dismiss()
        WatchStore.updateQueue { it.copy(items = emptyList()) }
    }

    private fun entry(
        id: String,
        tag: String?,
    ) = WatchQuickAdd(id, -500, null, null, 0, tag)

    private fun summaryOf(tag: String?) = summaryNamed("Home").copy(budgetTag = tag)

    private fun waitingThenLinkedAgain(vararg entries: WatchQuickAdd) {
        entries.forEach { added -> WatchStore.updateQueue { it.enqueue(added) } }
        WatchStore.linkAgain()
        WatchStore.linked(2_000L)
    }

    @Test
    fun entriesStayAfterLinkingAgainWhenTheFirstSummaryIsTheSameBudget() {
        waitingThenLinkedAgain(entry("a", "budget-a"))

        assertEquals(1, WatchStore.queue.value.items.size)
        WatchStore.saveSummary(summaryOf("budget-a"), null)

        assertEquals(
            listOf("a"),
            WatchStore.queue.value.items
                .map { it.entry.entryId },
        )
        assertEquals(null, WatchStore.unlinkLosses.lost.value)
    }

    @Test
    fun entriesForAnotherBudgetOrWithoutATagAreCountedAsNotAdded() {
        waitingThenLinkedAgain(entry("a", "budget-a"), entry("old", null))

        WatchStore.saveSummary(summaryOf("budget-b"), null)

        assertTrue(
            WatchStore.queue.value.items
                .isEmpty(),
        )
        assertEquals(LostEntries(2, maybeSent = false), WatchStore.unlinkLosses.lost.value)
    }

    @Test
    fun theDecisionWaitsForTheFirstSummaryAndSurvivesARestart() {
        waitingThenLinkedAgain(entry("a", "budget-a"), entry("b", "budget-b"))

        WatchStore.restoreFrom(own)
        WatchStore.saveSummary(summaryOf("budget-a"), null)

        assertEquals(
            listOf("a"),
            WatchStore.queue.value.items
                .map { it.entry.entryId },
        )
        assertEquals(LostEntries(1, maybeSent = false), WatchStore.unlinkLosses.lost.value)
        WatchStore.restoreFrom(own)
        WatchStore.saveSummary(summaryOf("budget-b"), null)
        assertEquals(
            listOf("a"),
            WatchStore.queue.value.items
                .map { it.entry.entryId },
        )
    }

    @Test
    fun aFreshPairingAfterAnUnlinkKeepsNothing() {
        WatchStore.updateQueue { it.enqueue(entry("a", "budget-a")) }
        WatchStore.unlinked()

        WatchStore.linked(2_000L)
        WatchStore.saveSummary(summaryOf("budget-a"), null)

        assertTrue(
            WatchStore.queue.value.items
                .isEmpty(),
        )
        assertEquals(LostEntries(1, maybeSent = false), WatchStore.unlinkLosses.lost.value)
    }

    @Test
    fun anEntryAddedWhileTheLinkMustBeRenewedSaysItIsOnlyKeptForTheSameBudget() =
        runTest {
            WatchStore.linkAgain()

            val delivery = QuickAdds.add(context, -500, null, null, "budget-a")

            assertEquals(QuickAddDelivery.HELD, delivery)
            assertEquals(LinkStatus.LINK_AGAIN, WatchStore.linkStatus.value)
        }

    @Test
    fun anEntryTheOpenBudgetRefusesIsDroppedAndTheWatchShowsTheReason() =
        runTest {
            val phone = TestPhone(this).apply { WatchLink.environment = environment(context) { 3_000L } }
            phone.pairWatch(context)
            phone.summary = summaryOf("budget-b")
            WatchStore.updateQueue { it.enqueue(entry("a", "budget-a")) }

            WatchLink.pull(context, force = true)

            assertTrue(phone.added.isEmpty())
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
            assertEquals(listOf("Not added: another budget is open here."), WatchStore.refusals.messages.value)
        }

    @Test
    fun aPhoneThatSendsNoBudgetTagStillTakesEntriesFromANewWatch() =
        runTest {
            val phone = TestPhone(this).apply { WatchLink.environment = environment(context) { 3_000L } }
            phone.pairWatch(context)
            WatchStore.updateQueue { it.enqueue(entry("a", "budget-a")) }

            WatchLink.pull(context, force = true)

            assertEquals(listOf("a"), phone.added)
        }

    @Test
    fun anEntryBeforeAnySummaryIsTurnedDownInsteadOfGoingOutWithoutABudgetTag() =
        runTest {
            WatchStore.saveSummary(null as WatchSummary?, null)

            val delivery = QuickAdds.add(context, -500, null, null, null)

            assertEquals(QuickAddDelivery.NOT_READY, delivery)
            assertTrue(
                WatchStore.queue.value.items
                    .isEmpty(),
            )
        }

    @Test
    fun anEntryAfterASummaryWithoutATagStillGoesOutForAnOldPhone() =
        runTest {
            WatchStore.saveSummary(summaryOf(null), null)

            val delivery = QuickAdds.add(context, -500, null, null, null)

            assertEquals(QuickAddDelivery.SAVED, delivery)
        }
}
