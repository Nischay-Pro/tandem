package app.tandemforactual.data.regions.de.retirement.ruerup

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.LimitReason
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Rürup or basic pension (Basisrente): the most a single person can deduct for basic retirement provision in a year, fully
 * deductible from 2023. For employees, statutory pension contributions from them and their employer use part of it. The
 * maximum doubles for a married couple or civil partners assessed jointly.
 */
object Ruerup : RetirementPlan() {
    override val id = "de-ruerup"
    override val displayName = "Rürup (Basisrente)"
    override val region = Region.DE
    override val currency = "EUR"
    override val isPension = true
    override val accountKeywords = listOf("Rürup", "Ruerup", "Basisrente")
    override val source = "§ 10 Abs. 3 Satz 2 EStG (doubled when assessed jointly); BMF and Deutsche Rentenversicherung yearly maximums"

    override val limits =
        listOf(
            AnnualLimit(2023, 2_652_800),
            AnnualLimit(2024, 2_756_600),
            AnnualLimit(2025, 2_934_400),
            AnnualLimit(2026, 3_082_600),
            AnnualLimit(2027, 3_230_800),
        )

    override fun maritalChange(
        baseMinor: Long,
        family: Boolean,
        status: MaritalStatus,
        sharePercent: Int,
    ): LimitChange? = if (status == MaritalStatus.MARRIED) LimitChange(baseMinor * 2, LimitReason.DOUBLED_MARRIED) else null
}
