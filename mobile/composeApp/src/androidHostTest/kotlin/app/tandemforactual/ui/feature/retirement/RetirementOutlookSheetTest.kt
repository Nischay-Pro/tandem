package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_age_passed
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_ages
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_rates
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_spending
import kotlin.test.Test
import kotlin.test.assertEquals

class RetirementOutlookSheetTest {
    private fun fields(edit: OutlookFields.() -> Unit = {}) = OutlookFields(null, 40).apply { spending = "40000" }.apply(edit)

    @Test
    fun defaultsBecomeAnOutlookOnceSpendingIsEntered() {
        assertEquals(RetirementOutlook(65, 95, 4_000_000, 0, 600, 1_200, 250) to null, outlookOrProblem(fields()))
        assertEquals("70", OutlookFields(null, 70).retirementAge)
        val saved = RetirementOutlook(60, 90, 3_000_000, 500_000, 700, 1_500, 300)
        assertEquals(saved to null, outlookOrProblem(OutlookFields(saved, 40)))
    }

    @Test
    fun someoneAlreadyRetiredStartsFromTheirAge() {
        val saved = RetirementOutlook(60, 90, 3_000_000, 0, 700, 1_500, 300)
        assertEquals(saved.copy(retirementAge = 62) to null, outlookOrProblem(OutlookFields(saved, 62)))
        assertEquals(40, outlookOrProblem(fields { retirementAge = "40" }).first?.retirementAge)
    }

    @Test
    fun reportsTheFirstThingToFix() {
        assertEquals(null to Res.string.retirement_outlook_error_ages, outlookOrProblem(fields { targetAge = "60" }))
        assertEquals(null to Res.string.retirement_outlook_error_ages, outlookOrProblem(fields { targetAge = "130" }))
        assertEquals(null to Res.string.retirement_outlook_error_ages, outlookOrProblem(fields { retirementAge = null }))
        assertEquals(null to Res.string.retirement_outlook_error_age_passed, outlookOrProblem(fields { retirementAge = "39" }))
        assertEquals(null to Res.string.retirement_outlook_error_spending, outlookOrProblem(fields { spending = null }))
        assertEquals(null to Res.string.retirement_outlook_error_spending, outlookOrProblem(fields { contribution = "abc" }))
        assertEquals(null to Res.string.retirement_outlook_error_rates, outlookOrProblem(fields { volatility = "-3" }))
    }
}
