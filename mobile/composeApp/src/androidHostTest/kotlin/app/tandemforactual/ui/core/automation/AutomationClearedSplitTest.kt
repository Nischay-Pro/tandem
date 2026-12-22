package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutomationClearedSplitTest {
    private val split =
        """{"id":"split","account":"checking","amount":-10,"isParent":true,"subtransactions":[{"id":"a"},{"id":"b"}]}"""

    private fun part(id: String) = """{"id":"$id","account":"checking","amount":-5,"isChild":true,"parentId":"split"}"""

    @Test
    fun aSplitIsMarkedClearedUnlessOneOfItsPartsIsWaitingToBeDeleted() {
        val database = newDatabase()
        try {
            runBlocking {
                val repository =
                    seedOwnedBudget(
                        database,
                        listOf(cachedRecord("transaction", "split", "r1", split)) +
                            listOf("a", "b").map { cachedRecord("transaction", it, "r1", part(it)) },
                    )
                val recategorize =
                    LocalWriteRequest(
                        operationId = "edit",
                        idempotencyKey = "edit",
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "a",
                        action = LocalWriteAction.UPDATE,
                        baseRevision = "r1",
                        baseSnapshotJson = part("a"),
                        patchJson = """{"category":"food"}""",
                        optimisticJson = part("a"),
                        createdAtEpochMs = NOW,
                        optimisticProjection = LocalRecordProjection("2026-11-02", "checking", "food", null, -5L, null),
                    )
                repository.enqueueWrite(recategorize)
                assertTrue(markAutomatedTransactionCleared(database, BUDGET, "split", NOW))
                repository.readPendingWrites(BUDGET).forEach { repository.discardWrite(it.operationId) }

                repository.enqueueWrite(
                    recategorize.copy(
                        operationId = "delete",
                        idempotencyKey = "delete",
                        action = LocalWriteAction.DELETE,
                        patchJson = "{}",
                        optimisticJson = null,
                        optimisticProjection = null,
                    ),
                )
                val refused =
                    assertFailsWith<AutomationException> { markAutomatedTransactionCleared(database, BUDGET, "split", NOW) }
                assertEquals(AutomationErrorCode.CLEARED, refused.code)
            }
        } finally {
            database.close()
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val NOW = 1_000L
    }
}
