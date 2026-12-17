@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budget.undoBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.resolveCategoryId
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.core.ui.categoryBalances
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_category_deleted_notice
import app.tandemforactual.ui.generated.resources.budget_continue
import app.tandemforactual.ui.generated.resources.budget_delete_category
import app.tandemforactual.ui.generated.resources.budget_delete_category_in_use
import app.tandemforactual.ui.generated.resources.budget_delete_category_message
import app.tandemforactual.ui.generated.resources.budget_delete_category_nothing_to_move
import app.tandemforactual.ui.generated.resources.budget_delete_named
import app.tandemforactual.ui.generated.resources.budget_keep_category
import app.tandemforactual.ui.generated.resources.budget_leave_unassigned
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.budget_move_transactions_to
import app.tandemforactual.ui.generated.resources.budget_unassigned
import com.composables.icons.lucide.CircleSlash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sheet for choosing where a deleted category's transactions and budgeted amounts go, shown only when it has any. */
@Composable
internal fun DeleteCategorySheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
    sheets: CategoryDetailSheetState,
) {
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) sheets.showDeleteDialog = false },
        onDismissed = {},
    ) {
        if (category != null) {
            SurfaceCard(
                Modifier
                    .padding(horizontal = TandemSpacing.large)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(TandemSpacing.large),
                    verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                ) {
                    DeleteCategoryHeader(category, mobileSession) { sheets.showDeleteDialog = false }
                    InlineMessage(stringResource(Res.string.budget_delete_category_in_use, category.name), InlineMessageKind.INFO)
                    DeleteDestinationRow(state, deleteDestinations, sheets)
                    budgetActionFeedbackMessage(mobileSession)
                    DeleteCategoryActions(state, mobileSession, sheets)
                }
            }
        }
    }
}

@Composable
private fun DeleteCategoryActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    sheets: CategoryDetailSheetState,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemActionButton(
            stringResource(Res.string.budget_cancel),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.weight(1f),
            enabled = !mobileSession.isPerformingBudgetAction,
        ) { sheets.showDeleteDialog = false }
        TandemActionButton(
            stringResource(Res.string.budget_continue),
            TandemActionButtonTone.PRIMARY,
            modifier = Modifier.weight(1f),
            enabled = !state.readOnlyMode,
        ) {
            sheets.confirmCategoryDelete = true
        }
    }
}

@Composable
private fun DeleteCategoryHeader(
    category: LiveCategorySummary,
    mobileSession: TandemMobileSession,
    onClose: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
        TandemModalHeader(
            title = stringResource(Res.string.budget_delete_category),
            onClose = onClose,
            enabled = !mobileSession.isPerformingBudgetAction,
            leadingIcon = Lucide.Trash2,
        )
        Text(
            category.name,
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
    }
}

/** Where the category's transactions go, picked in the grouped category picker with Leave unassigned first. */
@Composable
private fun DeleteDestinationRow(
    state: AppState,
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
    sheets: CategoryDetailSheetState,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val leaveUnassigned = stringResource(Res.string.budget_leave_unassigned)
    val choices = remember(deleteDestinations, leaveUnassigned) { deleteDestinationChoices(deleteDestinations, leaveUnassigned) }
    val destination = deleteDestinations.firstOrNull { it.second.id == sheets.deleteDestinationId }?.second
    CompositionLocalProvider(*rowsAmongFields) {
        ListRow(
            stringResource(Res.string.budget_move_transactions_to),
            destination?.name ?: leaveUnassigned,
            leading = destination?.let { state.categoryLeading(it.id, it.name) } ?: RowLeading.Icon(Lucide.CircleSlash),
            onClick = { picking = true },
        )
    }
    CategoryPickerDialog(
        visible = picking,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.budget_move_transactions_to),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = choices.first,
                groups = choices.second,
                balances = state.categoryBalances(),
            ),
        selectedId = sheets.deleteDestinationId.orEmpty(),
        onSelect = { item ->
            sheets.deleteDestinationId = item.id.ifEmpty { null }
            picking = false
        },
        onDismiss = { picking = false },
    )
}

/** Leave unassigned, then each destination under its group's heading, for the category picker. */
internal fun deleteDestinationChoices(
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
    leaveUnassigned: String,
): Pair<List<SelectorItem>, List<SelectorGroup>> {
    val items = deleteDestinations.map { (_, category) -> SelectorItem(category.id, category.name, category.balanceMinor) }
    val groups =
        deleteDestinations
            .groupBy({ it.first }, { (_, category) -> SelectorItem(category.id, category.name, category.balanceMinor) })
            .map { (name, members) -> SelectorGroup(name, members, key = "delete-group:$name", searchByTitle = true) }
    return (listOf(SelectorItem("", leaveUnassigned)) + items) to groups
}

/** Final confirmation before a category is deleted. */
@Composable
internal fun DeleteCategoryConfirmation(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
    nothingToMove: Boolean,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
) {
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.CATEGORY, category.id)
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_delete_named, category.name),
        message =
            if (nothingToMove) {
                stringResource(Res.string.budget_delete_category_nothing_to_move)
            } else {
                stringResource(
                    Res.string.budget_delete_category_message,
                    sheets.deleteDestinationId?.let { id -> deleteDestinations.firstOrNull { it.second.id == id }?.second?.name }
                        ?: stringResource(Res.string.budget_unassigned),
                )
            },
        confirmLabel = stringResource(Res.string.budget_delete_category),
        dismissLabel = stringResource(Res.string.budget_keep_category),
        enabled = !state.readOnlyMode && !usage.isChecking,
        content = { UsageSummary(usage, UsageSubject.CATEGORY) },
        onDismissRequest = { sheets.confirmCategoryDelete = false },
        onConfirm = {
            scope.launch {
                val deleted = mobileSession.deleteCategoryWithUndo(state, category, sheets.deleteDestinationId)
                sheets.confirmCategoryDelete = false
                if (deleted) {
                    sheets.showDeleteDialog = false
                    navigation.back()
                }
            }
        },
    )
}

/** Queues the category's delete and offers Undo, which brings it back with its budgets, mappings and icon as they were. */
internal suspend fun TandemMobileSession.deleteCategoryWithUndo(
    state: AppState,
    category: LiveCategorySummary,
    transferId: String?,
): Boolean {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val icon = state.categoryIconChoice(category.id)
    if (!budgetQueue.enqueueBudgetCategoryDelete(budgetId, category.id, transferId, password)) return false
    state.setCategoryIconChoice(category.id, "Automatic")
    val queue = budgetQueue.budgetReorderQueue
    val itemId = queue.resolveCategoryId(budgetId, category.id)
    val delete =
        queue.moves.lastOrNull { it.kind == BudgetReorderKind.DELETE_CATEGORY && it.budgetId == budgetId && it.itemId == itemId }
            ?: return true
    transactions.showUndoNotice(uiText(Res.string.budget_category_deleted_notice, category.name), budgetId) {
        if (budgetQueue.undoBudgetCategoryDelete(budgetId, category.id, delete.operationId, password) && icon != null) {
            state.setCategoryIconChoice(category.id, icon)
        }
    }
    return true
}
