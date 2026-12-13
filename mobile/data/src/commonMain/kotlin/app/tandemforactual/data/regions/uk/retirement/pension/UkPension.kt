package app.tandemforactual.data.regions.uk.retirement.pension

import app.tandemforactual.data.planning.WHOLE_BASIS_POINTS
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * The tapered annual allowance from the tax year [fromYear]: when threshold income is over [thresholdIncomeMinor] and
 * adjusted income over [adjustedIncomeMinor], the allowance drops £1 for every £2 over, down to [floorMinor].
 */
data class TaperRule(
    val fromYear: Int,
    val thresholdIncomeMinor: Long,
    val adjustedIncomeMinor: Long,
    val floorMinor: Long,
)

/**
 * A UK workplace pension. The annual allowance covers what you and your employer put in across all your pensions, per tax
 * year from April, named by the calendar year it starts in.
 */
object UkPension : RetirementPlan() {
    override val id = "uk-workplace-pension"
    override val displayName = "Workplace pension"
    override val region = Region.UK
    override val currency = "GBP"
    override val isPension = true
    override val accountKeywords = listOf("Workplace pension", "Pension", "NEST")
    override val source =
        "HMRC Pension schemes rates and allowances (gov.uk); Finance Act 2004 as amended by Finance Act 2023, no change set for 2027-28"
    override val yearStartMonth = 4
    override val yearStartDay = 6
    override val counts = CountedMoney.ALL

    override val limits = (2016..2022).map { AnnualLimit(it, 4_000_000) } + (2023..2027).map { AnnualLimit(it, 6_000_000) }

    val tapers =
        listOf(
            TaperRule(2016, 11_000_000, 15_000_000, 1_000_000),
            TaperRule(2020, 20_000_000, 24_000_000, 400_000),
            TaperRule(2023, 20_000_000, 26_000_000, 1_000_000),
        )

    /** The money purchase annual allowance, which applies once you've taken pension money flexibly. */
    private val moneyPurchaseLimits =
        listOf(AnnualLimit(2016, 1_000_000)) +
            (2017..2022).map { AnnualLimit(it, 400_000) } +
            (2023..2027).map { AnnualLimit(it, 1_000_000) }

    /** The share of what reaches the pension that relief at source adds: basic-rate relief, claimed by your provider. */
    const val BASIC_RATE_BASIS_POINTS = 2_000

    /** The year's allowance after the taper, or the full allowance when the incomes aren't over both thresholds. */
    fun taperedAllowance(
        year: Int,
        thresholdIncomeMinor: Long,
        adjustedIncomeMinor: Long,
    ): Long {
        val standard = limitFor(year).limit.standardMinor
        val rule = tapers.lastOrNull { it.fromYear <= year }
        return when {
            rule == null -> standard
            thresholdIncomeMinor <= rule.thresholdIncomeMinor || adjustedIncomeMinor <= rule.adjustedIncomeMinor -> standard
            else -> {
                val reductionMinor = ((adjustedIncomeMinor - rule.adjustedIncomeMinor) / TAPER_DIVISOR_MINOR) * POUND_MINOR
                maxOf(standard - reductionMinor, rule.floorMinor)
            }
        }
    }

    fun moneyPurchaseAllowance(year: Int): Long =
        (moneyPurchaseLimits.lastOrNull { it.year <= year } ?: moneyPurchaseLimits.first()).standardMinor

    /** The allowance for [year]: tapered when both incomes are known, and no more than the MPAA when [moneyPurchaseOnly]. */
    fun annualAllowance(
        year: Int,
        thresholdIncomeMinor: Long?,
        adjustedIncomeMinor: Long?,
        moneyPurchaseOnly: Boolean,
    ): Long {
        val tapered =
            if (thresholdIncomeMinor != null && adjustedIncomeMinor != null) {
                taperedAllowance(year, thresholdIncomeMinor, adjustedIncomeMinor)
            } else {
                limitFor(year).limit.standardMinor
            }
        return if (moneyPurchaseOnly) minOf(tapered, moneyPurchaseAllowance(year)) else tapered
    }

    /** What you pay for [grossMinor] to reach the pension under relief at source; your provider claims the rest. */
    fun netCost(grossMinor: Long): Long =
        grossMinor.coerceAtLeast(0) * (WHOLE_BASIS_POINTS - BASIC_RATE_BASIS_POINTS) / WHOLE_BASIS_POINTS

    /** What reaches the pension for [netMinor] you pay under relief at source, once your provider's claim is added. */
    fun grossUp(netMinor: Long): Long =
        netMinor.coerceAtLeast(0) * WHOLE_BASIS_POINTS / (WHOLE_BASIS_POINTS - BASIC_RATE_BASIS_POINTS)

    private const val POUND_MINOR = 100L
    private const val TAPER_DIVISOR_MINOR = 200L
}
