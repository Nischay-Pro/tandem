package app.tandemforactual.data.regions

import app.tandemforactual.data.regions.india.retirement.eps.Eps
import kotlin.test.Test
import kotlin.test.assertEquals

class EpsSeptemberCeilingTest {
    @Test
    fun theCeilingRiseSplitsSeptemberByDay() {
        val aprilToAugust = 5 * 125_000L
        val september = 163_800L
        val octoberToMarch = 6 * 208_300L
        assertEquals(2_038_600, aprilToAugust + september + octoberToMarch)
        assertEquals(aprilToAugust + september + octoberToMarch, Eps.allowance(2026, 30))
        assertEquals(1_500_000, Eps.allowance(2025, 30))
        assertEquals(12 * 208_300L, Eps.allowance(2027, 30))
    }
}
