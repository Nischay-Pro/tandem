package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.session_read_only_sample
import app.tandemforactual.ui.generated.resources.session_sample_budget_envelope
import app.tandemforactual.ui.generated.resources.session_sample_budget_tracking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SampleBudgetTest {
    @Test
    fun sampleBudgetsHaveTheirOwnNames() {
        assertEquals("demo-envelope", SampleBudget.ENVELOPE.budgetId)
        assertEquals(Res.string.session_sample_budget_envelope, sampleBudgetName("demo-envelope"))
        assertEquals(Res.string.session_sample_budget_tracking, sampleBudgetName("demo-tracking"))
        assertEquals(Res.string.session_sample_budget_envelope, sampleBudgetName("demo-older"))
        assertNull(sampleBudgetName("budget-1"))
    }

    @Test
    fun theSampleBudgetRefusesEditsWithItsOwnMessage() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.setReadOnlyMode(enabled = false)
        assertFalse(session.refuseWriteInReadOnlyMode())
        session.setReadOnlyMode(enabled = false, sample = true)
        assertTrue(session.refuseWriteInReadOnlyMode())
        assertEquals(uiText(Res.string.session_read_only_sample), session.transactionWriteMessage)
        session.setReadOnlyMode(enabled = true)
        assertTrue(session.refuseWriteInReadOnlyMode())
        assertEquals(uiText(Res.string.session_read_only_mode), session.transactionWriteMessage)
    }
}
