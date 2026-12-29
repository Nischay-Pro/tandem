@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.platformFormatDeviceCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ColorVisionMode
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPaletteFor

/** [minorUnits] in the budget's currency and number format, without decimals. */
internal fun yearReviewWholeAmount(
    minorUnits: Long,
    settings: BudgetDisplaySettings?,
): String =
    settings?.let { formatCurrency(minorUnits, it.copy(hideFraction = true)) }
        ?: platformFormatDeviceCurrency(minorUnits, 0)

/** The colours of the picture's amounts: what they are on In and out, made to read on the night sky. */
internal class YearReviewPosterInks(
    val moneyIn: Color,
    val spent: Color,
    val left: Color,
    val over: Color,
)

internal fun yearReviewPosterInks(
    colorVision: ColorVisionMode,
    scenery: TandemScenery,
): YearReviewPosterInks {
    val night = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, AccentChoice.ACTUAL_PURPLE, colorVision)
    val sky = listOf(scenery.skyTop, scenery.skyMiddle, scenery.skyHorizon)

    fun readable(color: Color) = readableOn(color, sky, TandemBicycle.lineOnDark)
    return YearReviewPosterInks(
        moneyIn = readable(TandemIllustrationColors.goldShine),
        spent = readable(night.accent),
        left = readable(night.positive),
        over = readable(night.warning),
    )
}

internal class YearReviewPosterAmount(
    val label: String,
    val value: String,
    val symbol: ImageVector,
    val ink: Color,
)

/**
 * What's left alone and large, then money in and spending side by side at one size. Amounts too long for half the
 * picture get a row each. An amount is never wrapped or cut.
 */
@Composable
internal fun YearReviewPosterAmounts(
    moneyIn: YearReviewPosterAmount,
    spent: YearReviewPosterAmount,
    rest: YearReviewPosterAmount,
) {
    val measurer = rememberTextMeasurer()
    val inherited = LocalTextStyle.current
    val amountStyle = inherited.merge(TextStyle(fontFamily = tandemAlloFamily(), fontWeight = FontWeight.Bold))
    val labelStyle = inherited.merge(TextStyle(fontSize = TandemTypography.label))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth
        val gap = with(density) { AMOUNT_GAP.roundToPx() }

        fun widthOf(
            text: String,
            style: TextStyle,
        ) = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width

        fun fit(
            largest: Int,
            room: Int,
            vararg values: String,
        ): Int? =
            (largest downTo SMALLEST_SIZE).firstOrNull { size ->
                values.all { widthOf(it, amountStyle.copy(fontSize = size.sp)) <= room }
            }

        val paired = fit(PAIR_SIZE, (width - gap) / 2, moneyIn.value, spent.value)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(TandemSpacing.small), Alignment.CenterHorizontally) {
            PosterAmountStack(rest, amountStyle.copy(fontSize = (fit(REST_SIZE, width, rest.value) ?: SMALLEST_SIZE).sp))
            if (paired != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(AMOUNT_GAP)) {
                    listOf(moneyIn, spent).forEach {
                        PosterAmountStack(it, amountStyle.copy(fontSize = paired.sp), Modifier.weight(1f))
                    }
                }
            } else {
                val labels = maxOf(widthOf(moneyIn.label, labelStyle), widthOf(spent.label, labelStyle))
                val symbol = with(density) { (SYMBOL_SIZE + TandemSpacing.extraSmall).roundToPx() }
                val size = fit(PAIR_SIZE, width - gap - labels - symbol, moneyIn.value, spent.value) ?: SMALLEST_SIZE
                listOf(moneyIn, spent).forEach {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        PosterAmountLabel(it)
                        PosterAmountValue(it, amountStyle.copy(fontSize = size.sp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterAmountStack(
    amount: YearReviewPosterAmount,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PosterAmountValue(amount, style)
        PosterAmountLabel(amount)
    }
}

@Composable
private fun PosterAmountValue(
    amount: YearReviewPosterAmount,
    style: TextStyle,
) {
    Text(amount.value, color = amount.ink, style = style, softWrap = false, maxLines = 1)
}

@Composable
private fun PosterAmountLabel(amount: YearReviewPosterAmount) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall), verticalAlignment = Alignment.CenterVertically) {
        Icon(amount.symbol, contentDescription = null, Modifier.size(SYMBOL_SIZE), tint = amount.ink)
        Text(amount.label, color = amount.ink, fontSize = TandemTypography.label)
    }
}

/** Sizes on the 400 unit wide picture, whose text ignores the phone's text size. */
private const val REST_SIZE = 34
private const val PAIR_SIZE = 26
private const val SMALLEST_SIZE = 16
private val AMOUNT_GAP = 24.dp
private val SYMBOL_SIZE = 13.dp
