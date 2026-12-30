@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.database.WaitingBulkGroup
import app.tandemforactual.data.planning.PlanningHistory
import app.tandemforactual.data.planning.UndoneChange
import app.tandemforactual.ui.core.SCHEDULES_NEXT_DATE_TABLE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.automation.automatedTransactionSources
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.changeHistory
import app.tandemforactual.ui.core.session.planning.noteUndone
import app.tandemforactual.ui.core.session.planning.undoChange
import app.tandemforactual.ui.core.session.planning.undoneChanges
import app.tandemforactual.ui.core.session.transactions.refusedOffline
import app.tandemforactual.ui.core.session.transactions.waitingBulkGroups
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import app.tandemforactual.ui.generated.resources.sync_history_another_device
import app.tandemforactual.ui.generated.resources.sync_history_filter_all
import app.tandemforactual.ui.generated.resources.sync_history_filter_other_devices
import app.tandemforactual.ui.generated.resources.sync_history_filter_setup
import app.tandemforactual.ui.generated.resources.sync_history_filter_transactions
import app.tandemforactual.ui.generated.resources.sync_history_undo_confirm
import app.tandemforactual.ui.generated.resources.sync_history_undo_dismiss
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_gone
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept_deleted
import app.tandemforactual.ui.generated.resources.sync_history_undo_message
import app.tandemforactual.ui.generated.resources.sync_history_undo_message_device
import app.tandemforactual.ui.generated.resources.sync_history_undo_message_extension
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import app.tandemforactual.ui.generated.resources.sync_history_undo_partial
import app.tandemforactual.ui.generated.resources.sync_history_undo_title
import app.tandemforactual.ui.generated.resources.sync_history_undo_unknown
import app.tandemforactual.ui.generated.resources.sync_history_undo_unknown_none
import app.tandemforactual.ui.generated.resources.sync_section_budget
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Every recent edit to the budget, newest first, from this device and others, with undo. */
@Composable
internal fun ChangeHistoryScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    var history by remember(state.selectedBudgetId) { mutableStateOf<BudgetChangeHistory?>(null) }
    var extension by remember(state.selectedBudgetId) { mutableStateOf<PlanningHistory?>(null) }
    var waiting by remember(state.selectedBudgetId) { mutableStateOf(emptyList<WaitingBulkGroup>()) }
    var sources by remember(state.selectedBudgetId) { mutableStateOf(emptyMap<String, String>()) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    LaunchedEffect(state.selectedBudgetId, reload) {
        loading = true
        history = mobileSession.insights.loadChangeHistory(state.selectedBudgetId, password)
        extension = mobileSession.planning.changeHistory(state.selectedBudgetId)
        sources = mobileSession.automationSources(state.selectedBudgetId)
        waiting = mobileSession.transactions.waitingBulkGroups(state.selectedBudgetId)
        loading = false
    }
    ChangeHistoryContent(state, mobileSession, LoadedHistory(history, extension, waiting, sources, loading)) { reload++ }
}

/** What the screen has loaded so far. */
private data class LoadedHistory(
    val history: BudgetChangeHistory?,
    val extension: PlanningHistory?,
    val waiting: List<WaitingBulkGroup>,
    val sources: Map<String, String>,
    val loading: Boolean,
)

