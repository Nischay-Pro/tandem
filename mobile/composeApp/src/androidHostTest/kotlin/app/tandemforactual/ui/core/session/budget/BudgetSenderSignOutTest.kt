package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.ui.core.BUDGET_GROUP_ORDER_SCOPE
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.finishErasing
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.core.session.transactions.OFFLINE_BUDGET
import app.tandemforactual.ui.core.session.transactions.OFFLINE_WAIT_MILLIS
import app.tandemforactual.ui.core.session.transactions.OfflineDevice
import app.tandemforactual.ui.core.session.transactions.onOfflineDevice
import app.tandemforactual.ui.core.session.withSynchronizationLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A sign-out, refused or not, never leaves the session without its sender. */
@RunWith(RobolectricTestRunner::class)
class BudgetSenderSignOutTest {
    private val server = EncryptedActualServer()

    @Test
    fun aReorderHeldThroughARefusedSignOutAndALaterChangeAreSentOnceInOrder() =
        withGroups { device, home, living ->
            val sender = launch(Dispatchers.Default) { device.session.budgetQueue.processQueuedBudgetReorders() }
            val before = server.received().size
            assertTrue(device.moveFirst(living, home))
            settle()

            device.refusedSignOut()
            assertTrue(device.session.budgetEdits.setBudgetCategoryGroupNote(OFFLINE_BUDGET, home, "Rent", SEALED_COPY_PASSWORD))

            device.awaitQueueSent()
            assertEquals(listOf("category_groups.sort_order", "notes.note"), server.received().drop(before))
            sender.cancelAndJoin()
        }

    @Test
    fun aSenderStartedDuringARefusedSignOutSendsAfterIt() =
        withGroups { device, home, _ ->
            assertTrue(device.session.budgetEdits.setBudgetCategoryGroupNote(OFFLINE_BUDGET, home, "Rent", SEALED_COPY_PASSWORD))
            var sender = launch {}

            device.refusedSignOut {
                sender = launch(Dispatchers.Default) { device.session.budgetQueue.processQueuedBudgetReorders() }
            }

            device.awaitQueueSent()
            sender.cancelAndJoin()
        }

    /** A sync that came up during the sign-out ends quietly: thrown into a sender, the erasure would end it for good. */
    @Test
    fun aSyncThatWaitedOutASignOutEndsWithoutFailing() =
        withGroups { device, _, _ ->
            val turn = CompletableDeferred<Unit>()
            val taken = CompletableDeferred<Unit>()
            val holding =
                launch(Dispatchers.Default) {
                    device.session.withSynchronizationLock {
                        taken.complete(Unit)
                        turn.await()
                    }
                }
            taken.await()
            val syncing = async(Dispatchers.Default) { device.session.synchronize(OFFLINE_BUDGET, SEALED_COPY_PASSWORD) }
            delay(SETTLE_MILLIS)
            val queue = device.session.budgetQueue
            queue.budgetQueueRestoreMutex.lock()
            // Signing out as the screen does it, which ends with the erase.
            val signingOut =
                async(Dispatchers.Default) {
                    device.session.signOutAndClearLocalData { device.session.finishErasing(emptyMap()) }
                }
            device.awaitUntil { device.session.isSigningOut }
            turn.complete(Unit)
            holding.join()
            delay(SETTLE_MILLIS)
            queue.budgetQueueRestoreMutex.unlock()

            assertTrue(signingOut.await())
            syncing.join()
            assertFalse(syncing.isCancelled)
            assertNull(syncing.await())
        }

    private suspend fun OfflineDevice.moveFirst(
        moved: String,
        other: String,
    ): Boolean =
        session.budgetQueue.enqueueBudgetReorder(
            OFFLINE_BUDGET,
            BUDGET_GROUP_ORDER_SCOPE,
            BudgetReorderKind.CATEGORY_GROUP,
            moved,
            other,
            listOf(moved, other),
            SEALED_COPY_PASSWORD,
            baseOrder = listOf(other, moved),
        )

    /** Holds the sign-out's check for waiting changes, so the sender sees it under way before it is refused. */
    private suspend fun OfflineDevice.refusedSignOut(whileUnderWay: () -> Unit = {}) =
        coroutineScope {
            val queue = session.budgetQueue
            queue.budgetQueueRestoreMutex.lock()
            val signingOut = async(Dispatchers.Default) { session.signOutAndClearLocalData() }
            awaitUntil { session.isSigningOut }
            whileUnderWay()
            settle()
            queue.budgetQueueRestoreMutex.unlock()
            assertFalse(signingOut.await())
            settle()
        }

    private suspend fun settle() {
        Snapshot.sendApplyNotifications()
        delay(SETTLE_MILLIS)
    }

    private suspend fun OfflineDevice.awaitQueueSent() =
        withTimeout(OFFLINE_WAIT_MILLIS) {
            val queue = session.budgetQueue
            while (queue.budgetReorderQueue.moves.isNotEmpty() || session.isSyncing) {
                Snapshot.sendApplyNotifications()
                delay(10)
            }
        }

    private fun withGroups(work: suspend CoroutineScope.(OfflineDevice, String, String) -> Unit) =
        runBlocking {
            onOfflineDevice(server) { device ->
                val password = SEALED_COPY_PASSWORD
                val home = device.api.createBudgetCategoryGroup(OFFLINE_BUDGET, "Home", false, password, "home")
                val living = device.api.createBudgetCategoryGroup(OFFLINE_BUDGET, "Living", false, password, "living")
                device.session.synchronize(OFFLINE_BUDGET, password)
                coroutineScope { work(device, home, living) }
            }
        }

    private companion object {
        const val SETTLE_MILLIS = 300L
    }
}
