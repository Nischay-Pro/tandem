package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** How a card's foreign transaction fee is recorded: not decided yet, as its own split line, or inside the amount. */
enum class ForeignFeeSplit(
    val key: String,
) {
    UNSET("unset"),
    SEPARATE("separate"),
    INCLUDED("included"),
    ;

    companion object {
        fun fromKey(key: String?): ForeignFeeSplit = entries.firstOrNull { it.key == key } ?: UNSET
    }
}

/**
 * What one account charges for each purchase in another currency: [percentBasisPoints] of the converted amount plus
 * [flatMinor], in the hundredths Actual stores amounts in, in the account's currency. [split] is how the fee is
 * recorded and [categoryId] the category a separate fee line uses.
 */
data class ForeignTransactionFee(
    val accountId: String,
    val percentBasisPoints: Int,
    val flatMinor: Long,
    val split: ForeignFeeSplit,
    val categoryId: String?,
) {
    val id: String get() = id(accountId)

    /** Whether the card charges anything for a foreign purchase. */
    val charges: Boolean get() = percentBasisPoints > 0 || flatMinor > 0

    /** Whether anything about the fee is set, so the record is worth keeping. */
    val isSet: Boolean get() = charges || split != ForeignFeeSplit.UNSET || categoryId != null

    fun toJson(): JsonObject =
        jsonOf(
            "accountId" to JsonPrimitive(accountId),
            "percentBasisPoints" to JsonPrimitive(percentBasisPoints),
            "flatMinor" to JsonPrimitive(flatMinor),
            "split" to JsonPrimitive(split.key),
            "categoryId" to categoryId.json(),
        )

    companion object {
        const val TYPE = "planning.foreign_transaction_fee"
        const val MAX_BASIS_POINTS = 10_000

        fun id(accountId: String) = "fxFee:$accountId"

        fun fromJson(body: JsonObject): ForeignTransactionFee? {
            val accountId = body.text("accountId")?.takeIf { it.isNotBlank() } ?: return null
            return ForeignTransactionFee(
                accountId,
                (body.int("percentBasisPoints") ?: 0).coerceIn(0, MAX_BASIS_POINTS),
                (body.long("flatMinor") ?: 0L).coerceAtLeast(0L),
                ForeignFeeSplit.fromKey(body.text("split")),
                body.text("categoryId")?.takeIf { it.isNotBlank() },
            )
        }
    }
}

/**
 * [convertedMinor] times [percentBasisPoints] hundredths of a percent, in the same minor units, with halves rounded
 * away from zero, plus [flatMinor]. The sign follows the converted amount; zero when nothing is converted.
 */
fun foreignTransactionFeeMinor(
    convertedMinor: Long,
    percentBasisPoints: Int,
    flatMinor: Long,
): Long {
    if (convertedMinor == 0L) return 0L
    val magnitude = kotlin.math.abs(convertedMinor)
    val percent = percentBasisPoints.coerceIn(0, ForeignTransactionFee.MAX_BASIS_POINTS).toLong()
    val whole = magnitude / BASIS_POINTS_SCALE * percent
    val rest = (magnitude % BASIS_POINTS_SCALE * percent + BASIS_POINTS_SCALE / 2) / BASIS_POINTS_SCALE
    val fee = whole + rest + flatMinor.coerceAtLeast(0L)
    return if (convertedMinor < 0) -fee else fee
}

private const val BASIS_POINTS_SCALE = 10_000L

/** The currencies most recently typed amounts in, newest first, shared by every device on the budget. */
data class RecentCurrencies(
    val codes: List<String>,
) {
    /** [code] first, then the earlier ones without it, at most [MAX]. */
    fun using(code: String): RecentCurrencies = RecentCurrencies((listOf(code) + codes.filter { it.isNotBlank() && it != code }).take(MAX))

    fun toJson(): JsonObject = jsonOf("codes" to JsonPrimitive(codes.joinToString(",")))

    companion object {
        const val TYPE = "planning.recent_currencies"
        const val ID = "recentCurrencies"
        const val MAX = 5

        fun fromJson(body: JsonObject): RecentCurrencies =
            RecentCurrencies(
                body
                    .text("codes")
                    .orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(MAX),
            )
    }
}

fun PlanningStore.foreignTransactionFees(): Flow<List<ForeignTransactionFee>> =
    observe(ForeignTransactionFee.TYPE).map { list -> list.mapNotNull { (_, body) -> ForeignTransactionFee.fromJson(body) } }

/** Keeps [fee] for its account; one with nothing set is removed. */
suspend fun PlanningStore.saveForeignTransactionFee(fee: ForeignTransactionFee) =
    if (fee.isSet) put(fee.id, ForeignTransactionFee.TYPE, fee.toJson()) else delete(fee.id, ForeignTransactionFee.TYPE)

fun PlanningStore.recentCurrencies(): Flow<List<String>> =
    observe(RecentCurrencies.TYPE).map { list -> list.firstOrNull()?.let { RecentCurrencies.fromJson(it.second).codes }.orEmpty() }

/** Moves [code] to the front of the recent currencies. */
suspend fun PlanningStore.useRecentCurrency(code: String) {
    val recent = find(RecentCurrencies.ID)?.let(RecentCurrencies::fromJson) ?: RecentCurrencies(emptyList())
    put(RecentCurrencies.ID, RecentCurrencies.TYPE, recent.using(code).toJson())
}
