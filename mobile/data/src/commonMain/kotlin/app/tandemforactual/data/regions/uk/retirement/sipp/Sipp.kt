package app.tandemforactual.data.regions.uk.retirement.sipp

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension

/** A self-invested personal pension. It shares the annual allowance with workplace pensions and uses relief at source. */
object Sipp : RetirementPlan() {
    override val id = "uk-sipp"
    override val displayName = "SIPP"
    override val region = Region.UK
    override val currency = "GBP"
    override val isPension = true
    override val accountKeywords = listOf("SIPP", "Personal pension")
    override val source = UkPension.source
    override val yearStartMonth = 4
    override val yearStartDay = 6
    override val counts = CountedMoney.ALL
    override val sharesRoomWith = UkPension.id
    override val limits = UkPension.limits
}
