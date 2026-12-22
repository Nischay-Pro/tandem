@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.app.ListDetailPanes
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.scheduleCategoryId
import app.tandemforactual.ui.core.ui.ScheduleDeleteConfirmationDialog
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.schedules.components.ScheduleCreatePane
import app.tandemforactual.ui.feature.schedules.components.ScheduleCreateSheet
import app.tandemforactual.ui.feature.schedules.components.ScheduleDetailPane
import app.tandemforactual.ui.feature.schedules.components.ScheduleDetailSheet
import app.tandemforactual.ui.feature.schedules.components.ScheduleDialogState
import app.tandemforactual.ui.feature.schedules.components.ScheduleDiscoverySheet
import app.tandemforactual.ui.feature.schedules.components.ScheduleDiscoveryState
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDatePicker
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditForm
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import app.tandemforactual.ui.feature.schedules.components.scheduleDraftValues
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_add_schedule
import app.tandemforactual.ui.generated.resources.schedules_choose_bill
import app.tandemforactual.ui.generated.resources.schedules_choose_bill_detail
import app.tandemforactual.ui.generated.resources.schedules_count
import app.tandemforactual.ui.generated.resources.schedules_find_recurring
import app.tandemforactual.ui.generated.resources.schedules_save_schedule
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_payee
import com.composables.icons.lucide.CalendarSearch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UpcomingSchedulesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
    accounts: List<LiveAccountSummary>,
    payeeRecords: List<BudgetRecordEntity>,
) {
    val dateLabels = transactionDateLabels()
    val settled = rememberSettledSchedules(state, mobileSession)
    // A dismissed action sheet must stay dismissed when this route is restored from the
    // navigation stack. Persisting this transient visibility state can reopen the sheet
    // after Back returns to an earlier Schedules route entry.
    val selection = remember(state.selectedBudgetId) { ScheduleSelectionState() }
    val dialog = remember(state.selectedBudgetId, selection.selectedScheduleId) { ScheduleDialogState(selection.selectedScheduleId) }
    val discovery = remember(state.selectedBudgetId) { ScheduleDiscoveryState() }
    ScheduleOpenRequests(state, schedules, selection, dialog)
    val selectedSchedule = (schedules + settled).firstOrNull { it.id == selection.selectedScheduleId }
    val dateValue =
        remember(selectedSchedule?.id, selectedSchedule?.dateValueJson) {
            selectedSchedule?.dateValueJson?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
        }
    val editDraft = rememberScheduleEditDraft(state, mobileSession, selection, selectedSchedule, dateValue)
    val createDraft =
        rememberSaveable(state.selectedBudgetId, selection.createKey, saver = ScheduleEditDraft.Saver) {
            ScheduleEditDraft(selection.createValues)
        }
    val scope = rememberCoroutineScope()
    val options = rememberScheduleFormOptions(accounts, payeeRecords, mobileSession, selectedSchedule)
    val editForm = rememberScheduleEditForm(state, mobileSession, editDraft, options, dateValue, selectedSchedule, selection, dialog, scope)
    val createForm = rememberScheduleCreateForm(state, mobileSession, createDraft, options, selection, scope)
    ListDetailPanes(
        detailKey = if (selection.creating) "new-schedule" else selectedSchedule?.id?.takeIf { selection.showScheduleEditor },
        emptyTitle = stringResource(Res.string.schedules_choose_bill),
        emptyMessage = stringResource(Res.string.schedules_choose_bill_detail),
        list = { detailInPane ->
            UpcomingScheduleList(state, mobileSession, schedules, settled, selection, dialog, detailInPane, discovery, dateLabels)
            if (!detailInPane) {
                ScheduleDetailSheet(state, mobileSession, selection, dialog, selectedSchedule, scope, editDraft.hasChanges, editForm)
                ScheduleCreateSheet(mobileSession, selection, createDraft.values() != selection.createValues, createForm)
            }
        },
        detail = {
            ScheduleDetailContent(
                state,
                mobileSession,
                selection,
                dialog,
                selectedSchedule,
                createDraft.values() != selection.createValues,
                scope,
                editDraft.hasChanges,
                editForm,
                createForm,
            )
        },
    )
    if (dialog.showDeleteScheduleConfirmation && selectedSchedule != null) {
        ScheduleDeleteDialog(state, mobileSession, selectedSchedule, selection, dialog)
    }
    ScheduleEditDatePicker(if (selection.creating) createDraft else editDraft)
    ScheduleDiscovery(state, mobileSession, discovery, schedules, accounts, payeeRecords)
}

