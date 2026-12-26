@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.data.planning.DebtInput
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.HoldingsMath
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.cards.StatTileRow
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.planning.debtPayoffExtra
import app.tandemforactual.ui.feature.planning.debtPayoffExtraSteps
import app.tandemforactual.ui.feature.retirement.RetirementGlance
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_biggest_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_by_category
import app.tandemforactual.ui.generated.resources.insights_year_review_by_payee
import app.tandemforactual.ui.generated.resources.insights_year_review_category_month
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_day_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_partial
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_ready
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_unavailable
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_empty_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_full_year
import app.tandemforactual.ui.generated.resources.insights_year_review_highest_month
import app.tandemforactual.ui.generated.resources.insights_year_review_income
import app.tandemforactual.ui.generated.resources.insights_year_review_income_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_investment_history_note
import app.tandemforactual.ui.generated.resources.insights_year_review_left_after_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_monthly_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_most_expensive_day
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_fell
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_rose
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_steady
import app.tandemforactual.ui.generated.resources.insights_year_review_no_payees
import app.tandemforactual.ui.generated.resources.insights_year_review_note
import app.tandemforactual.ui.generated.resources.insights_year_review_over_income
import app.tandemforactual.ui.generated.resources.insights_year_review_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_profiles
import app.tandemforactual.ui.generated.resources.insights_year_review_same_period
import app.tandemforactual.ui.generated.resources.insights_year_review_savings_goal_progress
import app.tandemforactual.ui.generated.resources.insights_year_review_savings_rate
import app.tandemforactual.ui.generated.resources.insights_year_review_show_all_years
import app.tandemforactual.ui.generated.resources.insights_year_review_show_recent_years
import app.tandemforactual.ui.generated.resources.insights_year_review_snapshot_today
import app.tandemforactual.ui.generated.resources.insights_year_review_spending
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_about_same
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_less
import app.tandemforactual.ui.generated.resources.insights_year_review_spending_more
import app.tandemforactual.ui.generated.resources.insights_year_review_tandem_snapshot
import app.tandemforactual.ui.generated.resources.insights_year_review_through_date
import app.tandemforactual.ui.generated.resources.insights_year_review_title
import app.tandemforactual.ui.generated.resources.insights_year_review_unlocking_soon
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_title
import app.tandemforactual.ui.generated.resources.insights_year_review_wealth_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_year
import app.tandemforactual.ui.generated.resources.insights_year_review_year_over_year
import app.tandemforactual.ui.generated.resources.insights_year_review_year_subtitle
import app.tandemforactual.ui.generated.resources.insights_year_review_zero
import app.tandemforactual.ui.generated.resources.loading_content_failed
import app.tandemforactual.ui.generated.resources.planning_debt_months
import com.composables.icons.lucide.ArrowUpRight
import kotlin.math.abs
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewHero(
    state: AppState,
    report: YearReviewFigures,
) {
    val positive = report.netAfterSpendingMinor >= 0L
    SurfaceCard(highlighted = true) {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            Text(
                stringResource(Res.string.insights_year_review_year, report.year),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
            Text(
                state.maskedCurrency(abs(report.netAfterSpendingMinor)),
                color = if (positive) tandemPalette.positive else tandemPalette.negative,
                fontSize = TandemTypography.amount,
                fontWeight = FontWeight.SemiBold,
                fontFamily = tandemAlloFamily(),
                style = tabularTextStyle,
            )
            Text(
                stringResource(
                    if (positive) {
                        Res.string.insights_year_review_left_after_spending
                    } else {
                        Res.string.insights_year_review_over_income
                    },
                ),
                color = tandemPalette.muted,
                fontSize = TandemTypography.body,
            )
        }
    }
}

@Composable
internal fun YearReviewTotals(
    state: AppState,
    report: YearReviewFigures,
) {
    BoxWithConstraints {
        val stackTiles = maxWidth < 560.dp || LocalDensity.current.fontScale >= 1.3f
        val tiles =
            listOf(
                YearReviewTotalTile(
                    stringResource(Res.string.insights_year_review_income),
                    state.maskedCurrency(report.incomeMinor),
                    stringResource(Res.string.insights_year_review_income_detail),
                    amount = true,
                ),
                YearReviewTotalTile(
                    stringResource(Res.string.insights_year_review_spending),
                    state.maskedCurrency(report.spendingMinor),
                    stringResource(Res.string.insights_year_review_spending_detail),
                    amount = true,
                ),
                YearReviewTotalTile(
                    stringResource(Res.string.insights_year_review_payments),
                    report.purchaseCount.toString(),
                    report.savingsRatePercent?.let { stringResource(Res.string.insights_year_review_savings_rate, it) }
                        ?: stringResource(Res.string.insights_year_review_zero),
                ),
            )
        if (stackTiles) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                tiles.forEach { tile -> YearReviewTotalCard(tile, Modifier.fillMaxWidth()) }
            }
        } else {
            StatTileRow {
                tiles.forEach { tile -> YearReviewTotalCard(tile, Modifier.weight(1f)) }
            }
        }
    }
}

