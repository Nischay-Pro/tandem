package app.tandemforactual.data.regions

import app.tandemforactual.data.regions.au.pension.AuAgePension
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.LimitReason
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.nps.Nps
import app.tandemforactual.data.regions.india.retirement.vpf.Vpf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PublishedFiguresTest {
    @Test
    fun ruerupHas2027MaximumAndDoublesIt() {
        assertTrue(Ruerup.limitFor(2027).published)
        assertEquals(3_230_800, Ruerup.allowance(2027, 40))
        assertEquals(3_230_800, Ruerup.allowance(2027, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(6_461_600, Ruerup.allowance(2027, 40, status = MaritalStatus.MARRIED))
        assertEquals(LimitChange(6_461_600, LimitReason.DOUBLED_MARRIED), Ruerup.limitChange(2027, false, MaritalStatus.MARRIED))
    }

    @Test
    fun agePensionIncludesPensionAndEnergySupplements() {
        val rate = AuAgePension.rateOn("2026-09-20")
        assertEquals(113_540 + 8_820 + 1_410, rate.singleMinor)
        assertEquals(85_590 + 6_650 + 1_060, rate.coupleEachMinor)
        assertEquals(202_150, AuAgePension.monthly(rate.coupleEachMinor))
    }

    @Test
    fun indianPlansCiteTheRightSections() {
        assertTrue("section 124(3) of the 2025 Act" in Nps.source)
        assertTrue("old tax regime only" in Nps.source)
        assertTrue("section 10(12)" in Epf.source)
        assertTrue("section 10(12)" in Vpf.source)
    }
}