@Composable
private fun rememberScheduleEditForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    editDraft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    dateValue: JsonElement?,
    selectedSchedule: LiveScheduleSummary?,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    scope: CoroutineScope,
): @Composable () -> Unit =
    {
        ScheduleEditForm(
            state,
            mobileSession,
            editDraft,
            options,
            stringResource(Res.string.schedules_save_schedule),
            onSave = {
                if (selectedSchedule != null) {
                    saveScheduleEdit(state, mobileSession, scope, editDraft, dateValue as? JsonObject, selectedSchedule, selection)
                }
            },
            onCancel = { dialog.dialogMode = "menu" },
        )
    }

@Composable
private fun rememberScheduleCreateForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    createDraft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    selection: ScheduleSelectionState,
    scope: CoroutineScope,
): @Composable () -> Unit =
    {
        ScheduleEditForm(
            state,
            mobileSession,
            createDraft,
            options,
            stringResource(Res.string.schedules_add_schedule),
            onSave = { saveNewSchedule(state, mobileSession, scope, createDraft, selection) },
            onCancel = { selection.creating = false },
        )
    }

@Composable
private fun ScheduleDetailContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    selectedSchedule: LiveScheduleSummary?,
    createDirty: Boolean,
    scope: CoroutineScope,
    editChanged: Boolean,
    editForm: @Composable () -> Unit,
    createForm: @Composable () -> Unit,
) {
    when {
        selection.creating -> {
            ScheduleCreatePane(mobileSession, selection, createDirty, createForm)
        }

        selectedSchedule != null -> {
            ScheduleDetailPane(
                state,
                mobileSession,
                selection,
                dialog,
                selectedSchedule,
                scope,
                editChanged,
                editForm,
            )
        }
    }
}

@Composable
private fun ScheduleDiscovery(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
    schedules: List<LiveScheduleSummary>,
    accounts: List<LiveAccountSummary>,
    payeeRecords: List<BudgetRecordEntity>,
) {
    val payeeFallback = stringResource(Res.string.sync_field_payee)
    val accountFallback = stringResource(Res.string.sync_field_account)
    ScheduleDiscoverySheet(state, mobileSession, discovery, schedules) { found ->
        val payee = payeeRecords.firstOrNull { it.recordId == found.payeeId }?.recordName() ?: payeeFallback
        payee to (accounts.firstOrNull { it.id == found.accountId }?.name ?: accountFallback)
    }
}

/** The edit form's draft, filled from the selected schedule and its rule's category. */
@Composable
private fun rememberScheduleEditDraft(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    selectedSchedule: LiveScheduleSummary?,
    dateValue: JsonElement?,
): ScheduleEditDraft =
    rememberSaveable(state.selectedBudgetId, selection.selectedScheduleId, selection.editKey, saver = ScheduleEditDraft.Saver) {
        val categoryId = selectedSchedule?.let { scheduleCategoryId(mobileSession.ruleRecords, it.ruleId) }
        val values = selectedSchedule?.let { scheduleDraftValues(it, dateValue, categoryId, state::formatAmount) }
        ScheduleEditDraft(values ?: ScheduleDraftValues())
    }

@Composable
private fun ScheduleDeleteDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
) {
    val scope = rememberCoroutineScope()
    ScheduleDeleteConfirmationDialog(
        mobileSession,
        schedule,
        onDismissRequest = {
            if (!mobileSession.isPerformingBudgetAction) {
                dialog.showDeleteScheduleConfirmation = false
                dialog.dialogMode = "menu"
            }
        },
        onConfirm = { deleteSchedule(state, mobileSession, scope, schedule, selection, dialog) },
    )
}

