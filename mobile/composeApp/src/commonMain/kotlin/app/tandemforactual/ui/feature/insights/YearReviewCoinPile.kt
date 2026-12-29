package app.tandemforactual.ui.feature.insights

/** The year's spending as coins: a stack's height where the coin's thickness is known, else the pile's weight. */
internal data class YearReviewCoinPile(
    val count: Long,
    val heightCm: Long? = null,
    val weightGrams: Long? = null,
)

/** Null below a metre of coins, or below five kilograms of them: nothing worth saying. */
internal fun yearReviewCoinPile(
    spendingMinor: Long,
    coin: YearReviewCoin,
): YearReviewCoinPile? {
    val count = spendingMinor / coin.faceMinor
    val height = coin.thicknessMicrometres?.let { count * it / MICROMETRES_PER_CM }
    if (height != null) return YearReviewCoinPile(count, heightCm = height).takeIf { height >= MIN_STACK_CM }
    val weight = coin.weightMilligrams?.let { count * it / MILLIGRAMS_PER_GRAM } ?: return null
    return YearReviewCoinPile(count, weightGrams = weight).takeIf { weight >= MIN_PILE_GRAMS }
}

private const val MICROMETRES_PER_CM = 10_000L
private const val MILLIGRAMS_PER_GRAM = 1_000L
private const val MIN_STACK_CM = 100L
private const val MIN_PILE_GRAMS = 5_000L
