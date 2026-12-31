@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.FloatingAction
import app.tandemforactual.ui.app.FloatingTransactionAction
import app.tandemforactual.ui.app.PageAboveFloatingActions
import app.tandemforactual.ui.core.session.shouldShowBudgetCreateAction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.budget.floatingActionsHidden
import app.tandemforactual.ui.feature.budget.scrollStep
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add_category_group
import app.tandemforactual.ui.generated.resources.budget_add_group
import org.jetbrains.compose.resources.stringResource

/** Below this width, scaled by the text size, "Add group" shows only its icon so "Add transaction" keeps its label. */
private val DOCK_LABELS_MIN_WIDTH = 360.dp

/** Floating "Add group" and new-transaction buttons on the budget screen. */
@Composable
internal fun BudgetActionDock(
    visible: Boolean,
    readOnlyMode: Boolean,
    showTransactionAction: Boolean,
    actionsCompact: Boolean,
    onAddGroup: () -> Unit,
    onNewTransaction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val groupLabelFits = maxWidth >= DOCK_LABELS_MIN_WIDTH * LocalDensity.current.fontScale
        AnimatedVisibility(
            visible = visible,
            enter = tandemFloatingEnter(tandemReduceMotion),
            exit = tandemFloatingExit(tandemReduceMotion),
        ) {
            Row(
                Modifier
                    .padding(end = TandemSpacing.large, bottom = TandemSpacing.large),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingAction(
                    compact = actionsCompact || !groupLabelFits,
                    enabled = !readOnlyMode,
                    label = stringResource(Res.string.budget_add_group),
                    contentDescription = stringResource(Res.string.budget_add_category_group),
                    icon = ConceptIcons.categoryGroup,
                    outlined = true,
                    onClick = onAddGroup,
                )
                if (showTransactionAction) {
                    FloatingTransactionAction(
                        compact = actionsCompact,
                        enabled = !readOnlyMode,
                        onClick = onNewTransaction,
                    )
                }
            }
        }
    }
}

/** Whether the create buttons show on the Budget screen: in a live budget, and not while reordering. */
internal fun budgetCreateShown(
    isLiveBudget: Boolean,
    reorder: BudgetReorderState,
): Boolean = shouldShowBudgetCreateAction(isLiveBudget, reorder.selectedGroupOrderId != null || reorder.selectedCategoryOrderId != null)

/** Floating actions, hidden while reordering or after scrolling down the list. */
@Composable
internal fun BudgetScreenDock(
    state: AppState,
    navigation: AppNavigation,
    showCreateActions: Boolean,
    actionDockScrolledAway: Boolean,
    modifier: Modifier,
    onAddGroup: () -> Unit,
) {
    val routeScrollState = LocalRouteScrollState.current
    val routeListState = LocalRouteLazyListState.current
    val createActionsCompact by
        remember(routeScrollState, routeListState) {
            derivedStateOf {
                (routeScrollState?.value ?: 0) > 72 ||
                    routeListState?.firstVisibleItemIndex?.let { it > 0 } == true ||
                    (routeListState?.firstVisibleItemScrollOffset ?: 0) > 72
            }
        }
    val compactHeight = currentWindowSizeInfo().compactHeight
    BudgetActionDock(
        visible = showCreateActions && !actionDockScrolledAway && !compactHeight,
        readOnlyMode = state.readOnlyMode,
        showTransactionAction = showCreateActions && !compactHeight,
        actionsCompact = createActionsCompact,
        onAddGroup = onAddGroup,
        onNewTransaction = { navigation.newTransaction(null) },
        modifier = modifier,
    )
}

@Composable
internal fun rememberActionDockScrolledAway(routeListState: LazyListState?): Boolean {
    var actionDockScrolledAway by remember { mutableStateOf(false) }
    val dockThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(routeListState, dockThresholdPx) {
        val listState = routeListState ?: return@LaunchedEffect
        var previous = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        var travel = 0f
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { current ->
            val step = scrollStep(previous, current, dockThresholdPx)
            travel = if (step == 0f || (step > 0) == (travel > 0)) travel + step else step
            actionDockScrolledAway =
                floatingActionsHidden(actionDockScrolledAway, travel, current, dockThresholdPx, !listState.canScrollForward)
            previous = current
        }
    }
    return actionDockScrolledAway
}

/** "Add group" at the end of the list, for a low window where a floating button would cover the rows. */
internal fun LazyListScope.addGroupItem(
    enabled: Boolean,
    onAddGroup: () -> Unit,
) {
    item(key = "budget-add-group") {
        TandemActionButton(
            stringResource(Res.string.budget_add_group),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            ConceptIcons.categoryGroup,
            enabled,
            onClick = onAddGroup,
        )
    }
}

/** The page under its floating buttons; a low window has none and ends its list with "Add group" instead. */
@Composable
internal fun BudgetPageWithDock(
    state: AppState,
    navigation: AppNavigation,
    createShown: Boolean,
    onAddGroup: () -> Unit,
    page: @Composable (width: Dp, onAddGroupInList: (() -> Unit)?) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val dockScrolledAway = rememberActionDockScrolledAway(LocalRouteLazyListState.current)
        val addsInList = createShown && currentWindowSizeInfo().compactHeight
        val width = maxWidth - TandemSpacing.screen * 2
        PageAboveFloatingActions(createShown && !addsInList, noButtons = addsInList) { page(width, onAddGroup.takeIf { addsInList }) }
        val dockModifier = Modifier.align(Alignment.BottomEnd).padding(bottom = bottomBarOverlap())
        BudgetScreenDock(
            state,
            navigation,
            showCreateActions = createShown,
            actionDockScrolledAway = dockScrolledAway,
            modifier = dockModifier,
            onAddGroup = onAddGroup,
        )
    }
}
