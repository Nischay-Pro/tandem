@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.DragReorderState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.budgetReorderStatus
import app.tandemforactual.ui.core.session.budget.clearBudgetReorderMessage
import app.tandemforactual.ui.core.session.budget.moveBudgetAccount
import app.tandemforactual.ui.core.session.budgetOrderForScreen
import app.tandemforactual.ui.core.state.AccountSort
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.itemTargetIdAfterMove
import app.tandemforactual.ui.core.state.reorderItemToIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun rememberAccountReorder(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
): AccountReorder {
    val scope = rememberCoroutineScope()
    val serverAccountOrder = remember(liveAccounts) { sortAccountsForList(liveAccounts).map { it.id } }
    val accountOrderStatus = mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, ACCOUNTS_SCOPE)
    val queuedAccountMoves =
        mobileSession
            .budgetQueue
            .budgetReorderMovesFor(state.selectedBudgetId, ACCOUNTS_SCOPE)
            .filter { it.kind == BudgetReorderKind.MOVE_ACCOUNT }
    val queuedAccountOrder = budgetOrderForScreen(serverAccountOrder, accountOrderStatus, queuedAccountMoves)
    val selectedAccountOrderId = rememberSaveable(state.selectedBudgetId) { mutableStateOf<String?>(null) }
    val dragReorder = remember(state.selectedBudgetId) { DragReorderState() }
    return AccountReorder(state, mobileSession, scope, serverAccountOrder, queuedAccountOrder, dragReorder, selectedAccountOrderId)
}

/** Account ordering for the list: queued moves, drag state and the reorder selection. */
internal class AccountReorder(
    private val state: AppState,
    private val mobileSession: TandemMobileSession,
    private val scope: CoroutineScope,
    private val serverOrder: List<String>,
    val queuedOrder: List<String>,
    val drag: DragReorderState,
    selectedAccountOrderId: MutableState<String?>,
) {
    var selectedAccountOrderId by selectedAccountOrderId

    private fun latestOrder(): List<String> =
        drag.displayOrder
            ?: drag.currentOrder(
                budgetOrderForScreen(
                    serverOrder,
                    mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, ACCOUNTS_SCOPE),
                    mobileSession
                        .budgetQueue
                        .budgetReorderMovesFor(state.selectedBudgetId, ACCOUNTS_SCOPE)
                        .filter { it.kind == BudgetReorderKind.MOVE_ACCOUNT },
                ),
            )

    fun enqueueMove(
        accountId: String,
        direction: Int,
        movableAccountIds: List<String>,
    ) {
        val currentOrder = latestOrder()
        val currentGroupOrder = currentOrder.filter { it in movableAccountIds }
        val nextGroupOrder = reorderItemToIndex(currentGroupOrder, accountId, currentGroupOrder.indexOf(accountId) + direction)
        if (nextGroupOrder == currentGroupOrder) return
        val nextFullOrder = reorderAccountsWithinSlots(currentOrder, movableAccountIds, nextGroupOrder)
        scope.launch {
            mobileSession.budgetQueue.clearBudgetReorderMessage(state.selectedBudgetId, ACCOUNTS_SCOPE)
            mobileSession.budgetEdits.moveBudgetAccount(
                state.selectedBudgetId,
                accountId,
                itemTargetIdAfterMove(nextGroupOrder, accountId),
                state.encryptedPassword.takeIf(String::isNotBlank),
                nextFullOrder,
                baseOrder = serverOrder,
            )
        }
    }

    /** Saves [sort] as the budget's account order, so Actual and other devices show it too. */
    fun applySort(
        sort: AccountSort,
        ordered: List<LiveAccountSummary>,
    ) {
        val next = sortAccountsForBudget(ordered, sort).map { it.id }
        val current = actualAccountOrder(ordered)
        if (next.isEmpty() || next == current) return
        scope.launch {
            mobileSession.budgetQueue.clearBudgetReorderMessage(state.selectedBudgetId, ACCOUNTS_SCOPE)
            mobileSession.budgetEdits.moveBudgetAccount(
                state.selectedBudgetId,
                next.first(),
                next.getOrNull(1),
                state.encryptedPassword.takeIf(String::isNotBlank),
                next,
                baseOrder = current,
            )
        }
    }

    fun startDrag(
        accountId: String,
        movableAccountIds: List<String>,
    ) {
        selectedAccountOrderId = accountId
        mobileSession.budgetQueue.clearBudgetReorderMessage(state.selectedBudgetId, ACCOUNTS_SCOPE)
        mobileSession.feedback.clearBudgetActionMessage()
        val fullOrder = latestOrder()
        drag.start(
            itemOrder = fullOrder.filter { it in movableAccountIds },
            itemId = accountId,
            fullDisplayOrder = fullOrder,
        )
    }

    fun dragBy(
        accountId: String,
        movableAccountIds: List<String>,
        delta: Float,
    ) {
        if (drag.draggedItemId == accountId) {
            drag.dragBy(delta) { groupOrder, fullOrder ->
                reorderAccountsWithinSlots(fullOrder, movableAccountIds, groupOrder)
            }
        }
    }

    fun dropDrag(accountId: String) {
        drag.finish()?.let { result ->
            if (result.itemId == accountId && result.finalOrder != result.startingOrder) {
                scope.launch {
                    val saved =
                        mobileSession.budgetEdits.moveBudgetAccount(
                            state.selectedBudgetId,
                            result.itemId,
                            itemTargetIdAfterMove(result.finalOrder, result.itemId),
                            state.encryptedPassword.takeIf(String::isNotBlank),
                            result.finalDisplayOrder,
                            baseOrder = serverOrder,
                        )
                    if (!saved) drag.releaseHeldDrop()
                }
            }
        }
    }
}

/** Runs a sort chosen from the accounts menu once the screen has the current order. */
@Composable
internal fun AccountSortEffect(
    state: AppState,
    reorder: AccountReorder,
    ordered: List<LiveAccountSummary>,
) {
    val requested =
        state.accountsRequestedAction?.removePrefix("sort:")?.takeIf {
            state.accountsRequestedAction?.startsWith("sort:") ==
                true
        }
    LaunchedEffect(ordered) { state.accountsActiveSort = activeAccountSort(ordered) }
    LaunchedEffect(requested) {
        if (requested == null) return@LaunchedEffect
        state.accountsRequestedAction = null
        if (requested == "custom") {
            state.accountsActiveSort = null
            return@LaunchedEffect
        }
        val sort = AccountSort.entries.firstOrNull { it.name == requested } ?: return@LaunchedEffect
        reorder.applySort(sort, ordered)
    }
}
