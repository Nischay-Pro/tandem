@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.format.abbreviatedWeekdayName
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.fullWeekdayName
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isLargeText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_weekday_day
import org.jetbrains.compose.resources.pluralStringResource

/** ISO weekdays in the order of the budget's first day of the week (0 is Sunday), else [localeOrder]. */
internal fun yearReviewWeekOrder(
    firstDayOfWeekIdx: Int?,
    localeOrder: List<Int>,
): List<Int> {
    if (firstDayOfWeekIdx == null) return localeOrder
    val first = if (firstDayOfWeekIdx == 0) DAYS_PER_WEEK else firstDayOfWeekIdx
    return (0 until DAYS_PER_WEEK).map { (first - 1 + it) % DAYS_PER_WEEK + 1 }
}

private class WeekdayBar(
    val label: String,
    val count: Int,
    val share: Float,
    val busiest: Boolean,
    val description: String,
)

/** The weekday chart, which a view too low for it holds as rows, four days and then three. */
internal fun yearReviewWeekdayAtom(
    counts: List<Int>,
    order: List<Int>,
): YearReviewAtom =
    YearReviewAtom(
        pieces = order.chunked(ROWS_A_VIEW).map { days -> YearReviewAtom { WeekdayRows(weekdayBars(counts, days)) } },
    ) { YearReviewWeekdayChart(counts, order) }

/** Purchases on each day of the week as flat bars from zero; [counts] is Monday first. */
@Composable
internal fun YearReviewWeekdayChart(
    counts: List<Int>,
    order: List<Int>,
) {
    val bars = weekdayBars(counts, order)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (isLargeText() || maxWidth < COLUMNS_MIN_WIDTH) WeekdayRows(bars) else WeekdayColumns(bars)
    }
}

/** The bars of [days], each to the scale of the whole week. */
@Composable
private fun weekdayBars(
    counts: List<Int>,
    days: List<Int>,
): List<WeekdayBar> {
    val most = counts.maxOrNull()?.coerceAtLeast(1) ?: return emptyList()
    return days.map { day ->
        val count = counts.getOrElse(day - 1) { 0 }
        WeekdayBar(
            label = abbreviatedWeekdayName(day),
            count = count,
            share = count.toFloat() / most,
            busiest = count == most,
            description =
                pluralStringResource(
                    Res.plurals.insights_year_review_weekday_day,
                    count,
                    fullWeekdayName(day),
                    formatInteger(count),
                ),
        )
    }
}

@Composable
private fun WeekdayColumns(bars: List<WeekdayBar>) {
    Row(Modifier.fillMaxWidth()) {
        bars.forEach { bar ->
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = bar.description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                BarText(formatInteger(bar.count), bar.busiest)
                Box(Modifier.height(BAR_HEIGHT.yearReviewDrawnIn()), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .width(BAR_WIDTH)
                            .height(BAR_HEIGHT.yearReviewDrawnIn() * bar.share)
                            .background(barColor(bar), RoundedCornerShape(TandemShapes.small)),
                    )
                }
                BarText(bar.label, bar.busiest)
            }
        }
    }
}

@Composable
private fun WeekdayRows(bars: List<WeekdayBar>) {
    // Drawn in for room, the rows close up before they are parted.
    val close = LocalYearReviewPage.current?.compact == true || LocalYearReviewSqueeze.current < 1f
    val spacing = if (close) TandemSpacing.extraSmall else TandemSpacing.small
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.yearReviewDrawnIn())) {
        bars.forEach { bar ->
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = bar.description },
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarText(bar.label, bar.busiest, Modifier.weight(ROW_LABEL_WEIGHT))
                Box(Modifier.weight(ROW_BAR_WEIGHT)) {
                    Box(
                        Modifier
                            .fillMaxWidth(bar.share)
                            .height(BAR_WIDTH)
                            .background(barColor(bar), RoundedCornerShape(TandemShapes.small)),
                    )
                }
                BarText(formatInteger(bar.count), bar.busiest, Modifier.weight(ROW_COUNT_WEIGHT))
            }
        }
    }
}

@Composable
private fun barColor(bar: WeekdayBar): Color {
    val scene = yearReviewScene
    return if (bar.busiest) scene.highlight else lerp(scene.background, scene.content, QUIET_BAR_STRENGTH)
}

@Composable
private fun BarText(
    text: String,
    bold: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier = modifier,
        color = yearReviewScene.content,
        fontSize = TandemTypography.label,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
    )
}

private const val ROWS_A_VIEW = 4
private val BAR_HEIGHT = 72.dp
private val BAR_WIDTH = 14.dp
private val COLUMNS_MIN_WIDTH = 252.dp
private const val QUIET_BAR_STRENGTH = 0.45f
private const val ROW_LABEL_WEIGHT = 0.25f
private const val ROW_BAR_WEIGHT = 0.55f
private const val ROW_COUNT_WEIGHT = 0.2f
