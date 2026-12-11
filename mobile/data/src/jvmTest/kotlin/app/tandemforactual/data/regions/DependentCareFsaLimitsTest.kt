package app.tandemforactual.data.regions

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.retirement.dcfsa.DependentCareFsa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DependentCareFsaLimitsTest {
    private fun household(year: Int) = DependentCareFsa.allowance(year, 40, status = MaritalStatus.MARRIED)

    private fun single(year: Int) = DependentCareFsa.allowance(year, 40, status = MaritalStatus.SINGLE)

    private fun separate(year: Int) = DependentCareFsa.allowance(year, 40, status = MaritalStatus.MARRIED_SEPARATELY)

    @Test
    fun rescuePlanRaisedTheLimitFor2021Only() {
        assertTrue(DependentCareFsa.limitFor(2021).published)
        assertEquals(1_050_000, single(2021))
        assertEquals(1_050_000, household(2021))
        assertEquals(525_000, separate(2021))
    }

    @Test
    fun theYearsAround2021KeepTheUsualLimit() {
        listOf(2020, 2022).forEach {
            assertEquals(500_000, single(it))
            assertEquals(500_000, household(it))
            assertEquals(250_000, separate(it))
        }
    }

    @Test
    fun theLimitIs7500From2026() {
        assertEquals(750_000, single(2026))
        assertEquals(750_000, household(2026))
        assertEquals(375_000, separate(2026))
    }
}
