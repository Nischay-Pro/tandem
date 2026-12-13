@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.app.ListDetailPanes
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.scheduleCategoryId
import app.tandemforactual.ui.core.ui.ScheduleDeleteConfirmationDialog
import app.tandemforactual.ui.core.ui.scheduleRowBadge
import app.tandemforactual.ui.core.ui.scheduleRowSubtitle
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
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
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming_detail
import app.tandemforactual.ui.generated.resources.schedules_save_schedule
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_payee
import com.composables.icons.lucide.CalendarDays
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
    // A dismissed action sheet must stay dismissed when this route is restored from the
    // navigation stack. Persisting this transient visibility state can reopen the sheet
    // after Back returns to an earlier Upcoming bills route entry.
    val selection = remember(state.selectedBudgetId) { ScheduleSelectionState() }
    val dialog = remember(state.selectedBudgetId, selection.selectedScheduleId) { ScheduleDialogState(selection.selectedScheduleId) }
    val discovery = remember(state.selectedBudgetId) { ScheduleDiscoveryState() }
    ScheduleOpenRequests(state, schedules, selection, dialog)
    val selectedSchedule = schedules.firstOrNull { it.id == selection.selectedScheduleId }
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
    val options = rememberScheduleFormOptions(accounts, payeeRecords, mobileSession.categoryRecords, selectedSchedule)
    val editForm = rememberScheduleEditForm(state, mobileSession, editDraft, options, dateValue, selectedSchedule, selection, dialog, scope)
    val createForm = rememberScheduleCreateForm(state, mobileSession, createDraft, options, selection, scope)
    ListDetailPanes(
        detailKey = if (selection.creating) "new-schedule" else selectedSchedule?.id?.takeIf { selection.showScheduleEditor },
        emptyTitle = stringResource(Res.string.schedules_choose_bill),
        emptyMessage = stringResource(Res.string.schedules_choose_bill_detail),
        list = { detailInPane ->
            UpcomingScheduleList(state, mobileSession, schedules, selection, dialog, detailInPane, discovery, dateLabels)
            if (!detailInPane) {
                ScheduleDetailSheet(state, mobileSession, selection, dialog, selectedSchedule, scope, editForm)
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
                editForm,
                createForm,
            )
        },
    )
    if (dialog.showDeleteScheduleConfirmation && selectedSchedule != null) {
        ScheduleDeleteDialog(state, mobileSession, selectedSchedule, selection, dialog)
    }
    ScheduleEditDatePicker(if (selection.creating) createDraft else editDraft)
    ScheduleDiscovery(state, mobileSession, discovery, accounts, payeeRecords)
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
    editForm: @Composable () -> Unit,
    createForm: @Composable () -> Unit,
) {
    when {
        selection.creating -> ScheduleCreatePane(mobileSession, selection, createDirty, createForm)
        selectedSchedule != null -> ScheduleDetailPane(state, mobileSession, selection, dialog, selectedSchedule, scope, editForm)
    }
}

@Composable
private fun ScheduleDiscovery(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
    accounts: List<LiveAccountSummary>,
    payeeRecords: List<BudgetRecordEntity>,
) {
    val payeeFallback = stringResource(Res.string.sync_field_payee)
    val accountFallback = stringResource(Res.string.sync_field_account)
    ScheduleDiscoverySheet(state, mobileSession, discovery) { found ->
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
    PageLazyColumn {
        item(key = "upcoming-schedules-header") {
            ScheduleCountRow(
                schedules.size,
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
        upcomingScheduleItems(state, mobileSession, schedules, openId, dateLabels) { schedule ->
            selection.creating = false
            selection.selectedScheduleId = schedule.id
            selection.showScheduleEditor = true
            dialog.dialogMode = "menu"
            mobileSession.feedback.clearBudgetActionMessage()
        }
    }
}

/** How many schedules there are, and the button to add one. */
@Composable
private fun ScheduleCountRow(
    count: Int,
    canAdd: Boolean,
    onFind: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
        Text(
            pluralStringResource(Res.plurals.schedules_count, count, formatInteger(count)),
            modifier = Modifier.weight(1f),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
        TandemIconButton(
            Lucide.CalendarSearch,
            stringResource(Res.string.schedules_find_recurring),
            enabled = canAdd,
            tint = tandemPalette.accent,
            containerColor = tandemPalette.raised,
            onClick = onFind,
        )
        Spacer(Modifier.width(TandemSpacing.small))
        TandemIconButton(
            Lucide.Plus,
            stringResource(Res.string.schedules_add_schedule),
            enabled = canAdd,
            tint = tandemPalette.accent,
            containerColor = tandemPalette.accentSurface,
            onClick = onAdd,
        )
    }
}

/** One card per upcoming schedule with its pending-action notices, or an empty state. */
private fun LazyListScope.upcomingScheduleItems(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
    openId: String?,
    dateLabels: TransactionDateLabels,
    onOpen: (LiveScheduleSummary) -> Unit,
) {
    if (schedules.isEmpty()) {
        item(key = "upcoming-schedules-empty") {
            SurfaceCard {
                EmptyState(
                    stringResource(Res.string.schedules_none_upcoming),
                    stringResource(Res.string.schedules_none_upcoming_detail),
                    modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                )
            }
        }
    } else {
        items(schedules.size, key = { index -> schedules[index].id }) { index ->
            val schedule = schedules[index]
            SurfaceCard(highlighted = schedule.id == openId) {
                SchedulePendingNotices(state, mobileSession, schedule)
                ListRow(
                    schedule.name,
                    scheduleRowSubtitle(schedule, dateLabels),
                    schedule.amountLabel(state),
                    leading = RowLeading.Icon(Lucide.CalendarDays),
                    options = ListRowOptions(badge = scheduleRowBadge(schedule)),
                    onClick = { onOpen(schedule) },
                )
            }
        }
    }
}

@Composable
private fun SchedulePendingNotices(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
) {
    mobileSession.schedules.pendingScheduleActionsFor(state.selectedBudgetId, schedule.id).forEach { pendingAction ->
        val actionLabel = mobileSession.schedules.scheduleActionStatusActionLabel(pendingAction)?.resolve()
        InlineMessage(
            text = mobileSession.schedules.scheduleActionStatusMessage(pendingAction).resolve(),
            kind =
                if (pendingAction.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)) {
                    InlineMessageKind.WARNING
                } else {
                    InlineMessageKind.INFO
                },
            actionLabel = actionLabel,
            onAction = if (actionLabel != null) ({ mobileSession.schedules.performScheduleActionStatusAction(pendingAction) }) else null,
        )
    }
}
