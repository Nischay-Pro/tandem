package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.ui.core.state.forBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OutlookFieldsSaverTest {
    private val scope = SaverScope { true }

    @Test
    fun typedAssumptionsComeBackForTheirBudgetOnly() {
        val saver = outlookFieldsSaver(40).forBudget("household-budget")
        val fields = OutlookFields(null, 40)
        fields.spending = "42000.00"
        fields.returnRate = "6.50"
        val saved = with(saver) { scope.save(fields) }

        val back = saver.restore(saved!!)
        assertEquals("42000.00", back?.spending)
        assertEquals("6.50", back?.returnRate)
        assertNull(outlookFieldsSaver(40).forBudget("holiday-budget").restore(saved))
        assertNull(saver.restore(listOf("household-budget", listOf("65"))))
    }

    @Test
    fun resettingPutsEveryFieldBackToTheSavedOutlook() {
        val fields = OutlookFields(null, 40)
        fields.spending = "1.00"
        fields.resetTo(null)

        assertEquals(OutlookFields(null, 40).spending, fields.spending)
    }
}
