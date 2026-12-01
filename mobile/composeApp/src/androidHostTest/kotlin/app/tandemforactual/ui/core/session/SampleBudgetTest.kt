package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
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
        assertEquals("Sample budget", sampleBudgetName("demo-envelope"))
        assertEquals("Sample budget (tracking)", sampleBudgetName("demo-tracking"))
        assertEquals("Sample budget", sampleBudgetName("demo-older"))
        assertNull(sampleBudgetName("budget-1"))
    }

    @Test
    fun theSampleBudgetRefusesEditsWithItsOwnMessage() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.setReadOnlyMode(enabled = false)
        assertFalse(session.refuseWriteInReadOnlyMode())
        session.setReadOnlyMode(enabled = false, sample = true)
        assertTrue(session.refuseWriteInReadOnlyMode())
        assertEquals("The sample budget can’t be changed. Sign in to your own budget to make changes.", session.transactionWriteMessage)
        session.setReadOnlyMode(enabled = true)
        assertTrue(session.refuseWriteInReadOnlyMode())
        assertEquals("Read-only mode is on. Turn it off before changing this data.", session.transactionWriteMessage)
    }
}
