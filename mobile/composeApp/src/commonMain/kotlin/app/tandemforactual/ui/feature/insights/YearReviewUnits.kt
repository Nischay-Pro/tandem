package app.tandemforactual.ui.feature.insights

/** From a kilometre or a mile on, a height reads better in the longer unit. */
internal fun yearReviewIsLong(
    centimetres: Long,
    feet: Boolean,
): Boolean = centimetres >= if (feet) CM_PER_MILE else CM_PER_KILOMETRE

/** [centimetres] as tenths of a kilometre or a mile, rounded. */
internal fun yearReviewLongTenths(
    centimetres: Long,
    feet: Boolean,
): Long {
    val unit = if (feet) CM_PER_MILE else CM_PER_KILOMETRE
    return (centimetres * TENTHS + unit / 2) / unit
}

/** [grams] as whole kilograms or pounds, rounded. */
internal fun yearReviewWholeWeight(
    grams: Long,
    pounds: Boolean,
): Long {
    val unit = if (pounds) GRAMS_PER_THOUSAND_POUNDS else GRAMS_PER_THOUSAND_KILOGRAMS
    return (grams * THOUSAND + unit / 2) / unit
}

private const val CM_PER_KILOMETRE = 100_000L
private const val CM_PER_MILE = 160_934L
private const val TENTHS = 10L
private const val THOUSAND = 1_000L
private const val GRAMS_PER_THOUSAND_POUNDS = 453_592L
private const val GRAMS_PER_THOUSAND_KILOGRAMS = 1_000_000L
