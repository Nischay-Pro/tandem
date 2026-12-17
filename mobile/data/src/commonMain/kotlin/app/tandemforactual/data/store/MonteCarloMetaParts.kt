package app.tandemforactual.data.store

import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonObject

internal fun monteCarloPot(
    index: Int,
    saved: JsonObject,
): MonteCarloPot {
    val investment = monteCarloInvestment(saved, DEFAULT_POT.investment)
    return MonteCarloPot(
        id = saved.id() ?: "pot-${index + 1}",
        startingBalance = saved.savedNumber("startingBalance") ?: DEFAULT_POT.startingBalance,
        investment = investment,
        accessAge = saved.savedNumber("accessAge"),
        accountId = saved.field("accountId"),
        withdrawalTaxRate = saved.savedNumber("withdrawalTaxRate") ?: 0.0,
        taxableFraction = saved.savedNumber(TAXABLE_FRACTION) ?: 1.0,
        surplus = saved.flag("isSurplus") ?: false,
        phases =
            saved.savedObjects("investmentPhases").mapNotNull { phase ->
                phase.savedNumber(FROM_AGE)?.let { fromAge ->
                    MonteCarloInvestmentPhase(fromAge, phase.field("transition") == "gradual", monteCarloInvestment(phase, investment))
                }
            },
    )
}

/** A pot's or phase's investment; anything it doesn't save comes from [fallback]. */
private fun monteCarloInvestment(
    saved: JsonObject,
    fallback: MonteCarloInvestment,
) = MonteCarloInvestment(
    allocation = saved.savedChoice("allocationPreset", MonteCarloAllocation.entries, fallback.allocation, MonteCarloAllocation.OTHER),
    stocks = saved.savedNumber("allocationStocks") ?: fallback.stocks,
    bonds = saved.savedNumber("allocationBonds") ?: fallback.bonds,
    cash = saved.savedNumber("allocationCash") ?: fallback.cash,
    mean = saved.savedNumber("expectedReturnMean") ?: fallback.mean,
    stdDev = saved.savedNumber("returnStdDev") ?: fallback.stdDev,
    feeFixed = saved.savedNumber("annualFeeFixed") ?: fallback.feeFixed,
    feeAdjusts = saved.flag("feeAdjustsWithInflation") ?: fallback.feeAdjusts,
    feeRate = saved.savedNumber("annualFeeRate") ?: fallback.feeRate,
)

internal fun monteCarloSpendingPhase(saved: JsonObject) =
    MonteCarloSpendingPhase(saved.savedNumber(FROM_AGE), saved.savedNumber("annualWithdrawal") ?: DEFAULT_SPENDING_PHASE.annualWithdrawal)

internal fun monteCarloContribution(saved: JsonObject) =
    MonteCarloContribution(
        potId = saved.field("potId").orEmpty(),
        fromAge = saved.savedNumber(FROM_AGE),
        toAge = saved.savedNumber(TO_AGE),
        annualAmount = saved.savedNumber(ANNUAL_AMOUNT) ?: DEFAULT_YEARLY_AMOUNT,
        adjustsWithInflation = saved.flag(ADJUSTS) ?: true,
        sourceIncomeStreamId = saved.field("sourceIncomeStreamId"),
        beforeTax = saved.flag("beforeTax") ?: false,
    )

internal fun monteCarloIncomeStream(
    index: Int,
    saved: JsonObject,
) = MonteCarloIncomeStream(
    id = saved.id() ?: "income-${index + 1}",
    fromAge = saved.savedNumber(FROM_AGE),
    toAge = saved.savedNumber(TO_AGE),
    annualAmount = saved.savedNumber(ANNUAL_AMOUNT) ?: DEFAULT_YEARLY_AMOUNT,
    adjustsWithInflation = saved.flag(ADJUSTS) ?: true,
    taxRate = saved.savedNumber(TAX_RATE) ?: 0.0,
    taxableFraction = saved.savedNumber(TAXABLE_FRACTION) ?: 1.0,
)

/** A one-off withdrawal, or null without an age, which Actual drops for having no year to land in. */
internal fun monteCarloLumpSum(saved: JsonObject): MonteCarloLumpSum? =
    saved.savedNumber("age")?.let { age ->
        MonteCarloLumpSum(
            age = age,
            amount = saved.savedNumber("amount") ?: DEFAULT_YEARLY_AMOUNT,
            adjustsWithInflation = saved.flag(ADJUSTS) ?: true,
            sourcePotId = saved.field("sourcePotId"),
            taxRate = saved.savedNumber(TAX_RATE) ?: 0.0,
            taxableFraction = saved.savedNumber(TAXABLE_FRACTION) ?: 0.0,
        )
    }

internal fun monteCarloTaxBand(saved: JsonObject) = MonteCarloTaxBand(saved.savedNumber("from") ?: 0.0, saved.savedNumber("rate") ?: 0.0)

private fun JsonObject.id(): String? = field("id")?.takeIf { it.isNotEmpty() }

private const val FROM_AGE = "fromAge"
private const val TO_AGE = "toAge"
private const val ANNUAL_AMOUNT = "annualAmount"
private const val ADJUSTS = "adjustsWithInflation"
private const val TAX_RATE = "taxRate"
private const val TAXABLE_FRACTION = "taxableFraction"
private const val DEFAULT_YEARLY_AMOUNT = 1_000_000.0
