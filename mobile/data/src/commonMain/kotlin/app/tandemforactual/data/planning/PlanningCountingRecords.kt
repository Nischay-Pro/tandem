package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountingOptions
import kotlinx.coroutines.flow.Flow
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
