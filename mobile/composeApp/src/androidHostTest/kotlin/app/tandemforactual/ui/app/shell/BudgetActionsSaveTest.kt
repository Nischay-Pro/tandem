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

    @Test
    fun aSecondSaveTapBeforeTheFirstStartsIsIgnored() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val job = Job()
        val dispatcher = HeldDispatcher()
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val haptics = TandemHaptics(NoHaptics, enabled = true)
        val actions = BudgetActions(AppState(), session, navigation, CoroutineScope(job + dispatcher), haptics)

        actions.createTransaction(confirmedFutureDate = null, addAnother = false)
        assertTrue(session.isSavingTransaction)
        actions.createTransaction(confirmedFutureDate = null, addAnother = false)
        assertEquals(1, job.children.count())

        job.cancel()
        dispatcher.held.forEach(Runnable::run)
        assertFalse(session.isSavingTransaction)
    }
}
