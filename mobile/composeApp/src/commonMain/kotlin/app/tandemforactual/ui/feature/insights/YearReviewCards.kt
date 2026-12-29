@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.feedback.ProgressBarStyle
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_budget_over_by
import app.tandemforactual.ui.generated.resources.insights_year_review_budget_used
import app.tandemforactual.ui.generated.resources.insights_year_review_full_year
import app.tandemforactual.ui.generated.resources.insights_year_review_left
import app.tandemforactual.ui.generated.resources.insights_year_review_left_after_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_money_title
import app.tandemforactual.ui.generated.resources.insights_year_review_of_money_in
import app.tandemforactual.ui.generated.resources.insights_year_review_over
import app.tandemforactual.ui.generated.resources.insights_year_review_over_by
import app.tandemforactual.ui.generated.resources.insights_year_review_over_income
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import app.tandemforactual.ui.generated.resources.insights_year_review_same_period
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_about_same
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_less
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_more
import app.tandemforactual.ui.generated.resources.insights_year_review_spent
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** Page 2: what was kept, and money in against spending as one bar with the tandem where the two parts meet. */
@Composable
internal fun YearReviewMoneyPage(
    state: AppState,
    report: YearReviewFigures,
    performance: YearReviewBudgetPerformance?,
) {
    YearReviewPageLayout(
        title = stringResource(Res.string.insights_year_review_money_title),
        hero = {
            val kept = report.netAfterSpendingMinor
            YearReviewAmountFigure(state, abs(kept), color = if (kept > 0L) tandemPalette.positive else Color.Unspecified)
        },
        sentence = {
            val kept = report.netAfterSpendingMinor
            YearReviewCaption(
                stringResource(
                    if (kept < 0L) {
                        Res.string.insights_year_review_over_income
                    } else {
                        Res.string.insights_year_review_left_after_spending
                    },
                ),
            )
        },
    ) {
        listOfNotNull(
            YearReviewAtom { YearReviewMoneyBar(state, report) },
            YearReviewAtom { YearReviewMoneyIn(state, report) },
            report.previousYear?.let { previous -> YearReviewAtom { YearReviewYearComparison(state, report, previous) } },
            performance?.let { YearReviewAtom { YearReviewBudgetLine(state, it) } },
        )
    }
}

/** Spending, then what was left of money in; spent beyond it, the part past money in turns to the warning colour. */
@Composable
private fun YearReviewMoneyBar(
    state: AppState,
    report: YearReviewFigures,
) {
    val split = yearReviewSplit(report.incomeMinor, report.spendingMinor)
    val reveal = rememberYearReviewReveal()
    val meet = split.meetAt * reveal.grown()
    val spoken = yearReviewMoneyWords(state, report, split.over)
    val compact = LocalYearReviewPage.current?.compact == true
    val restSymbol = if (split.over) YearReviewMoneySymbol.OVER else YearReviewMoneySymbol.LEFT
    val restColor = if (split.over) tandemPalette.warning else tandemPalette.positive
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(if (compact) TandemSpacing.extraSmall else TandemSpacing.small),
    ) {
        YearReviewRoad(meet, split.endAt * reveal.grown(), restColor, compact) { reveal.grown() * WHEEL_PHASE }
        YearReviewPair(
            first = {
                YearReviewRoadWords(
                    stringResource(Res.string.insights_year_review_spent),
                    state.maskedCurrency(report.spendingMinor),
                    YearReviewMoneySymbol.SPENT,
                    tandemPalette.accent,
                )
            },
            second = {
                YearReviewRoadWords(
                    stringResource(if (split.over) Res.string.insights_year_review_over else Res.string.insights_year_review_left),
                    state.maskedCurrency(abs(report.netAfterSpendingMinor)),
                    restSymbol,
                    restColor,
                    Alignment.End,
                )
            },
            secondAtEnd = true,
        )
    }
}

/** What the bar is measured against. The bar already says it aloud. */
@Composable
private fun YearReviewMoneyIn(
    state: AppState,
    report: YearReviewFigures,
) {
    val moneyInColor = readableOn(TandemIllustrationColors.goldShine, listOf(yearReviewScene.background), yearReviewScene.content)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YearReviewMoneyMark(YearReviewMoneySymbol.MONEY_IN, moneyInColor)
        Text(
            stringResource(Res.string.insights_year_review_of_money_in, state.maskedCurrency(report.incomeMinor)),
            color = yearReviewScene.secondary,
            fontSize = TandemTypography.body,
            style = tabularTextStyle,
        )
    }
}

/** The bar in its two parts, a gap between them and the tandem where they meet. */
@Composable
private fun YearReviewRoad(
    meet: Float,
    end: Float,
    restColor: Color,
    compact: Boolean,
    phase: () -> Float,
) {
    val track = lerp(yearReviewScene.background, yearReviewScene.content, ROAD_TRACK)
    val bikeWidth = (if (compact) LOW_BIKE_WIDTH else BIKE_WIDTH).yearReviewDrawnIn()
    val bikeHeight = (if (compact) LOW_BIKE_HEIGHT else BIKE_HEIGHT).yearReviewDrawnIn()
    val scene = (if (compact) LOW_ROAD_SCENE_HEIGHT else ROAD_SCENE_HEIGHT).yearReviewDrawnIn()
    // Never shorter than the riders on the road, or they stand out above their own part.
    BoxWithConstraints(Modifier.fillMaxWidth().height(maxOf(scene, bikeHeight + ROAD_THICKNESS))) {
        val gap = ROAD_GAP / maxWidth
        ProgressBar(
            end,
            restColor,
            Modifier.align(Alignment.BottomStart),
            style = roadStyle(track),
            start = (meet + gap).coerceAtMost(end),
        )
        ProgressBar(meet, tandemPalette.accent, Modifier.align(Alignment.BottomStart), style = roadStyle(Color.Transparent))
        val bike = Modifier.size(bikeWidth, bikeHeight)
        YearReviewBicycle(Modifier.align(Alignment.BottomStart).yearReviewAt(meet, ROAD_THICKNESS).then(bike), phase)
    }
}

