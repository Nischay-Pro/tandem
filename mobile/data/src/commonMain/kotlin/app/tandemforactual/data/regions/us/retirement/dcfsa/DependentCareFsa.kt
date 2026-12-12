package app.tandemforactual.data.regions.us.retirement.dcfsa

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.LimitReason
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Dependent care FSA; the limit is per household, $10,500 for 2021 only, and rose to $7,500 in 2026. It covers your pre-tax
 * contributions and what your employer pays in. Married filing separately gets half.
 */
object DependentCareFsa : RetirementPlan() {
    override val id = "us-dependent-care-fsa"
    override val displayName = "Dependent care FSA"
    override val region = Region.US
    override val currency = "USD"
    override val isPension = false
    override val accountKeywords = listOf("Dependent care", "DCFSA", "DCAP")
    override val source =
        "IRC section 129(a)(2)(A), as amended by Public Law 119-21 section 70404; American Rescue Plan Act section 9632 and IRS " +
            "Notice 2021-26 for 2021; IRS Publication 503, dependent care benefits " +
            "and married filing separately (irs.gov)"
    override val advanced = true
    override val counts = CountedMoney.ALL

    override val limits =
        (2015..2025).map { AnnualLimit(it, if (it == 2021) 1_050_000 else 500_000) } + (2026..2027).map { AnnualLimit(it, 750_000) }

    override fun maritalChange(
        baseMinor: Long,
        family: Boolean,
        status: MaritalStatus,
        sharePercent: Int,
    ): LimitChange? =
        if (status == MaritalStatus.MARRIED_SEPARATELY) LimitChange(baseMinor / 2, LimitReason.HALVED_MARRIED_SEPARATELY) else null
}