/** Opens a schedule another screen asked for (straight into its editor when asked), or a new schedule made from a transaction. */
@Composable
private fun ScheduleOpenRequests(
    state: AppState,
    schedules: List<LiveScheduleSummary>,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
) {
    LaunchedEffect(state.pendingScheduleToOpenId, schedules) {
        val requestedId = state.pendingScheduleToOpenId ?: return@LaunchedEffect
        if (schedules.any { it.id == requestedId }) {
            selection.selectedScheduleId = requestedId
            selection.showScheduleEditor = true
            selection.editOnOpen = state.pendingScheduleEditId == requestedId
            dialog.dialogMode = "menu"
            state.pendingScheduleToOpenId = null
            state.pendingScheduleEditId = null
        }
    }
    LaunchedEffect(dialog, selection.editOnOpen) {
        if (selection.editOnOpen && dialog.scheduleId == selection.selectedScheduleId) {
            selection.editOnOpen = false
            selection.startEditing(dialog)
        }
    }
    LaunchedEffect(state.pendingScheduleSeed) {
        val seed = state.pendingScheduleSeed ?: return@LaunchedEffect
        selection.startCreating(scheduleDraftValues(seed, state::formatAmount), seed.transactionId)
        state.pendingScheduleSeed = null
    }
}

/** The upcoming bills; in a pane layout the open one is marked and back closes it. */
@Composable
private fun UpcomingScheduleList(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
    settled: List<LiveScheduleSummary>,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    detailInPane: Boolean,
    discovery: ScheduleDiscoveryState,
    dateLabels: TransactionDateLabels,
) {
    val openId = selection.selectedScheduleId.takeIf { detailInPane && selection.showScheduleEditor && !selection.creating }
    TandemBackHandler(
        enabled = detailInPane && (openId != null || selection.creating),
        onBack = {
            if (!mobileSession.isPerformingBudgetAction) {
                selection.showScheduleEditor = false
                selection.creating = false
                dialog.dialogMode = "menu"
            }
        },
        onBackProgress = { _, _ -> },
    )
    val today = rememberTodayIsoDate()
    val (completed, paid) = settled.partition(LiveScheduleSummary::completed)
    val listed = (paid + schedules.filter { live -> paid.none { it.id == live.id } }).sortedBy { it.paidOn(today) ?: it.nextDate }
    val open: (LiveScheduleSummary) -> Unit = { schedule ->
        selection.creating = false
        selection.selectedScheduleId = schedule.id
        selection.showScheduleEditor = true
        dialog.dialogMode = "menu"
        mobileSession.feedback.clearBudgetActionMessage()
    }
    PageLazyColumn {
        item(key = "upcoming-schedules-header") {
            ScheduleCountRow(
                listed.size,
                canAdd = !state.readOnlyMode,
                onFind = {
                    mobileSession.feedback.clearBudgetActionMessage()
                    discovery.open()
                },
            ) {
                mobileSession.feedback.clearBudgetActionMessage()
                selection.startCreating(ScheduleDraftValues(date = platformTodayIsoDate(), endDate = platformTodayIsoDate()))
            }
        }
        item(key = "upcoming-length") { UpcomingLengthCard(state, mobileSession) }
        upcomingScheduleItems(state, mobileSession, listed, openId, dateLabels, open)
        completedScheduleItems(state, completed, open)
    }
}

/** How many schedules there are, with buttons to find recurring payments and to add a schedule. */
@Composable
private fun ScheduleCountRow(
    count: Int,
    canAdd: Boolean,
    onFind: () -> Unit,
    onAdd: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(
            pluralStringResource(Res.plurals.schedules_count, count, formatInteger(count)),
            modifier = Modifier.padding(horizontal = TandemSpacing.small),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            TandemActionButton(
                stringResource(Res.string.schedules_find_recurring),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f),
                icon = Lucide.CalendarSearch,
                enabled = canAdd,
                onClick = onFind,
            )
            TandemActionButton(
                stringResource(Res.string.schedules_add_schedule),
                TandemActionButtonTone.PRIMARY,
                Modifier.weight(1f),
                icon = Lucide.Plus,
                enabled = canAdd,
                onClick = onAdd,
            )
        }
    }
}
