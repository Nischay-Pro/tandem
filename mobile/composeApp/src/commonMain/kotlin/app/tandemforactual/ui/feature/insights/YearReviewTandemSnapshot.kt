@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
internal fun YearReviewTandemSnapshot(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
) {
    val budgetId = state.selectedBudgetId
    val cryptoHoldings by remember(budgetId, mobileSession) {
        mobileSession.planning.planningStore(budgetId)?.cryptoHoldings() ?: flowOf(emptyList())
    }.collectAsState(emptyList())
    val snapshot =
        remember(
            budgetId,
            state.budgetCurrencyCode,
            state.cryptoPricesEnabled,
            state.planningInputs,
            mobileSession.planning.savingsGoals,
            mobileSession.planning.debtTerms,
            mobileSession.planning.retirementProfiles,
            mobileSession.planning.holdings,
            mobileSession.planning.accountCurrencies,
            mobileSession.planning.exchangeRates,
            liveAccounts,
            liveBudgetMonth,
            cryptoHoldings,
        ) {
            buildYearReviewTandemSnapshot(state, mobileSession, liveAccounts, liveBudgetMonth, cryptoHoldings)
        }
    if (!snapshot.hasContent) return
    YearReviewTandemSnapshotCard(state, snapshot)
}

internal data class YearReviewTandemSnapshot(
    val goals: Int,
    val completedGoals: Int,
    val debtAccounts: Int,
    val readyAccounts: Int,
    val payoffMonths: Int?,
    val retirementPlans: Int,
    val investmentHoldings: Int,
    val investmentTotalMinor: Long?,
    val cryptoHoldings: Int,
    val cryptoTotalMinor: Long?,
) {
    val hasContent: Boolean
        get() = goals + debtAccounts + retirementPlans + investmentHoldings + cryptoHoldings > 0
}

@Composable
private fun YearReviewTandemSnapshotCard(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
) {
    SectionCard(
        stringResource(Res.string.insights_year_review_tandem_snapshot),
        stringResource(Res.string.insights_year_review_snapshot_today),
    ) {
        SectionCardBody {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                if (snapshot.goals >
                    0
                ) {
                    SnapshotLine(
                        stringResource(Res.string.insights_year_review_savings_goal_progress, snapshot.goals, snapshot.completedGoals),
                    )
                }
                if (snapshot.debtAccounts > 0) YearReviewDebtLine(snapshot)
                if (snapshot.retirementPlans >
                    0
                ) {
                    SnapshotLine(stringResource(Res.string.insights_year_review_retirement_profiles, snapshot.retirementPlans))
                }
                if (snapshot.investmentHoldings > 0) {
                    SnapshotLine(stringResource(Res.string.insights_year_review_brokerage_holdings, snapshot.investmentHoldings))
                    snapshot.investmentTotalMinor?.let {
                        SnapshotDetail(
                            state.maskedCurrency(it),
                            Res.string.insights_year_review_brokerage_holdings_total,
                        )
                    }
                }
                if (snapshot.cryptoHoldings > 0) {
                    SnapshotLine(stringResource(Res.string.insights_year_review_crypto_holdings, snapshot.cryptoHoldings))
                    snapshot.cryptoTotalMinor?.let {
                        SnapshotDetail(
                            state.maskedCurrency(it),
                            Res.string.insights_year_review_crypto_holdings_total,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YearReviewDebtLine(snapshot: YearReviewTandemSnapshot) {
    val detail =
        when {
            snapshot.readyAccounts != snapshot.debtAccounts -> {
                stringResource(Res.string.insights_year_review_debt_plan_partial, snapshot.readyAccounts, snapshot.debtAccounts)
            }

            snapshot.payoffMonths != null -> {
                pluralStringResource(Res.plurals.planning_debt_months, snapshot.payoffMonths, snapshot.payoffMonths)
            }

            else -> {
                stringResource(Res.string.insights_year_review_debt_plan_unavailable)
            }
        }
    SnapshotLine(stringResource(Res.string.insights_year_review_debt_plan_ready, snapshot.debtAccounts, detail))
}

@Composable
private fun SnapshotLine(text: String) {
    Text(text, color = tandemPalette.text, fontSize = TandemTypography.body)
}

@Composable
private fun SnapshotDetail(
    amount: String,
    label: org.jetbrains.compose.resources.StringResource,
) {
    Text(stringResource(label, amount), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
}
