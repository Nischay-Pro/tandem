package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class YearReviewArt { CUP, TEA_CUP, BAG, SHOPPING_BAG, BOWL, HOUSE, HOTDOG, CALENDAR, COINS, COIN_STACK }

/** What stands beside a tower to give it scale. */
internal enum class YearReviewSilhouette { HOOP, GIRAFFE, WHALE, EIFFEL_TOWER, CN_TOWER, EMPIRE_STATE, BERLIN_TV_TOWER }

internal data class YearReviewBeside(
    val silhouette: YearReviewSilhouette,
    val heightCm: Long,
)

/** What a tower is built of, and how tall one piece is drawn: large enough to read. */
internal enum class YearReviewPiece(
    val drawnHeight: Dp,
) {
    CUP(17.dp),
    COIN(5.dp),
}