@Composable
private fun ChangeHistoryContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    loaded: LoadedHistory,
    onReload: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val (history, extension, waiting, sources, loading) = loaded
    var filter by rememberSaveable { mutableStateOf(ChangeFilter.ALL) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val marks by remember(state.selectedBudgetId) { mobileSession.planning.undoneChanges(state.selectedBudgetId) }
        .collectAsState(emptyList())
    var confirmingUndo by remember { mutableStateOf<ChangeSet?>(null) }
    var confirmingGroup by remember { mutableStateOf<WaitingBulkGroup?>(null) }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val names = rememberRecordNames(mobileSession, state.conflictPrivacy)
    val texts = ChangeTexts(ChangeDescriber(names, state), ExtensionChangeDescriber(names, state))
    val visible = (visibleChangeSets(history, filter) + visibleExtensionSets(extension, filter)).sortedByDescending { it.millis }
    // An undo is named after the change it took back, which the filter may be leaving out.
    val all = visibleChangeSets(history, ChangeFilter.ALL) + extension?.changes.orEmpty()
    PageLazyColumn(
        verticalSpacing = TandemSpacing.small,
        isRefreshing = loading && history != null,
        onRefresh = onReload,
    ) {
        changeFilterItem(filter) { filter = it }
        waitingBulkGroupItems(waiting, mobileSession.nowEpochMillis(), !state.readOnlyMode && !mobileSession.isPerformingBudgetAction) {
            confirmingGroup = it
        }
        changeHistoryStatusItems(history, loading, visible.isEmpty())
        changeSetItems(visible) { set ->
            val thisDevice = if (set.extension) extension?.node else history?.deviceNode
            ChangeRow(
                set = set,
                texts = texts,
                look = UndoLook(changeTitle(set, marks, all, texts), marks.any { it.wrote(set) }, UndoneChange.stateOf(marks, set)),
                deviceLabel = changeLabel(set, thisDevice, mobileSession.planning.deviceNames, sources),
                expanded = expanded == set.id,
                canUndo = !state.readOnlyMode,
                undoing = mobileSession.isPerformingBudgetAction,
                onToggle = { expanded = if (expanded == set.id) null else set.id },
                onUndo = { confirmingUndo = set },
            )
        }
    }
    confirmingGroup?.let { group ->
        WaitingUndoDialog(state.selectedBudgetId, group, mobileSession, onDismiss = { confirmingGroup = null }, onDone = onReload)
    }
    confirmingUndo?.let { set ->
        UndoChangeDialog(changeTitle(set, marks, all, texts), set, onDismiss = { confirmingUndo = null }) {
            confirmingUndo = null
            scope.launch {
                mobileSession.undoFromHistory(state.selectedBudgetId, set, password)
                expanded = null
                onReload()
            }
        }
    }
}

/** Payee, category, account and schedule names by id, for describing changes. */
@Composable
private fun rememberRecordNames(
    mobileSession: TandemMobileSession,
    privacy: ConflictPrivacy,
): Map<String, String> =
    remember(
        mobileSession.storedPayeeRecords,
        mobileSession.categoryRecords,
        mobileSession.accountRecords,
        mobileSession.scheduleRecords,
        privacy,
    ) {
        (mobileSession.storedPayeeRecords + mobileSession.categoryRecords + mobileSession.accountRecords + mobileSession.scheduleRecords)
            .mapNotNull { record -> record.recordName()?.let { record.recordId to privacy.name(it) } }
            .toMap()
    }

/** Budget and extension changes, each described in its own words. */
internal class ChangeTexts(
    private val budget: ChangeDescriber,
    private val extension: ExtensionChangeDescriber,
) {
    @Composable
    fun title(set: ChangeSet) = if (set.extension) extension.title(set) else budget.title(set)

    @Composable
    fun details(
        set: ChangeSet,
        row: RowChange,
    ) = if (set.extension) extension.details(row) else budget.details(row, severalRows = set.rows.size > 1)

    @Composable
    fun rowName(
        set: ChangeSet,
        row: RowChange,
    ) = if (set.extension || set.rows.size == 1) null else budget.rowName(row)
}

/** Undoes [set], marks it undone and says how it went in the notice. */
private suspend fun TandemMobileSession.undoFromHistory(
    budgetId: String,
    set: ChangeSet,
    password: String?,
) {
    if (!set.extension && transactions.refusedOffline(budgetId)) return
    val result = if (set.extension) planning.undoChange(budgetId, set.id) else insights.undoChange(budgetId, set.id, password)
    val (message, kind) = undoNotice(result, budgetActionMessage.takeUnless { set.extension })
    result?.let { planning.noteUndone(budgetId, set.id, set.extension, it) }
    transactions.showNotice(message, budgetId, kind)
}

/** Budget and extension change sets can share a timestamp, so each kind keeps its own key. */
internal val ChangeSet.key get() = if (extension) "extension-$id" else id

@Composable
private fun UndoChangeDialog(
    title: String,
    set: ChangeSet,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_history_undo_title),
        message =
            stringResource(
                when {
                    set.local -> Res.string.sync_history_undo_message_device
                    set.extension -> Res.string.sync_history_undo_message_extension
                    else -> Res.string.sync_history_undo_message
                },
                title,
            ),
        confirmLabel = stringResource(Res.string.sync_history_undo_confirm),
        dismissLabel = stringResource(Res.string.sync_history_undo_dismiss),
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun changeDeviceLabel(
    node: String,
    thisDevice: String?,
    deviceNames: Map<String, String>,
): String =
    if (node == thisDevice) {
        stringResource(Res.string.sync_conflict_this_device)
    } else {
        deviceNames[node] ?: stringResource(Res.string.sync_history_another_device)
    }

