package app.tandemforactual.data.planning

import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One investment an off-budget account holds. [units] is an exact decimal; [costBasisMinor] is what was paid in the
 * account's currency; [priceMinor] is one unit's price in [currency], or the account's currency when that is null.
 */
data class Holding(
    val id: String,
    val accountId: String,
    val name: String,
    val units: String,
    val costBasisMinor: Long,
    val priceMinor: Long? = null,
    val currency: String? = null,
    val pricedOn: String? = null,
    val priceFetched: Boolean = false,
) {
    val unitCount: Double get() = units.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0

    fun toJson(): JsonObject =
        jsonOf(
            "accountId" to JsonPrimitive(accountId),
            "name" to JsonPrimitive(name),
            "units" to JsonPrimitive(units),
            "costBasisMinor" to JsonPrimitive(costBasisMinor),
            "priceMinor" to priceMinor.json(),
            "currency" to currency.json(),
            "pricedOn" to pricedOn.json(),
            "priceFetched" to JsonPrimitive(priceFetched),
        )

    companion object {
        const val TYPE = "planning.holding"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = Holding(
            id = id,
            accountId = body.text("accountId").orEmpty(),
            name = body.text("name").orEmpty(),
            units = body.text("units") ?: "0",
            costBasisMinor = body.long("costBasisMinor") ?: 0L,
            priceMinor = body.long("priceMinor"),
            currency = body.text("currency")?.takeIf { it.isNotBlank() },
            pricedOn = body.text("pricedOn"),
            priceFetched = body.text("priceFetched") == "true",
        )
    }
}

/** A holding's market value in the account's currency: null when its price currency has no rate; at cost when it has no price. */
data class HoldingValue(
    val holding: Holding,
    val valueMinor: Long?,
    val atCost: Boolean,
) {
    val gainMinor: Long? get() = valueMinor?.minus(holding.costBasisMinor)
}

/** An account's holdings valued together, largest first. Totals leave out holdings whose currency has no rate. */
data class HoldingsSummary(
    val values: List<HoldingValue>,
    val totalMinor: Long,
    val costMinor: Long,
    val missingRates: Set<String>,
) {
    val gainMinor: Long get() = totalMinor - costMinor

    /** The gain as basis points of what was paid, or null when nothing was paid. */
    val gainBasisPoints: Int? get() = basisPoints(gainMinor, costMinor)

    /** One holding's share of the total in basis points. */
    fun allocationBasisPoints(value: HoldingValue): Int = value.valueMinor?.let { basisPoints(it, totalMinor) } ?: 0

    /** The transaction that brings [balanceMinor] to the holdings' value, or null when they match or a rate is missing. */
    fun reconciliationMinor(balanceMinor: Long): Long? = (totalMinor - balanceMinor).takeIf { it != 0L && missingRates.isEmpty() }

    private fun basisPoints(
        part: Long,
        whole: Long,
    ): Int? = whole.takeIf { it != 0L }?.let { (part * BASIS_POINTS / it).roundToLong().toInt() }
}

private const val BASIS_POINTS = 10_000.0

object HoldingsMath {
    fun summary(
        holdings: List<Holding>,
        accountCurrency: String,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): HoldingsSummary {
        val missing = mutableSetOf<String>()
        val values =
            holdings.map { holding ->
                val price = holding.priceMinor
                if (price == null) return@map HoldingValue(holding, holding.costBasisMinor, atCost = true)
                val native = (holding.unitCount * price).roundToLong()
                val from = holding.currency ?: accountCurrency
                val value = convertBetween(native, from, accountCurrency, budgetCurrency, rates)
                if (value == null) missing += from
                HoldingValue(holding, value, atCost = false)
            }
        val valued = values.filter { it.valueMinor != null }
        return HoldingsSummary(
            values.sortedWith(compareByDescending<HoldingValue> { it.valueMinor ?: Long.MIN_VALUE }.thenBy { it.holding.name.lowercase() }),
            valued.sumOf { it.valueMinor ?: 0L },
            valued.sumOf { it.holding.costBasisMinor },
            missing,
        )
    }

    /** [amountMinor] in [from] turned into [to], directly or through the budget's currency; null when a rate is missing. */
    fun convertBetween(
        amountMinor: Long,
        from: String,
        to: String,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): Long? {
        if (from == to) return amountMinor
        val direct = rateBetween(from, to, rates)
        return when {
            direct != null -> convertMinor(amountMinor, direct)
            from == budgetCurrency || to == budgetCurrency -> null
            else -> throughBudget(amountMinor, from, to, budgetCurrency, rates)
        }
    }

    private fun throughBudget(
        amountMinor: Long,
        from: String,
        to: String,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): Long? {
        val toBudget = rateBetween(from, budgetCurrency, rates)
        val fromBudget = rateBetween(budgetCurrency, to, rates)
        return if (toBudget == null ||
            fromBudget == null
        ) {
            null
        } else {
            convertMinor(amountMinor, toBudget)?.let { convertMinor(it, fromBudget) }
        }
    }
}
