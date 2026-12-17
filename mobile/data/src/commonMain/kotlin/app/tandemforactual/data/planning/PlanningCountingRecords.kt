package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

private const val RETIREMENT_KEY = "retirementInNetWorth"
private const val CRYPTO_KEY = "cryptoInNetWorth"
private const val INVESTMENTS_KEY = "investmentsInNetWorth"
private const val DEBTS_KEY = "debtsInNetWorth"
private const val OFF_BUDGET_TRANSFERS_KEY = "offBudgetTransfersAsSpending"
private const val HIDDEN_CATEGORIES_KEY = "hiddenCategoriesInSpending"

/** The budget's "What counts in totals" choices, kept as one planning record; a choice never made is Actual's default. */
object CountingChoices {
    const val TYPE = "planning.counting_options"
    const val ID = "counting"

    fun toJson(options: CountingOptions): JsonObject =
        jsonOf(
            RETIREMENT_KEY to JsonPrimitive(options.retirementInNetWorth),
            CRYPTO_KEY to JsonPrimitive(options.cryptoInNetWorth),
            INVESTMENTS_KEY to JsonPrimitive(options.investmentsInNetWorth),
            DEBTS_KEY to JsonPrimitive(options.debtsInNetWorth),
            OFF_BUDGET_TRANSFERS_KEY to JsonPrimitive(options.offBudgetTransfersAsSpending),
            HIDDEN_CATEGORIES_KEY to JsonPrimitive(options.hiddenCategoriesInSpending),
        )

    fun fromJson(body: JsonObject): CountingOptions {
        val defaults = CountingOptions()

        fun flag(
            key: String,
            default: Boolean,
        ) = (body[key] as? JsonPrimitive)?.booleanOrNull ?: default

        return CountingOptions(
            retirementInNetWorth = flag(RETIREMENT_KEY, defaults.retirementInNetWorth),
            cryptoInNetWorth = flag(CRYPTO_KEY, defaults.cryptoInNetWorth),
            investmentsInNetWorth = flag(INVESTMENTS_KEY, defaults.investmentsInNetWorth),
            debtsInNetWorth = flag(DEBTS_KEY, defaults.debtsInNetWorth),
            offBudgetTransfersAsSpending = flag(OFF_BUDGET_TRANSFERS_KEY, defaults.offBudgetTransfersAsSpending),
            hiddenCategoriesInSpending = flag(HIDDEN_CATEGORIES_KEY, defaults.hiddenCategoriesInSpending),
        )
    }
}

fun PlanningStore.countingOptions(): Flow<CountingOptions> =
    observe(CountingChoices.TYPE).map { list -> list.firstOrNull()?.let { CountingChoices.fromJson(it.second) } ?: CountingOptions() }

suspend fun PlanningStore.save(options: CountingOptions) = put(CountingChoices.ID, CountingChoices.TYPE, CountingChoices.toJson(options))

/**
 * What every total is counted under, beyond Actual's own records: the "What counts in totals" choices, the account kinds
 * picked or linked by planning, each account's currency with the rates to convert it, and where a month starts.
 * [deviceCurrency] is the phone's own currency, which the app counts in until the budget's display settings are synced.
 */
data class CountingPlan(
    val options: CountingOptions,
    val chosenKinds: Map<String, AccountKind>,
    val linkedKinds: Map<String, AccountKind>,
    val accountCurrencies: Map<String, String>,
    val rates: List<ExchangeRate>,
    val monthStart: MonthStart,
    val deviceCurrency: String,
) {
    companion object {
        /** Actual's own counting, for a budget whose planning records this device can't read. */
        fun actual(
            monthStart: MonthStart,
            deviceCurrency: String,
        ): CountingPlan = CountingPlan(CountingOptions(), emptyMap(), emptyMap(), emptyMap(), emptyList(), monthStart, deviceCurrency)
    }
}

/** The kinds planning gives accounts: those linked to pension plans, not health or savings ones, and those holding only coins. */
fun planningLinkedKinds(
    profiles: List<RetirementProfile>,
    cryptoAccountIds: Collection<String>,
    holdings: List<Holding>,
): Map<String, AccountKind> =
    linkedAccountKinds(
        profiles.filter { RetirementPlans.byId(it.planId)?.isPension == true }.flatMap { it.accountIds },
        cryptoAccountIds,
        holdings.map { it.accountId },
    )

/** The budget's [CountingPlan] as its planning records hold it now, under [monthStart], with [deviceCurrency] as the phone's. */
suspend fun PlanningStore.countingPlan(
    monthStart: MonthStart,
    deviceCurrency: String,
): CountingPlan =
    CountingPlan(
        countingOptions().first(),
        accountKinds().first().associate { it.accountId to it.kind },
        planningLinkedKinds(retirementProfiles().first(), cryptoHoldings().first().mapNotNull { it.accountId }, holdings().first()),
        accountCurrencies().first().associate { it.accountId to it.currency },
        exchangeRates().first(),
        monthStart,
        deviceCurrency,
    )
