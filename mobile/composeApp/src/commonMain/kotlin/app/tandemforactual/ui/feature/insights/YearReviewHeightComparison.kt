package app.tandemforactual.ui.feature.insights

/** How a height reads against a local landmark. */
internal sealed interface YearReviewHeightComparison {
    val landmark: YearReviewLocalLandmark

    data class Taller(
        override val landmark: YearReviewLocalLandmark,
    ) : YearReviewHeightComparison

    data class Times(
        override val landmark: YearReviewLocalLandmark,
        val times: Long,
    ) : YearReviewHeightComparison

    data class Percent(
        override val landmark: YearReviewLocalLandmark,
        val percent: Int,
    ) : YearReviewHeightComparison
}

/**
 * The tallest of [landmarks] that [heightCm] beats, when it is a fair match: at least half as high as the best of the
 * usual things beaten. A stack taller than a blue whale is long says little about a football goal.
 */
internal fun yearReviewFairLocal(
    heightCm: Long,
    landmarks: List<YearReviewLocalLandmark>,
): YearReviewLocalLandmark? {
    val usual = yearReviewTallestBeaten(heightCm)?.heightCm ?: 0L
    return YearReviewLocals(landmarks = landmarks).beatenBy(heightCm)?.takeIf { it.heightCm * FAIR_MATCH >= usual }
}

/**
 * The local landmark [heightCm] beats, as a multiple once it is twice as tall as the tallest of all; beating nothing at
 * all, the share of the smallest, from a fifth of it on. Null leaves the usual things to be named.
 */
internal fun yearReviewCompare(
    heightCm: Long,
    landmarks: List<YearReviewLocalLandmark>,
): YearReviewHeightComparison? {
    val beaten = yearReviewFairLocal(heightCm, landmarks)
    if (beaten != null) {
        val times = heightCm / beaten.heightCm
        val tallest = beaten.heightCm == landmarks.maxOf { it.heightCm }
        return if (tallest && times >= 2) YearReviewHeightComparison.Times(beaten, times) else YearReviewHeightComparison.Taller(beaten)
    }
    if (yearReviewTallestBeaten(heightCm) != null) return null
    val smallest = landmarks.minByOrNull { it.heightCm } ?: return null
    val percent = (heightCm * YEAR_REVIEW_PERCENT / smallest.heightCm).toInt()
    return YearReviewHeightComparison.Percent(smallest, percent).takeIf { percent >= MIN_PERCENT }
}

private const val MIN_PERCENT = 20
private const val FAIR_MATCH = 2
