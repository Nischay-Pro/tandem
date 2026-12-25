package app.tandemforactual.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickAddQueueTest {
    private fun entry(id: String) = WatchQuickAdd(id, -500, null, null, 0)

    @Test
    fun anEntryIsQueuedOnceHoweverOftenItIsAdded() {
        val queue = QuickAddQueue().enqueue(entry("a")).enqueue(entry("a")).enqueue(entry("b"))

        assertEquals(listOf("a", "b"), queue.due(0).map { it.entryId })
    }

    @Test
    fun anUnansweredEntryWaitsLongerEachTime() {
        val once = QuickAddQueue().enqueue(entry("a")).sent("a", nowEpochMs = 1_000)
        val twice = once.sent("a", nowEpochMs = 20_000)

        assertTrue(once.due(1_000 + 14_999).isEmpty())
        assertEquals(1, once.due(1_000 + 15_000).size)
        assertEquals(20_000 + 30_000, twice.nextAttemptAt())
        assertEquals(30L * 60 * 1000, QuickAddQueue.backoffMs(40))
    }

    @Test
    fun anAnswerFromThePhoneClearsTheEntry() {
        val queue = QuickAddQueue().enqueue(entry("a")).enqueue(entry("b"))

        val added = queue.resolved(WatchQuickAddResult("a", WatchQuickAddStatus.ADDED))
        val repeated = added.resolved(WatchQuickAddResult("b", WatchQuickAddStatus.REPEATED))

        assertEquals(listOf("b"), added.items.map { it.entry.entryId })
        assertTrue(repeated.items.isEmpty())
    }

    @Test
    fun aLockedBudgetHoldsTheEntryUntilItOpens() {
        val locked = QuickAddQueue().enqueue(entry("a")).resolved(WatchQuickAddResult("a", WatchQuickAddStatus.LOCKED))

        assertTrue(locked.due(Long.MAX_VALUE).isEmpty())
        assertNull(locked.nextAttemptAt())
        assertEquals(listOf("a"), locked.unlocked().due(0).map { it.entryId })
    }

    @Test
    fun theQueueSurvivesBeingStored() {
        val queue = QuickAddQueue().enqueue(entry("a")).sent("a", 5)

        assertEquals(queue.items, WatchCodec.decodeQueue(WatchCodec.encodeQueue(queue.items)))
        assertTrue(WatchCodec.decodeQueue("garbage").isEmpty())
        assertTrue(WatchCodec.decodeQueue(null).isEmpty())
    }

    @Test
    fun anEntryKeepsTheBudgetTagItWasEnteredUnderAndAnOldOneHasNone() {
        val tagged = WatchQuickAdd("a", -500, null, null, 0, budgetTag = "tag-1")
        val stored = WatchCodec.decodeQueue(WatchCodec.encodeQueue(QuickAddQueue().enqueue(tagged).items))
        val old = WatchCodec.decodeQueue("""[{"e":{"id":"b","a":-500,"at":0}}]""")

        assertEquals("tag-1", stored.single().entry.budgetTag)
        assertEquals(null, old.single().entry.budgetTag)
    }

    @Test
    fun aQueueIsSplitByTheBudgetTheEntriesWereEnteredUnder() {
        val queue =
            QuickAddQueue()
                .enqueue(WatchQuickAdd("a", -500, null, null, 0, budgetTag = "tag-1"))
                .enqueue(WatchQuickAdd("b", -500, null, null, 0, budgetTag = "tag-2"))
                .enqueue(entry("c"))

        assertEquals(listOf("a"), queue.forBudget("tag-1").items.map { it.entry.entryId })
        assertEquals(listOf("b", "c"), queue.notForBudget("tag-1").items.map { it.entry.entryId })
        assertTrue(queue.forBudget(null).items.isEmpty())
        assertEquals(listOf("a", "b", "c"), queue.notForBudget(null).items.map { it.entry.entryId })
    }

    @Test
    fun aFullQueueKeepsEveryUnsentEntry() {
        val full = (1..QuickAddQueue.MAX_ITEMS).fold(QuickAddQueue()) { acc, index -> acc.enqueue(entry("e$index")) }

        assertTrue(full.isFull)
        assertEquals(full, full.enqueue(entry("late")))
        assertEquals(
            "e1",
            full.items
                .first()
                .entry.entryId,
        )
        assertFalse(full.resolved(WatchQuickAddResult("e1", WatchQuickAddStatus.ADDED)).isFull)
    }

    @Test
    fun entriesHeldForAnUnlockAreCountedAndSentAgainOnRequest() {
        val queue =
            QuickAddQueue()
                .enqueue(entry("a"))
                .enqueue(entry("b"))
                .sent("b", nowEpochMs = 1_000)
                .resolved(WatchQuickAddResult("a", WatchQuickAddStatus.LOCKED, "Unlock the budget in Tandem once"))

        assertEquals(1, queue.waitingForUnlock)
        assertEquals("Unlock the budget in Tandem once", queue.unlockReason)
        assertTrue(queue.due(1_000).isEmpty())

        val now = queue.unlocked()
        assertEquals(0, now.waitingForUnlock)
        assertEquals(listOf("a", "b"), now.due(1_000).map { it.entryId })
    }
}