private suspend fun TandemMobileSession.automationSources(budgetId: String): Map<String, String> =
    storage?.database?.let { automatedTransactionSources(it, budgetId) }.orEmpty()

/** Which device made [set], and the automation app, such as Tasker, when one added a transaction in it. */
@Composable
private fun changeLabel(
    set: ChangeSet,
    thisDevice: String?,
    deviceNames: Map<String, String>,
    sources: Map<String, String>,
): String {
    val source =
        set.rows.firstNotNullOfOrNull { row ->
            (sources[row.row] ?: row.current["financial_id"]?.let(sources::get))?.takeIf { row.dataset == TRANSACTIONS_FIELD }
        }
    return listOfNotNull(changeDeviceLabel(set.node, thisDevice, deviceNames), source).joinToString(" · ")
}

private fun visibleChangeSets(
    history: BudgetChangeHistory?,
    filter: ChangeFilter,
): List<ChangeSet> =
    history
        ?.changes
        .orEmpty()
        .mapNotNull { set -> set.copy(rows = visibleRows(set.rows)).takeIf { it.rows.isNotEmpty() } }
        .filter { set ->
            when (filter) {
                ChangeFilter.ALL -> true
                ChangeFilter.TRANSACTIONS -> set.rows.any { it.dataset == TRANSACTIONS_FIELD }
                ChangeFilter.BUDGET -> set.rows.any { it.dataset in BUDGET_DATASETS }
                ChangeFilter.SETUP -> set.rows.any { it.dataset in SETUP_DATASETS }
                ChangeFilter.OTHER_DEVICES -> set.node != history?.deviceNode
            }
        }

/** Extension changes belong under All and Other devices; the other filters are for budget data. */
private fun visibleExtensionSets(
    extension: PlanningHistory?,
    filter: ChangeFilter,
): List<ChangeSet> =
    extension?.changes.orEmpty().filter { set ->
        when (filter) {
            ChangeFilter.ALL -> true
            ChangeFilter.OTHER_DEVICES -> set.node != extension?.node
            ChangeFilter.TRANSACTIONS, ChangeFilter.BUDGET, ChangeFilter.SETUP -> false
        }
    }

/** What the notice says after undoing a change from the history, and how it looks. */
internal fun undoNotice(
    result: UndoResult?,
    budgetActionMessage: UiText?,
): Pair<UiText, InlineMessageKind> =
    when {
        result == null -> (budgetActionMessage ?: uiText(Res.string.sync_history_undo_failed)) to InlineMessageKind.ERROR
        result.kept > 0 && result.gone == result.kept -> uiText(Res.string.sync_history_undo_kept_deleted) to InlineMessageKind.WARNING
        result.kept > 0 -> uiText(Res.string.sync_history_undo_kept) to InlineMessageKind.WARNING
        result.reverted == 0 && result.unknown > 0 -> uiText(Res.string.sync_history_undo_unknown_none) to InlineMessageKind.WARNING
        result.reverted == 0 && result.missing > 0 -> uiText(Res.string.sync_history_undo_gone) to InlineMessageKind.WARNING
        result.reverted == 0 -> uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING
        result.unknown > 0 -> uiText(Res.string.sync_history_undo_unknown) to InlineMessageKind.WARNING
        result.skipped > 0 -> uiText(Res.string.sync_history_undo_partial) to InlineMessageKind.SUCCESS
        else -> uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS
    }

internal enum class ChangeFilter(
    val label: StringResource,
) {
    ALL(Res.string.sync_history_filter_all),
    TRANSACTIONS(Res.string.sync_history_filter_transactions),
    BUDGET(Res.string.sync_section_budget),
    SETUP(Res.string.sync_history_filter_setup),
    OTHER_DEVICES(Res.string.sync_history_filter_other_devices),
}

private val BUDGET_DATASETS = setOf("zero_budgets", "reflect_budgets", "zero_budget_months", "categories", "category_groups")

private val SETUP_DATASETS = setOf("payees", "rules", "schedules", SCHEDULES_NEXT_DATE_TABLE, "payee_mapping", "category_mapping")
