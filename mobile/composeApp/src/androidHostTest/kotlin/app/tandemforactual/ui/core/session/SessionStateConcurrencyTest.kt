package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.UNDO_NOTICE_STACK_LIMIT
import app.tandemforactual.ui.core.format.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ROUNDS = 20_000
private const val ERASED_BUDGETS = 200
private const val KEYRING_WRITERS = 3

@RunWith(RobolectricTestRunner::class)
class SessionStateConcurrencyTest {
    @Test
    fun concurrentPushesAndDismissesNeitherLoseNorRestoreNotices(): Unit =
        runBlocking {
            val transactions = TandemMobileSession(TandemApiClient(), null, { 0L }).transactions
            val ids =
                List(UNDO_NOTICE_STACK_LIMIT) { worker ->
                    async(Dispatchers.Default) {
                        List(ROUNDS) {
                            var id = 0L
                            transactions.pushUndoNotice { noticeId ->
                                id = noticeId
                                UndoNotice(noticeId, "Worker $worker".asUiText(), "budget-1", emptySet())
                            }
                            assertTrue(transactions.undoNotices.any { notice -> notice.id == id })
                            transactions.dismissUndoNotice(id)
                            id
                        }
                    }
                }.awaitAll().flatten()

            assertEquals(UNDO_NOTICE_STACK_LIMIT * ROUNDS, ids.toSet().size)
            assertEquals(emptyList(), transactions.undoNotices)
        }

    @Test
    fun concurrentErasesForgetEveryCachedBudget(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })
            val budgetIds = List(ERASED_BUDGETS) { "budget-$it" }
            session.cachedBudgets = budgetIds.map { BudgetCatalogItem(it, it, isEncrypted = false) }

            budgetIds.map { budgetId -> async(Dispatchers.Default) { session.eraseBudgetFromDevice(budgetId, null) } }.awaitAll()

            assertEquals(emptyList(), session.cachedBudgets)
        }

    @Test
    fun concurrentKeyringWritesCountEveryWrite(): Unit =
        runBlocking {
            val writes = KeyringWrites()
            writes.written("budget-1")
            writes.written("budget-2")

            val writers = List(KEYRING_WRITERS) { async(Dispatchers.Default) { repeat(ROUNDS) { writes.written("budget-1") } } }
            val forgetters = async(Dispatchers.Default) { repeat(ROUNDS) { writes.allWritten() } }
            (writers + forgetters).awaitAll()

            assertEquals(mapOf("budget-1" to 1 + KEYRING_WRITERS * ROUNDS + ROUNDS, "budget-2" to 1 + ROUNDS), writes.versions.value)
        }
}
