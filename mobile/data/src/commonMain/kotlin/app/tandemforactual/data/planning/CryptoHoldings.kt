package app.tandemforactual.data.planning

import kotlin.math.roundToLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Coins the user holds. [coinId] is CoinLore's id, blank for a coin typed by hand; [quantity] is an exact decimal.
 * [manualValueMinor] is a value the user entered in the budget's currency; [priceUsd] and [pricedAtEpochMillis] are
 * the last price fetched, kept so it still shows when a later lookup fails.
 */
data class CryptoHolding(
    val id: String,
    val coinId: String,
    val symbol: String,
    val name: String,
    val quantity: String,
    val accountId: String?,
    val manualValueMinor: Long?,
    val priceUsd: String?,
    val pricedAtEpochMillis: Long?,
) {
    fun toJson(): JsonObject =
        jsonOf(
            "coinId" to JsonPrimitive(coinId),
            "symbol" to JsonPrimitive(symbol),
            "name" to JsonPrimitive(name),
            "quantity" to JsonPrimitive(quantity),
            "accountId" to accountId.json(),
            "manualValueMinor" to manualValueMinor.json(),
            "priceUsd" to priceUsd.json(),
            "pricedAtEpochMillis" to pricedAtEpochMillis.json(),
        )

    companion object {
        const val TYPE = "planning.crypto_holding"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = CryptoHolding(
            id = id,
            coinId = body.text("coinId").orEmpty(),
            symbol = body.text("symbol").orEmpty(),
            name = body.text("name").orEmpty(),
            quantity = body.text("quantity") ?: "0",
            accountId = body.text("accountId")?.takeIf { it.isNotBlank() },
            manualValueMinor = body.long("manualValueMinor"),
            priceUsd = body.text("priceUsd")?.takeIf { it.isNotBlank() },
            pricedAtEpochMillis = body.long("pricedAtEpochMillis"),
        )
    }
}

fun PlanningStore.cryptoHoldings(): Flow<List<CryptoHolding>> =
    observe(CryptoHolding.TYPE).map { list ->
        list.map { (id, body) -> CryptoHolding.fromJson(id, body) }.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
    }

suspend fun PlanningStore.saveCryptoHolding(holding: CryptoHolding) = put(holding.id, CryptoHolding.TYPE, holding.toJson())

suspend fun PlanningStore.deleteCryptoHolding(id: String) = delete(id, CryptoHolding.TYPE)

/** Where a holding's value comes from. */
enum class CryptoValueSource { MARKET, MANUAL, NONE }

/** A holding's value in [currency]: the budget's, or US dollars when no rate turns dollars into the budget's currency. */
data class CryptoValue(
    val holding: CryptoHolding,
    val valueMinor: Long?,
    val currency: String?,
    val source: CryptoValueSource,
)

object CryptoMath {
    const val USD = "USD"
    private const val CENTS = 100.0
    private const val LARGEST = 1e17

    /** [quantity] coins at [priceUsd] each, in US cents; null when either isn't a usable number. */
    fun usdMinor(
        quantity: String,
        priceUsd: String,
    ): Long? {
        val units = quantity.toDoubleOrNull() ?: return null
        val price = priceUsd.toDoubleOrNull() ?: return null
        val cents = units * price * CENTS
        return cents.takeIf { it.isFinite() && it >= 0 && it < LARGEST }?.roundToLong()
    }

    /**
     * What [holding] is worth: at the last fetched price while [marketPrices] is on, otherwise the value the user
     * entered, otherwise nothing.
     */
    fun value(
        holding: CryptoHolding,
        marketPrices: Boolean,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): CryptoValue {
        val usd = holding.priceUsd?.takeIf { marketPrices }?.let { usdMinor(holding.quantity, it) }
        val manual = holding.manualValueMinor
        return when {
            usd != null -> {
                val converted = HoldingsMath.convertBetween(usd, USD, budgetCurrency, budgetCurrency, rates)
                if (converted != null) {
                    CryptoValue(holding, converted, budgetCurrency, CryptoValueSource.MARKET)
                } else {
                    CryptoValue(holding, usd, USD, CryptoValueSource.MARKET)
                }
            }

            manual != null -> {
                CryptoValue(holding, manual, budgetCurrency, CryptoValueSource.MANUAL)
            }

            else -> {
                CryptoValue(holding, null, null, CryptoValueSource.NONE)
            }
        }
    }

    /** The values added up per currency, leaving out holdings with no value. */
    fun totals(values: List<CryptoValue>): Map<String, Long> =
        values
            .mapNotNull { value -> value.currency?.let { currency -> value.valueMinor?.let { currency to it } } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, amounts) -> amounts.sum() }

    /**
     * What [holdings] are worth together in [accountCurrency], for bringing a linked account's balance in line; null when
     * there are none or one has no value or no rate into that currency.
     */
    fun accountValueMinor(
        holdings: List<CryptoHolding>,
        marketPrices: Boolean,
        accountCurrency: String,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): Long? {
        val converted = holdings.mapNotNull { accountValue(it, marketPrices, accountCurrency, budgetCurrency, rates) }
        return converted.takeIf { holdings.isNotEmpty() && it.size == holdings.size }?.sum()
    }

    private fun accountValue(
        holding: CryptoHolding,
        marketPrices: Boolean,
        accountCurrency: String,
        budgetCurrency: String,
        rates: List<ExchangeRate>,
    ): Long? {
        val value = value(holding, marketPrices, budgetCurrency, rates)
        return value.valueMinor?.let { amount ->
            value.currency?.let { currency -> HoldingsMath.convertBetween(amount, currency, accountCurrency, budgetCurrency, rates) }
        }
    }
}
