@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_partial
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_ready
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_plan_unavailable
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_profiles
import app.tandemforactual.ui.generated.resources.insights_year_review_savings_goal_progress
import app.tandemforactual.ui.generated.resources.insights_year_review_snapshot_today
import app.tandemforactual.ui.generated.resources.insights_year_review_tandem_snapshot
import app.tandemforactual.ui.generated.resources.planning_debt_months
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberYearReviewTandemSnapshot(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
): YearReviewTandemSnapshot {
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
    return snapshot
}

@Composable
internal fun YearReviewTandemSnapshot(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
) {
    if (snapshot.hasContent) YearReviewTandemSnapshotCard(state, snapshot)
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
internal fun YearReviewTandemSnapshotCard(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
) {
    SectionCard(
        stringResource(Res.string.insights_year_review_tandem_snapshot),
        stringResource(Res.string.insights_year_review_snapshot_today),
    ) {
        SectionCardBody {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                if (snapshot.goals > 0) {
                    SnapshotLine(
                        stringResource(
                            Res.string.insights_year_review_savings_goal_progress,
                            snapshot.goals,
                            snapshot.completedGoals,
                        ),
                    )
                }
                if (snapshot.debtAccounts > 0) YearReviewDebtLine(snapshot)
                if (snapshot.retirementPlans > 0) {
                    SnapshotLine(
                        stringResource(Res.string.insights_year_review_retirement_profiles, snapshot.retirementPlans),
                    )
                }
                if (snapshot.investmentHoldings > 0) {
                    SnapshotLine(
                        stringResource(Res.string.insights_year_review_brokerage_holdings, snapshot.investmentHoldings),
                    )
                    snapshot.investmentTotalMinor?.let {
                        SnapshotDetail(
                            state.maskedCurrency(it),
                            Res.string.insights_year_review_brokerage_holdings_total,
                        )
                    }
                }
                if (snapshot.cryptoHoldings > 0) {
                    SnapshotLine(
                        stringResource(Res.string.insights_year_review_crypto_holdings, snapshot.cryptoHoldings),
                    )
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
                stringResource(
                    Res.string.insights_year_review_debt_plan_partial,
                    snapshot.readyAccounts,
                    snapshot.debtAccounts,
                )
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
