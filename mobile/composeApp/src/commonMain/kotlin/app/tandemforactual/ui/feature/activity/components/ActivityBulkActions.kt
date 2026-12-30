@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.database.ActivitySelectionRow
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.duplicateTransactions
import app.tandemforactual.ui.core.session.transactions.mergeTransactions
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.RowMenuAction
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_bulk_reconciled_message
import app.tandemforactual.ui.generated.resources.activity_bulk_reconciled_title
import app.tandemforactual.ui.generated.resources.activity_delete_selected
import app.tandemforactual.ui.generated.resources.activity_edit_selected
import app.tandemforactual.ui.generated.resources.activity_save_search_cancel
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import app.tandemforactual.ui.generated.resources.setup_continue
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The bulk menu, its pickers, the reconciled check and the running action for the selected transactions. Back while
 * selecting ends the selection and stays on the page.
 */
@Composable
internal fun ActivityBulkActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
    items: List<ActivityBulkItem>,
) {
    TandemBackHandler(enabled = selection.selectionMode, onBack = selection::clear, onBackProgress = { _, _ -> })
    LaunchedEffect(selection.selectionMode) { state.activitySelecting = selection.selectionMode }
    DisposableEffect(selection) { onDispose { state.activitySelecting = false } }
    ActivityBulkMenu(
        visible = selection.bulkMenuOpen && items.isNotEmpty(),
        items = items,
        totalText = state.maskedCurrency(items.sumOf(ActivityBulkItem::amountMinor)),
        onDismiss = { selection.bulkMenuOpen = false },
    ) { choice ->
        selection.bulkMenuOpen = false
        when (choice) {
            is ActivityBulkChoice.Pick -> selection.bulkPicker = choice.picker
            is ActivityBulkChoice.Run -> selection.request(choice.action, items)
            ActivityBulkChoice.Delete -> selection.askToDelete()
        }
    }
    val picker = selection.bulkPicker
    val none = activityBulkNoneLabels()
    val unnamedSchedule = stringResource(Res.string.schedules_unnamed)
    val options =
        remember(
            picker,
            items,
            mobileSession.categoryRecords,
            mobileSession.categoryGroupRecords,
            mobileSession.payeeRecords,
            mobileSession.accountRecords,
            none,
            unnamedSchedule,
            state.budgetDisplaySettings,
        ) {
            picker?.let { activityBulkOptions(it, activityBulkSources(state, mobileSession, unnamedSchedule), items, none) }.orEmpty()
        }
    ActivityBulkPickerSheet(picker, options, onDismiss = { selection.bulkPicker = null }) { picked, option ->
        selection.bulkPicker = null
        activityBulkPickedEdit(picked, option)?.let { selection.request(ActivityBulkAction.Edit(it), items) }
    }
    ActivityBulkReconciledDialog(selection, items.count(ActivityBulkItem::reconciled))
    ActivityBulkRunEffect(mobileSession, state.selectedBudgetId, selection)
}

/** The selected transactions in the order they were picked, read with [fetch]. */
internal suspend fun activityBulkItems(
    selected: Set<String>,
    fetch: suspend (Set<String>) -> List<ActivitySelectionRow>,
): List<ActivityBulkItem> {
    val read = fetch(selected).associateBy(ActivitySelectionRow::recordId)
    return selected.mapNotNull { id -> read[id]?.let { ActivityBulkItem(id, it.amountMinor, it.cleared, it.reconciled, it.notes) } }
}

/** The same, from search results. */
internal fun activitySearchBulkItems(
    selected: Set<String>,
    records: List<ActivitySearchRecord>,
): List<ActivityBulkItem> {
    val byId = records.filter { it.recordId in selected }.associateBy { it.recordId }
    return selected.mapNotNull { id ->
        byId[id]?.let { ActivityBulkItem(id, it.amountMinorUnits, it.cleared == true, it.reconciled == true, it.notes) }
    }
}

/** Right-click choices for the whole selection, beside the row's own. */
@Composable
internal fun activitySelectionMenuActions(selection: ActivitySelectionState): List<RowMenuAction> {
    val edit = stringResource(Res.string.activity_edit_selected)
    val delete = stringResource(Res.string.activity_delete_selected)
    return remember(selection, edit, delete) {
        listOf(
            RowMenuAction(edit, Lucide.Pencil) { selection.bulkMenuOpen = true },
            RowMenuAction(delete, Lucide.Trash2, destructive = true) { selection.askToDelete() },
        )
    }
}

