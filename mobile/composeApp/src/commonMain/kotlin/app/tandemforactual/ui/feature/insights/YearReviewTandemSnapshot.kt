@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.ProgressRing
import app.tandemforactual.ui.design.feedback.ProgressRingStyle
import app.tandemforactual.ui.design.sheets.rememberFocusComeback
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_as_of_today
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_holdings_total
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_caption
import app.tandemforactual.ui.generated.resources.insights_year_review_goals_caption
import app.tandemforactual.ui.generated.resources.insights_year_review_goals_figure
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_profiles
import app.tandemforactual.ui.generated.resources.planning_debt_months
import app.tandemforactual.ui.generated.resources.retirement_outlook_edit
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
    val goalProgress: List<Float> = emptyList(),
) {
    val hasContent: Boolean
        get() = goals > 0 || hasCompleteDebtEstimate || investmentHoldings > 0 || cryptoHoldings > 0

    val hasCompleteDebtEstimate: Boolean
        get() = debtAccounts > 0 && readyAccounts == debtAccounts && payoffMonths != null
}

/** Goals, debts, holdings and retirement as they stand today, one raised tile each, two tiles to a part. */
@Composable
internal fun yearReviewPlanAtoms(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
    navigation: AppNavigation,
): List<YearReviewAtom> {
    if (!snapshot.hasContent && snapshot.retirementPlans == 0) return emptyList()
    val perRow = if (LocalDensity.current.fontScale >= YEAR_REVIEW_LARGE_TEXT_SCALE) 1 else 2
    val edit = rememberFocusComeback()
    val tiles =
        yearReviewPlanTiles(state, snapshot, edit.point) {
            edit.leaving()
            navigation.open(AppRoute.RETIREMENT_SETUP)
        }
    return tiles.chunked(perRow).mapIndexed { index, row ->
        YearReviewAtom {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small.yearReviewDrawnIn())) {
                if (index == 0) YearReviewCaption(stringResource(Res.string.insights_year_review_as_of_today))
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
                    row.forEach { it(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun yearReviewPlanTiles(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
    editPoint: Modifier,
    onEditRetirement: () -> Unit,
): List<@Composable (Modifier) -> Unit> {
    val tiles = mutableListOf<@Composable (Modifier) -> Unit>()
    if (snapshot.goals > 0) tiles += { YearReviewGoalsTile(snapshot, it) }
    if (snapshot.hasCompleteDebtEstimate) tiles += { YearReviewDebtTile(snapshot, it) }
    if (snapshot.investmentHoldings > 0) {
        tiles += {
            YearReviewHoldingsTile(
                stringResource(Res.string.insights_year_review_brokerage_holdings),
                snapshot.investmentHoldings,
                snapshot.investmentTotalMinor?.let { total ->
                    stringResource(Res.string.insights_year_review_brokerage_holdings_total, state.maskedCurrency(total))
                },
                it,
            )
        }
    }
    if (snapshot.cryptoHoldings > 0) {
        tiles += {
            YearReviewHoldingsTile(
                stringResource(Res.string.insights_year_review_crypto_holdings),
                snapshot.cryptoHoldings,
                snapshot.cryptoTotalMinor?.let { total ->
                    stringResource(Res.string.insights_year_review_crypto_holdings_total, state.maskedCurrency(total))
                },
                it,
            )
        }
    }
    if (snapshot.retirementPlans > 0) {
        tiles += { tile ->
            YearReviewPlanTile(tile) {
                YearReviewPlanWords(
                    snapshot.retirementPlans.toString(),
                    stringResource(Res.string.insights_year_review_retirement_profiles),
                )
                TandemActionButton(
                    stringResource(Res.string.retirement_outlook_edit),
                    TandemActionButtonTone.NEUTRAL,
                    modifier = editPoint,
                    onClick = onEditRetirement,
                )
            }
        }
    }
    return tiles
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearReviewGoalsTile(
    snapshot: YearReviewTandemSnapshot,
    modifier: Modifier,
) {
    val reveal = rememberYearReviewReveal()
    val description = stringResource(Res.string.insights_year_review_goals_caption)
    val figure = stringResource(Res.string.insights_year_review_goals_figure, snapshot.completedGoals, snapshot.goals)
    // One sentence for the tile; its rings would each repeat the caption.
    YearReviewPlanTile(modifier.clearAndSetSemantics { contentDescription = "$figure $description" }) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            snapshot.goalProgress.forEach { progress ->
                ProgressRing(
                    progress * reveal.grown(),
                    tandemPalette.positive,
                    description,
                    GOAL_RING,
                    ProgressRingStyle(yearReviewTrack, TandemSpacing.extraSmall, TandemMotion.REVEAL_MILLIS, revealFromZero = false),
                )
            }
        }
        YearReviewPlanWords(figure, description)
    }
}

@Composable
private fun YearReviewDebtTile(
    snapshot: YearReviewTandemSnapshot,
    modifier: Modifier,
) {
    val months = snapshot.payoffMonths ?: return
    YearReviewPlanTile(modifier) {
        YearReviewPlanWords(
            pluralStringResource(Res.plurals.planning_debt_months, months, months),
            stringResource(Res.string.insights_year_review_debt_caption, snapshot.debtAccounts),
        )
    }
}

@Composable
private fun YearReviewHoldingsTile(
    label: String,
    count: Int,
    total: String?,
    modifier: Modifier,
) {
    YearReviewPlanTile(modifier) {
        YearReviewPlanWords(count.toString(), label)
        total?.let { Text(it, color = tandemPalette.muted, fontSize = TandemTypography.compactBody) }
    }
}

@Composable
private fun YearReviewPlanTile(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    SurfaceCard(modifier.semantics(mergeDescendants = true) {}, animateSizeChanges = false) {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            content = content,
        )
    }
}

@Composable
private fun YearReviewPlanWords(
    figure: String,
    caption: String,
) {
    Column {
        Text(
            figure,
            color = tandemPalette.text,
            fontSize = TandemTypography.amount,
            fontWeight = FontWeight.Bold,
            fontFamily = tandemAlloFamily(),
        )
        Text(caption, color = tandemPalette.muted, fontSize = TandemTypography.body)
    }
}

private val GOAL_RING = 36.dp