@Composable
private fun YearReviewMoneyMark(
    symbol: YearReviewMoneySymbol,
    color: Color,
) {
    Icon(symbol.icon, contentDescription = null, Modifier.size(MONEY_MARK_SIZE), tint = color)
}

@Composable
private fun yearReviewMoneyWords(
    state: AppState,
    report: YearReviewFigures,
    over: Boolean,
): String {
    val rest = yearReviewSpokenAmount(state, abs(report.netAfterSpendingMinor))
    val moneyIn = yearReviewSpokenAmount(state, report.incomeMinor)
    val spent = stringResource(Res.string.insights_year_review_spent)
    val spentWords = stringResource(Res.string.insights_year_review_row, spent, yearReviewSpokenAmount(state, report.spendingMinor))
    val restWords =
        if (over) {
            stringResource(Res.string.insights_year_review_over_by, rest)
        } else {
            stringResource(Res.string.insights_year_review_row, stringResource(Res.string.insights_year_review_left), rest)
        }
    return listOf(spentWords, restWords, stringResource(Res.string.insights_year_review_of_money_in, moneyIn)).joinToString(". ")
}

@Composable
private fun roadStyle(track: Color): ProgressBarStyle = ProgressBarStyle(track, ROAD_THICKNESS)

/** Centres what it wraps on [fraction] of the width, kept inside it, and lifted by [lift]. */
private fun Modifier.yearReviewAt(
    fraction: Float,
    lift: Dp = 0.dp,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0))
        val room = (constraints.maxWidth - placeable.width).coerceAtLeast(0)
        val left = (constraints.maxWidth * fraction - placeable.width / 2f).roundToInt().coerceIn(0, room)
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(left, -lift.roundToPx()) }
    }

@Composable
private fun YearReviewRoadWords(
    label: String,
    amount: String,
    symbol: YearReviewMoneySymbol,
    color: Color,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(horizontalAlignment = alignment) {
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall), verticalAlignment = Alignment.CenterVertically) {
            YearReviewMoneyMark(symbol, color)
            Text(label, color = yearReviewScene.secondary, fontSize = TandemTypography.compactBody)
        }
        YearReviewOneLine(amount, TandemTypography.cardTitle, color, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun YearReviewBudgetLine(
    state: AppState,
    performance: YearReviewBudgetPerformance,
) {
    val overBy = performance.spentMinor - performance.budgetedMinor
    val line =
        if (overBy > 0L) {
            stringResource(Res.string.insights_year_review_budget_over_by, state.maskedCurrency(overBy))
        } else if (state.privacyModeEnabled) {
            return
        } else {
            val used = yearReviewPercent(performance.spentMinor, performance.budgetedMinor) ?: 0
            stringResource(Res.string.insights_year_review_budget_used, used)
        }
    Text(
        line,
        Modifier,
        color = yearReviewScene.content,
        fontSize = TandemTypography.cardTitle,
        fontWeight = FontWeight.SemiBold,
        style = tabularTextStyle,
    )
}

@Composable
private fun YearReviewYearComparison(
    state: AppState,
    report: YearReviewFigures,
    previous: YearReviewComparison,
) {
    val change = report.spendingMinor - previous.spendingMinor
    val reference = maxOf(abs(report.spendingMinor.toDouble()), abs(previous.spendingMinor.toDouble()))
    val message =
        when {
            abs(change.toDouble()) <= reference * YEAR_REVIEW_SAME_SPENDING_SHARE -> {
                stringResource(Res.string.insights_year_review_spending_about_same, report.year - 1)
            }

            change > 0L -> {
                stringResource(Res.string.insights_year_review_spending_more, state.maskedCurrency(change), report.year - 1)
            }

            else -> {
                stringResource(Res.string.insights_year_review_spending_less, state.maskedCurrency(abs(change)), report.year - 1)
            }
        }
    val period =
        if (report.throughDate < "${report.year}-12-31") {
            Res.string.insights_year_review_same_period
        } else {
            Res.string.insights_year_review_full_year
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            message,
            color = yearReviewScene.content,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
            style = tabularTextStyle,
        )
        Text(stringResource(period), color = yearReviewScene.secondary, fontSize = TandemTypography.compactBody)
    }
}

private val ROAD_THICKNESS = 14.dp
private val ROAD_GAP = 4.dp
private val LOW_ROAD_SCENE_HEIGHT = 58.dp
private val LOW_BIKE_WIDTH = 60.dp
private val LOW_BIKE_HEIGHT = 47.dp
private val MONEY_MARK_SIZE = 16.dp
private val ROAD_SCENE_HEIGHT = 80.dp
private val BIKE_WIDTH = 84.dp
private val BIKE_HEIGHT = 66.dp
private const val ROAD_TRACK = 0.16f
private const val WHEEL_PHASE = 12f
private const val YEAR_REVIEW_SAME_SPENDING_SHARE = 0.01
internal const val YEAR_REVIEW_LARGE_TEXT_SCALE = 1.3f