private fun activityBulkSources(
    state: AppState,
    mobileSession: TandemMobileSession,
    unnamedSchedule: String,
) = ActivityBulkSources(
    categories = mobileSession.categoryRecords,
    categoryGroups = mobileSession.categoryGroupRecords,
    payees = mobileSession.payeeRecords,
    accounts = mobileSession.accountRecords,
    schedules =
        liveScheduleSummaries(
            mobileSession.scheduleRecords,
            mobileSession.payeeRecords,
            mobileSession.accountRecords,
            mobileSession.ruleRecords,
            unnamed = unnamedSchedule,
        ),
    knownTags = mobileSession.activity.activityTransactionRecords.flatMap { extractTagsFromText(it.notes.orEmpty()) },
    formatAmount = { formatAmount(it, state.budgetDisplaySettings) },
)

/**
 * Runs [action], asking first when it would change reconciled transactions, as Actual does. Clearing leaves
 * reconciled ones as they are, so it doesn't ask.
 */
internal fun ActivitySelectionState.request(
    action: ActivityBulkAction,
    items: List<ActivityBulkItem>,
) {
    val leavesReconciled = action is ActivityBulkAction.Edit && action.edit is BulkTransactionEdit.SetCleared
    if (items.any(ActivityBulkItem::reconciled) && !leavesReconciled) {
        confirmingBulkAction = action
    } else {
        runningBulkAction = action
    }
}

@Composable
private fun ActivityBulkReconciledDialog(
    selection: ActivitySelectionState,
    reconciled: Int,
) {
    val dismiss = { selection.confirmingBulkAction = null }
    TandemChoiceDialog(visible = selection.confirmingBulkAction != null, onDismissRequest = dismiss) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.activity_bulk_reconciled_title),
                    onClose = dismiss,
                )
            },
            actions = {
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(Res.string.activity_save_search_cancel),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                        onClick = dismiss,
                    )
                    TandemActionButton(
                        stringResource(Res.string.setup_continue),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                    ) {
                        selection.runningBulkAction = selection.confirmingBulkAction
                        selection.confirmingBulkAction = null
                    }
                }
            },
        ) {
            BodyText(pluralStringResource(Res.plurals.activity_bulk_reconciled_message, reconciled, formatInteger(reconciled)))
        }
    }
}

/** Runs the chosen bulk action once, then leaves the selection for the next edit, or clears it after a merge. */
@Composable
private fun ActivityBulkRunEffect(
    mobileSession: TandemMobileSession,
    budgetId: String,
    selection: ActivitySelectionState,
) {
    val onScreen = rememberOnScreen()
    LaunchedEffect(selection.runningBulkAction) {
        val action = selection.runningBulkAction?.takeIf { selection.actionClaim.take() } ?: return@LaunchedEffect
        val started = selection.generation
        val ids = selection.selectedTransactionIds.toList()
        mobileSession.sessionScope.launch {
            try {
                val done =
                    when (action) {
                        is ActivityBulkAction.Edit -> mobileSession.transactions.applyBulkEdit(budgetId, ids, action.edit)
                        ActivityBulkAction.Duplicate -> mobileSession.transactions.duplicateTransactions(budgetId, ids)
                        ActivityBulkAction.Merge -> mobileSession.transactions.mergeTransactions(budgetId, ids)
                    }
                if (!done && !onScreen.value) mobileSession.showUnseenWriteFailure(budgetId)
                if (done && action == ActivityBulkAction.Merge && selection.generation == started) selection.clear()
            } finally {
                selection.runningBulkAction = null
                selection.actionClaim.reset()
            }
        }
    }
}

/** False once the page that started something was left, so its result has to be said elsewhere. */
@Composable
internal fun rememberOnScreen(): State<Boolean> {
    val onScreen = remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { onScreen.value = false } }
    return onScreen
}

internal fun TandemMobileSession.showUnseenWriteFailure(budgetId: String) {
    transactionWriteMessage?.let { transactions.showNotice(it, budgetId, InlineMessageKind.ERROR) }
}
