package app.tandemforactual.ui.app.shell

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.TandemHaptics
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetActionsSaveTest {
    private class HeldDispatcher : CoroutineDispatcher() {
        val held = mutableListOf<Runnable>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            held += block
        }
    }

    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val job = Job()
    private val dispatcher = HeldDispatcher()

    private fun actions(state: AppState = AppState()): BudgetActions {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        return BudgetActions(state, session, navigation, CoroutineScope(job + dispatcher), TandemHaptics(NoHaptics, enabled = true))
    }

    @Test
    fun aSecondSaveTapBeforeTheFirstStartsIsIgnored() {
        val actions = actions()

        actions.createTransaction(confirmedFutureDate = null, addAnother = false)
        assertTrue(session.isSavingTransaction)
        actions.createTransaction(confirmedFutureDate = null, addAnother = false)
        assertEquals(1, job.children.count())

        job.cancel()
        dispatcher.held.forEach(Runnable::run)
        assertFalse(session.isSavingTransaction)
    }

    @Test
    fun aSecondDeleteTapBeforeTheFirstStartsIsIgnored() {
        val actions = actions(AppState().apply { selectedTransactionRecordId = "t1" })
        val results = mutableListOf<Boolean>()

        actions.deleteTransaction { results += it }
        assertTrue(session.isSavingTransaction)
        actions.deleteTransaction { results += it }
        assertEquals(listOf(false), results)
        assertEquals(1, job.children.count())

        job.cancel()
        dispatcher.held.forEach(Runnable::run)
        assertFalse(session.isSavingTransaction)
    }

    private fun pendingWriteActions() = PendingWriteActions(AppState(), session, CoroutineScope(job + dispatcher))

    @Test
    fun aPendingWriteActionIgnoresMoreTapsUntilItFinishes() {
        val first = pendingWriteActions()

        first.retryUncertainWrite("op1")
        pendingWriteActions().discardWrite("op1")
        pendingWriteActions().retryUncertainWrite("op1")
        assertTrue(session.conflicts.writeInFlight)
        assertEquals(1, job.children.count())

        job.cancel()
        dispatcher.held.forEach(Runnable::run)
        assertFalse(session.conflicts.writeInFlight)
    }
}
