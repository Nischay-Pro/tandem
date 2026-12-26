@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_category_month
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewMonthBars(
    state: AppState,
    report: YearReviewFigures,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium)) {
        if (LocalDensity.current.fontScale >= 1.3f) {
            YearReviewMonthList(state, report.months, max, highestMonth)
        } else {
            YearReviewMonthBarChart(state, report.months, max, highestMonth)
        }
    }
}

@Composable
private fun YearReviewMonthList(
    state: AppState,
    months: List<YearReviewMonth>,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        months.forEach { month -> YearReviewMonthListItem(state, month, max, highestMonth) }
    }
}

@Composable
private fun YearReviewMonthListItem(
    state: AppState,
    month: YearReviewMonth,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    val fraction = (month.spendingMinor.coerceAtLeast(0L).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(formatShortMonthName(month.month), color = tandemPalette.text, fontSize = TandemTypography.body)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(
                state.maskedCurrency(month.spendingMinor),
                color = tandemPalette.text,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(TandemShapes.small))
                    .background(tandemPalette.raised),
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).fillMaxHeight().background(monthBarColor(month, highestMonth)),
                )
            }
        }
    }
}

@Composable
private fun YearReviewMonthBarChart(
    state: AppState,
    months: List<YearReviewMonth>,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    Row(
        Modifier.fillMaxWidth().height(116.dp),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEach { month -> YearReviewMonthBar(state, month, max, highestMonth) }
    }
}

@Composable
private fun RowScope.YearReviewMonthBar(
    state: AppState,
    month: YearReviewMonth,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    val fraction = (month.spendingMinor.coerceAtLeast(0L).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    val description =
        stringResource(
            Res.string.insights_year_review_category_month,
            formatShortMonthName(month.month),
            state.maskedCurrency(month.spendingMinor),
        )
    Column(
        Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .width(12.dp)
                    .height((88.dp * fraction).coerceAtLeast(3.dp))
                    .clip(RoundedCornerShape(TandemShapes.small))
                    .background(monthBarColor(month, highestMonth)),
            )
        }
        Text(formatShortMonthName(month.month), color = tandemPalette.muted, fontSize = TandemTypography.label, maxLines = 1)
    }
}

@Composable
private fun monthBarColor(
    month: YearReviewMonth,
    highestMonth: YearReviewMonth?,
): Color =
    if (month == highestMonth) {
        tandemPalette.accent
    } else {
        tandemPalette.categories[month.month % tandemPalette.categories.size]
    }
