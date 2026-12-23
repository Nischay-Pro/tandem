package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first

/**
 * Edits to one transaction made while an earlier one is on its way each count from what the earlier one leaves, so the
 * months count every edit once, before and after Actual takes the first.
 */
class WaitingTransactionChainTest {
    @Test
    fun editsMadeWhileTheFirstUploadsCountEachChangeOnce() =
        chain(
            edit("first", amount = -3_000L, status = "sending", at = 2L),
            edit("second", amount = -5_000L, at = 3L),
            edit("third", amount = -6_000L, at = 4L),
        ) { activity -> assertEquals(food(-5_000L), activity) }

    @Test
    fun aDeleteAfterAnEditTakesBackTheWholeTransaction() =
        chain(
            edit("first", amount = -3_000L, status = "sending", at = 2L),
            edit("gone", amount = null, at = 3L),
        ) { activity -> assertEquals(food(1_000L), activity) }

    @Test
    fun anEditAfterOneActualHasTakenCountsFromThatOneUntilTheMonthsHaveIt() =
        chain(
            edit("first", amount = -3_000L, status = "committed", at = 2L, applied = 4L, updated = 4L),
            edit("second", amount = -5_000L, at = 3L),
        ) { activity -> assertEquals(food(-4_000L), activity) }

    @Test
    fun anEditMadeAfterAnOlderOneSyncedCountsFromItsOwnBase() =
        chain(
            edit("old", amount = -3_000L, status = "committed", at = 0L, applied = 0L, updated = 0L),
            edit("new", amount = -5_000L, at = 3L),
        ) { activity -> assertEquals(food(-4_000L), activity) }

    @Test
    fun anEditWaitingAcrossAPullCountsFromWhatThatPullBrought() =
        chain(
            edit("move", amount = -1_000L, at = 2L).copy(optimisticJson = transaction(-1_000L, "fun")),
            synced = transaction(-1_500L),
        ) { activity -> assertEquals(WaitingActivity(mapOf("2026-11" to mapOf("food" to 1_500L, "fun" to -1_500L))), activity) }

    @Test
    fun aCategoryAnEditClearsIsClearedOnWhatAPullBrought() =
        chain(
            edit("clear", amount = -1_000L, at = 2L).copy(optimisticJson = transaction(-1_000L).replace(""""category":"food",""", "")),
            synced = transaction(-1_500L),
        ) { activity -> assertEquals(food(1_500L), activity) }

    private fun chain(
        vararg writes: OutboxOperationEntity,
        synced: String = ORIGINAL,
        check: (WaitingActivity) -> Unit,
    ) = withStoredBudget(
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
            storedRecord("transaction", "t", synced),
        ),
    ) { repository ->
        val outbox = repository.database.outboxDao()
        writes.forEach { outbox.put(it) }
        check(repository.waitingActivityTotal("budget"))
        assertEquals(repository.waitingActivityTotal("budget"), repository.observeWaitingActivity("budget").first())
    }

    private fun edit(
        id: String,
        amount: Long?,
        status: String = "queued",
        at: Long,
        applied: Long? = null,
        updated: Long = at,
    ) = OutboxOperationEntity(
        operationId = "op-$id",
        idempotencyKey = "key-$id",
        budgetId = "budget",
        recordType = "transaction",
        recordId = "t",
        action = if (amount == null) "DELETE" else "UPDATE",
        baseRevision = "r-t",
        baseSnapshotJson = ORIGINAL,
        patchJson = "{}",
        optimisticJson = amount?.let { transaction(it) },
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = "server-$id".takeIf { status == "committed" },
        lastErrorCode = null,
        createdAtEpochMs = at,
        updatedAtEpochMs = updated,
        appliedAtEpochMs = applied,
    )

    private fun food(amount: Long) = WaitingActivity(mapOf("2026-11" to mapOf("food" to amount)))

    private companion object {
        fun transaction(
            amount: Long,
            category: String = "food",
        ) = """{"id":"t","date":"2026-11-10","account":"checking","category":"$category","amount":$amount}"""

        val ORIGINAL = transaction(-1_000L)
    }
}
