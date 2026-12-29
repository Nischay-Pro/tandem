@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconVector
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.feedback.ProgressBarStyle
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.icons.rememberMerchantArtwork
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_share
import app.tandemforactual.ui.generated.resources.insights_year_review_share_tiny
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import org.jetbrains.compose.resources.stringResource

/** The entrance eased, starting once the page's words are on their way in. */
internal fun State<Float>.grown(): Float = yearReviewStagger(value, GROW_START, 1f)

/** An amount as a screen reader should say it: the mask's dots are not words. */
@Composable
internal fun yearReviewSpokenAmount(
    state: AppState,
    amountMinor: Long,
): String = if (state.privacyModeEnabled) stringResource(Res.string.privacy_amount_hidden) else state.maskedCurrency(amountMinor)

/** The share of total spending, or null while amounts are hidden, as the report charts do. */
@Composable
internal fun yearReviewShareText(
    state: AppState,
    amountMinor: Long,
    totalSpendingMinor: Long,
): String? {
    if (state.privacyModeEnabled) return null
    val percent = yearReviewPercent(amountMinor, totalSpendingMinor) ?: return null
    return if (percent == 0) {
        stringResource(Res.string.insights_year_review_share_tiny)
    } else {
        stringResource(Res.string.insights_year_review_share, percent)
    }
}

/** The quiet track behind a bar or ring, as on the Budget screen. */
internal val yearReviewTrack
    @Composable get() = tandemPalette.accent.copy(alpha = TRACK_ALPHA)

@Composable
internal fun yearReviewBarStyle(
    thickness: Dp = BAR_THICKNESS,
    track: Color = yearReviewTrack,
): ProgressBarStyle = ProgressBarStyle(track, thickness)

/** The quiet track behind a bar or ring of [color]. */
internal fun yearReviewTrackOf(color: Color): Color = color.copy(alpha = TRACK_ALPHA)

/** The payee's logo; without one a symbol for it or for its main [category], or [rank], if it has one, while names are hidden. */
@Composable
internal fun YearReviewPayeeDisc(
    state: AppState,
    name: String,
    rank: Int?,
    size: Dp,
    tint: Color,
    category: YearReviewCategory?,
) {
    val logos = LocalRowLogos.current
    val hidden = state.namesHidden
    val artwork = rememberMerchantArtwork(if (hidden) null else logos?.payee?.invoke(name))
    Box(
        Modifier
            .size(size)
            .background(logoTileColor(artwork, tandemPalette.raised), CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            Image(artwork, null, Modifier.fillMaxSize().padding(size * LOGO_INSET), contentScale = ContentScale.Fit)
        } else {
            if (hidden && rank != null) {
                YearReviewDiscRank(rank, size)
            } else {
                val symbol =
                    financeIcon(name)
                        ?: category?.let { state.categoryIconChoice(it.id)?.let(::categoryIconVector) ?: financeIcon(it.name) }
                        ?: ConceptIcons.payee
                Icon(symbol, null, Modifier.size(size * SYMBOL_SHARE), tint = tint)
            }
        }
    }
}

@Composable
private fun YearReviewDiscRank(
    rank: Int,
    size: Dp,
) {
    Text(
        rank.toString(),
        color = tandemPalette.text,
        fontSize = with(LocalDensity.current) { (size * LETTER_SHARE).toSp() },
        fontWeight = FontWeight.Bold,
        fontFamily = tandemAlloFamily(),
    )
}

private val BAR_THICKNESS = 8.dp
private const val GROW_START = 0.3f
private const val TRACK_ALPHA = 0.16f
private const val LOGO_INSET = 0.18f
private const val SYMBOL_SHARE = 0.52f
private const val LETTER_SHARE = 0.44f
