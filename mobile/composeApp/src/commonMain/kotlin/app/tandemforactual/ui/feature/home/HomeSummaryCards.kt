@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.trackingMonthFigures
import app.tandemforactual.ui.core.state.uncategorized
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.core.ui.TransactionAmount
import app.tandemforactual.ui.core.ui.activityTransactionLeading
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.home_overspent
import app.tandemforactual.ui.generated.resources.home_saved
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.home_to_review
import app.tandemforactual.ui.generated.resources.section_see_all
import app.tandemforactual.ui.generated.resources.sync_open_label
import app.tandemforactual.ui.generated.resources.sync_review
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What's left to budget, or for tracking budgets the month's result, with a link to the budget. */
@Composable
internal fun BudgetSummaryCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
    money: @Composable (Long) -> Unit,
) {
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(Res.string.sync_open_label),
        onClick = { navigation.selectTab(AppRoute.BUDGET) },
    ) {
        val (label, amount) = homeBudgetFigure(state.isTrackingBudget, month)
        ListRow(
            stringResource(label),
            trailingContent = { money(amount) },
            leading = RowLeading.None,
            options = ListRowOptions(showChevron = false),
        )
    }
}

/** A Home module that still needs setting up, with a button to set it up. */
@Composable
internal fun HomeSetupCard(
    module: HomeModule,
    editors: PlanningEditors,
    navigation: AppNavigation,
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(module.title()),
                color = tandemPalette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
            Text(stringResource(module.detail()), color = tandemPalette.muted, fontSize = TandemTypography.caption)
            SecondaryButton(stringResource(Res.string.home_set_up), Modifier.fillMaxWidth()) {
                if (module == HomeModule.SAVINGS_GOALS) editors.editGoal(null) else navigation.selectTab(module.setupRoute())
            }
        }
    }
}

/** The first few uncategorized transactions waiting for review. */
@Composable
internal fun ReviewInboxCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    items: List<TransactionItem>,
) {
    SectionCard(
        stringResource(module.title()),
        pluralStringResource(Res.plurals.home_to_review, items.size, items.size),
        stringResource(Res.string.sync_review),
        onClick = { navigation.open(AppRoute.REVIEW_TRANSACTIONS) },
    ) {
        items.take(REVIEW_PREVIEW_ROWS).forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.payee,
                listOf(item.dateLabel, item.account).filter(String::isNotBlank).joinToString(" · "),
                leading = activityTransactionLeading(item),
                trailingContent = { TransactionAmount(item, state.privacyModeEnabled, state.currencyFractionDigitsForDisplay) },
                onClick = {
                    openTransaction(state, navigation, item, isLive = true)
                },
            )
        }
    }
}

/** The latest few transactions, showing a split's lines rather than its parent, as Activity does. */
@Composable
internal fun RecentActivityCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    transactions: List<TransactionItem>,
) {
    SectionCard(
        stringResource(module.title()),
        null,
        stringResource(Res.string.section_see_all),
        onClick = { navigation.selectTab(AppRoute.ACTIVITY) },
    ) {
        transactions.asSequence().filterNot(TransactionItem::isSplitParent).take(RECENT_ACTIVITY_ROWS).forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.payee,
                item.dateLabel,
                trailingContent = { TransactionAmount(item, state.privacyModeEnabled, state.currencyFractionDigitsForDisplay) },
                onClick = { openTransaction(state, navigation, item, isLive = true) },
                leading =
                    RowLeading.Payee(
                        item.payee,
                        state.categoryIconFor(item),
                    ),
            )
        }
    }
}

/** Where a module's skippable setup lives when it isn't a sheet on Home. */
internal fun HomeModule.setupRoute(): AppRoute = if (this == HomeModule.DEBT_OVERVIEW) AppRoute.ACCOUNTS else AppRoute.BUDGET

/** The budget card's one figure: to budget for an envelope budget, or this month's savings for a tracking one. */
internal fun homeBudgetFigure(
    isTrackingBudget: Boolean,
    month: LiveBudgetMonthSummary?,
): Pair<StringResource, Long> =
    if (isTrackingBudget) {
        val figures = trackingMonthFigures(month?.groups.orEmpty())
        (if (figures.savedMinor < 0) Res.string.home_overspent else Res.string.home_saved) to figures.savedMinor
    } else {
        Res.string.budget_to_budget to (month?.toBudgetMinor ?: 0)
    }

private const val REVIEW_PREVIEW_ROWS = 3

private const val RECENT_ACTIVITY_ROWS = 4

@Composable
internal fun HomeToBudgetEntry(
    toBudget: Long,
    state: AppState,
    settings: BudgetDisplaySettings?,
    navigation: AppNavigation,
    onAutoAssign: () -> Unit,
) {
    HomeToBudgetCard(
        toBudget,
        settings,
        state.privacyModeEnabled,
        onOpenBudget = { navigation.selectTab(AppRoute.BUDGET) },
        onAutoAssign = onAutoAssign.takeUnless { state.readOnlyMode },
    )
}
