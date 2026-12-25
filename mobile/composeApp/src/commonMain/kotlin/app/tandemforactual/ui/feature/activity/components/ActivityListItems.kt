@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.activity.ActivityWindow
import app.tandemforactual.ui.core.session.activity.ActivityWindowRequest
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_choose_a_budget
import app.tandemforactual.ui.generated.resources.activity_choose_budget
import app.tandemforactual.ui.generated.resources.activity_empty_message
import app.tandemforactual.ui.generated.resources.activity_empty_title
import app.tandemforactual.ui.generated.resources.activity_open_budget
import app.tandemforactual.ui.generated.resources.activity_search_transactions
import app.tandemforactual.ui.generated.resources.error_state_retry
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import kotlinx.coroutines.flow.collect
import org.jetbrains.compose.resources.stringResource

/** Opens the window of rows Activity shows, and moves it along as the list is scrolled towards either end. */
@Composable
internal fun ActivityWindowEffects(
    mobileSession: TandemMobileSession,
    budgetId: String,
    isLiveBudget: Boolean,
    activityListState: LazyListState,
    sortOrder: ActivitySortOrder,
    payeeName: (String?) -> String,
) {
    ActivityWindowOpenEffect(mobileSession, budgetId, isLiveBudget, sortOrder, payeeName)
    ActivityWindowEdgeEffect(mobileSession, budgetId, isLiveBudget, activityListState)
}

@Composable
private fun ActivityWindowOpenEffect(
    mobileSession: TandemMobileSession,
    budgetId: String,
    isLiveBudget: Boolean,
    sortOrder: ActivitySortOrder,
    payeeName: (String?) -> String,
) {
    val currentPayeeName by rememberUpdatedState(payeeName)
    val window = mobileSession.activity.window
    LaunchedEffect(isLiveBudget, budgetId, sortOrder) {
        val shown = window.budgetId == budgetId && window.request?.order == sortOrder && window.rows.isNotEmpty()
        if (isLiveBudget && !shown) window.open(budgetId, ActivityWindowRequest(sortOrder) { currentPayeeName(it) })
    }
}

@Composable
private fun ActivityWindowEdgeEffect(
    mobileSession: TandemMobileSession,
    budgetId: String,
    isLiveBudget: Boolean,
    activityListState: LazyListState,
) {
    val window = mobileSession.activity.window
    LaunchedEffect(activityListState, isLiveBudget, budgetId) {
        if (!isLiveBudget) return@LaunchedEffect
        snapshotFlow { windowEdges(activityListState) }.collect { first ->
            var edges = first
            while (loadAtEdges(window, budgetId, edges)) {
                withFrameNanos { }
                withFrameNanos { }
                edges = windowEdges(activityListState)
            }
        }
    }
}

private fun windowEdges(listState: LazyListState): Pair<Boolean, Boolean> {
    val layout = listState.layoutInfo
    val total = layout.totalItemsCount
    val first = layout.visibleItemsInfo.firstOrNull()?.index ?: total
    val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
    return (total > 0 && first <= WINDOW_EDGE_ROWS + ACTIVITY_HEADER_ITEMS) to (total > 0 && last >= total - WINDOW_EDGE_ROWS)
}

private fun List<BudgetRecordEntity>.edges() = Triple(size, firstOrNull()?.recordId, lastOrNull()?.recordId)

/** Loads towards each edge the view is near, and says whether it loaded, so the edges are looked at again. */
private suspend fun loadAtEdges(
    window: ActivityWindow,
    budgetId: String,
    edges: Pair<Boolean, Boolean>,
): Boolean {
    if (window.error != null) return false
    val older = edges.second && window.hasOlder
    val newer = edges.first && window.hasNewer
    val before = window.rows.edges()
    if (older) window.loadOlder(budgetId)
    if (newer) window.loadNewer(budgetId)
    return (older || newer) && window.error == null && window.rows.edges() != before
}

private const val WINDOW_EDGE_ROWS = 8

/** The search card, the sync notice and the sort control above the first row. */
private const val ACTIVITY_HEADER_ITEMS = 3

/** The card that opens transaction search. */
internal fun LazyListScope.activitySearchEntryItem(onClick: () -> Unit) {
    item(key = "activity-search-entry") {
        SurfaceCard(
            Modifier.padding(bottom = TandemSpacing.small),
            onClick = onClick,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(TandemSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            ) {
                Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.accent)
                Text(
                    stringResource(Res.string.activity_search_transactions),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Lucide.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = tandemPalette.muted,
                )
            }
        }
    }
}

/** Shown when there are no transactions, or no budget is open yet. */
internal fun LazyListScope.activityEmptyItem(
    isLiveBudget: Boolean,
    navigation: AppNavigation,
) {
    item(key = "activity-empty") {
        EmptyStateCard(
            stringResource(if (isLiveBudget) Res.string.activity_empty_title else Res.string.activity_choose_a_budget),
            stringResource(if (isLiveBudget) Res.string.activity_empty_message else Res.string.activity_open_budget),
            actionLabel = stringResource(Res.string.activity_choose_budget).takeIf { !isLiveBudget },
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) }.takeIf { !isLiveBudget },
        )
    }
}

/** A spinner while the next page loads, or a retry button when it failed; empty otherwise. */
internal fun LazyListScope.activityPageStatusItem(
    mobileSession: TandemMobileSession,
    onRetry: () -> Unit,
) {
    item(key = "activity-page-status", contentType = "activity-page-status") {
        val window = mobileSession.activity.window
        if (window.error != null) {
            TandemActionButton(
                stringResource(Res.string.error_state_retry),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                icon = Lucide.RefreshCw,
                enabled = !window.isLoading,
                loading = window.isLoading,
                onClick = onRetry,
            )
        } else if (window.isLoading) {
            Box(Modifier.fillMaxWidth().padding(TandemSpacing.medium), contentAlignment = Alignment.Center) {
                TandemLoadingIndicator(Modifier.size(22.dp), tandemPalette.accent, 2.dp)
            }
        }
    }
}