private data class YearReviewTotalTile(
    val label: String,
    val value: String,
    val detail: String,
    val amount: Boolean = false,
)

@Composable
private fun YearReviewTotalCard(
    tile: YearReviewTotalTile,
    modifier: Modifier,
) {
    StatTile(
        tile.label,
        tile.value,
        tile.detail,
        modifier,
        amount = tile.amount,
        valueFontSize = if (tile.amount) TandemTypography.compactBody else TandemTypography.cardTitle,
        valueMaxLines = if (tile.amount) 1 else Int.MAX_VALUE,
    )
}

@Composable
internal fun YearReviewMonthly(
    state: AppState,
    report: YearReviewFigures,
) {
    val max = report.months.maxOfOrNull { it.spendingMinor.coerceAtLeast(0L) }?.coerceAtLeast(1L) ?: 1L
    val highestMonth = report.months.maxByOrNull { it.spendingMinor }?.takeIf { it.spendingMinor > 0L }
    SectionCard(
        stringResource(Res.string.insights_year_review_monthly_spending),
        highestMonth?.let {
            stringResource(Res.string.insights_year_review_highest_month, formatShortMonthName(it.month))
        },
    ) {
        YearReviewMonthBars(state, report, max, highestMonth)
    }
    report.previousYear?.let { YearReviewYearComparison(state, report, it) }
}

@Composable
private fun YearReviewMonthBars(
    state: AppState,
    report: YearReviewFigures,
    max: Long,
    highestMonth: YearReviewMonth?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium)) {
        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                report.months.forEach { month ->
                    val fraction = (month.spendingMinor.coerceAtLeast(0L).toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            formatShortMonthName(month.month),
                            color = tandemPalette.text,
                            fontSize = TandemTypography.body,
                        )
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
                                    Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .background(monthBarColor(month, highestMonth)),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(116.dp),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
                verticalAlignment = Alignment.Bottom,
            ) {
                report.months.forEach { month ->
                    val fraction = (month.spendingMinor.coerceAtLeast(0L).toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    val barDescription =
                        stringResource(
                            Res.string.insights_year_review_category_month,
                            formatShortMonthName(month.month),
                            state.maskedCurrency(month.spendingMinor),
                        )
                    Column(
                        Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                            contentDescription = barDescription
                        },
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
                        Text(
                            formatShortMonthName(month.month),
                            color = tandemPalette.muted,
                            fontSize = TandemTypography.label,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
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

@Composable
private fun YearReviewYearComparison(
    state: AppState,
    report: YearReviewFigures,
    previous: YearReviewComparison,
) {
    val change = report.spendingMinor - previous.spendingMinor
    val reference = maxOf(abs(report.spendingMinor.toDouble()), abs(previous.spendingMinor.toDouble()))
    val aboutSame =
        change == 0L || (reference > 0.0 && abs(change.toDouble()) <= reference * YEAR_REVIEW_SAME_SPENDING_SHARE)
    val message = yearOverYearMessage(state, report.year, change, aboutSame)
    val isPartialYear = report.throughDate < "${report.year}-12-31"
    val period =
        if (isPartialYear) {
            Res.string.insights_year_review_same_period
        } else {
            Res.string.insights_year_review_full_year
        }
    SectionCard(stringResource(Res.string.insights_year_review_year_over_year), stringResource(period)) {
        SectionCardBody {
            Text(message, color = tandemPalette.text, fontSize = TandemTypography.body)
        }
    }
}

@Composable
private fun yearOverYearMessage(
    state: AppState,
    year: Int,
    change: Long,
    aboutSame: Boolean,
): String =
    when {
        aboutSame -> {
            stringResource(Res.string.insights_year_review_spending_about_same, year - 1)
        }

        change > 0L -> {
            stringResource(Res.string.insights_year_review_spending_more, state.maskedCurrency(change), year - 1)
        }

        else -> {
            stringResource(Res.string.insights_year_review_spending_less, state.maskedCurrency(abs(change)), year - 1)
        }
    }

private const val YEAR_REVIEW_SAME_SPENDING_SHARE = 0.01
