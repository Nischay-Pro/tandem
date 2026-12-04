package app.tandemforactual.ui

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.ui.core.format.nameResource
import app.tandemforactual.ui.feature.retirement.descriptionResource
import app.tandemforactual.ui.feature.retirement.matchPresets
import app.tandemforactual.ui.feature.retirement.sourceResource
import app.tandemforactual.ui.feature.retirement.vestingPresets
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_country_gb
import app.tandemforactual.ui.generated.resources.region_everywhere
import kotlin.test.Test
import kotlin.test.assertEquals

class RetirementTextTest {
    @Test
    fun everyRegionHasItsOwnName() {
        assertEquals(
            Region.entries.size,
            Region.entries
                .map { it.nameResource }
                .toSet()
                .size,
        )
        assertEquals(Res.string.region_everywhere, Region.GLOBAL.nameResource)
        assertEquals(Res.string.bank_country_gb, Region.UK.nameResource)
    }

    @Test
    fun everyPlanAndPensionIsDescribed() {
        assertEquals(
            RetirementPlans.all.size,
            RetirementPlans.all
                .map { it.descriptionResource }
                .toSet()
                .size,
        )
        assertEquals(
            PublicPensions.all.size,
            PublicPensions.all
                .map { it.descriptionResource }
                .toSet()
                .size,
        )
        assertEquals(
            PublicPensions.all.size,
            PublicPensions.all
                .map { it.sourceResource }
                .toSet()
                .size,
        )
    }

    @Test
    fun everyPresetIsNamedInOrder() {
        assertEquals(EmployerMatch.presets, matchPresets.map { it.second })
        assertEquals(Vesting.presets, vestingPresets.map { it.second })
        assertEquals(matchPresets.size, matchPresets.map { it.first }.toSet().size)
        assertEquals(vestingPresets.size, vestingPresets.map { it.first }.toSet().size)
    }
}
