package app.tandemforactual.ui.feature.schedules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.categoryGroupId
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.deleteScheduleWithUndo
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.feature.schedules.components.ScheduleDialogState
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import app.tandemforactual.ui.feature.schedules.components.savedAmounts
import app.tandemforactual.ui.feature.schedules.components.scheduleFields
import app.tandemforactual.ui.feature.schedules.components.validationError
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_transfer_payee
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource

/** Open accounts, payees with transfers labelled and listed last, and visible categories, for the schedule form. */
@Composable
internal fun rememberScheduleFormOptions(
    accounts: List<LiveAccountSummary>,
    payeeRecords: List<BudgetRecordEntity>,
    mobileSession: TandemMobileSession,
    selectedSchedule: LiveScheduleSummary?,
): ScheduleFormOptions {
    val categoryRecords = mobileSession.categoryRecords
    val categoryGroupRecords = mobileSession.categoryGroupRecords
    val transferLabel = stringResource(Res.string.schedules_transfer_payee, NAME_SLOT)
    return remember(accounts, payeeRecords, categoryRecords, categoryGroupRecords, selectedSchedule?.payeeId, transferLabel) {
        val live = { record: BudgetRecordEntity -> !record.localDeleted && !record.remoteDeleted }
        val payees =
            payeeRecords.filter(live).mapNotNull { record ->
                val name = record.recordName() ?: return@mapNotNull null
                val transfer = record.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) != null
                Triple(record.recordId, if (transfer) transferLabel.replace(NAME_SLOT, name) else name, transfer)
            }
        val payeeOptions =
            payees
                .sortedWith(compareBy({ it.third }, { it.second.lowercase() }))
                .map { it.first to it.second }
                .toMutableList()
        selectedSchedule?.payeeId?.let { id -> if (payeeOptions.none { it.first == id }) payeeOptions += id to id }
        val openAccounts = accounts.filterNot(LiveAccountSummary::closed)
        val shownCategories = categoryRecords.filter { live(it) && it.recordBody()?.booleanValue(HIDDEN_FIELD) != true }
        ScheduleFormOptions(
            accounts = openAccounts.sortedBy { it.name.lowercase() }.map { it.id to it.name },
            payees = payeeOptions,
            categories =
                shownCategories
                    .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
                    .sortedBy { it.second.lowercase() },
            liveAccounts = openAccounts,
            categoryGroups = scheduleCategoryGroups(shownCategories, categoryGroupRecords.filter(live)),
        )
    }
}

internal const val NAME_SLOT = "{name}"

/** The categories under their groups' names, both in budget order, for the grouped category picker. */
internal fun scheduleCategoryGroups(
    categoryRecords: List<BudgetRecordEntity>,
    groupRecords: List<BudgetRecordEntity>,
): List<SelectorGroup> {
    val byGroup =
        categoryRecords
            .sortedBy { it.sortOrder }
            .groupBy { it.recordBody()?.categoryGroupId() }
    return groupRecords.sortedBy { it.sortOrder }.mapNotNull { group ->
        val name = group.recordName() ?: return@mapNotNull null
        byGroup[group.recordId]
            ?.mapNotNull { record -> record.recordName()?.let { SelectorItem(record.recordId, it) } }
            ?.takeIf { it.isNotEmpty() }
            ?.let { SelectorGroup(name, it, key = "schedule-group:${group.recordId}", searchByTitle = true) }
    }
}

/** Parses the draft's amounts and shows its first problem, returning the amounts to save when it's valid. */
private fun ScheduleEditDraft.checked(
    state: AppState,
    nameRequired: Boolean,
): Pair<Long, Long?>? {
    val (amountMinor, amountMaxMinor) = savedAmounts(state.parseAmountMinorUnits(amountDraft), state.parseAmountMinorUnits(amountMaxDraft))
    val error = validationError(amountMinor, amountMaxMinor, nameRequired)
    editErrorField = error?.field
    editError = error?.problem
    return if (error == null && amountMinor != null) amountMinor to amountMaxMinor else null
}

/** Validates the draft and, when it is valid, sends the edit and closes the sheet once saved. */
internal fun saveScheduleEdit(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    draft: ScheduleEditDraft,
    dateConfig: JsonObject?,
    selectedSchedule: LiveScheduleSummary,
    selection: ScheduleSelectionState,
) {
    draft.keepListedPayee(mobileSession.payeeRecords.map { it.recordId to it.recordName() })
    val (amountMinor, amountMaxMinor) = draft.checked(state, nameRequired = true) ?: return
    val fields = draft.scheduleFields(dateConfig, amountMinor, amountMaxMinor, creating = false)
    scope.launch {
        val saved =
            state.submitting(SCHEDULE_SHEET_FORM) {
                mobileSession.schedules.manageBudgetSchedule(
                    state.selectedBudgetId,
                    selectedSchedule.id,
                    EDIT_ACTION,
                    null,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                    fields,
                )
            }
        if (saved) selection.showScheduleEditor = false
    }
}

/** Validates the new schedule and queues it, linking the transaction it was made from. */
internal fun saveNewSchedule(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    draft: ScheduleEditDraft,
    selection: ScheduleSelectionState,
) {
    draft.keepListedPayee(mobileSession.payeeRecords.map { it.recordId to it.recordName() })
    val (amountMinor, amountMaxMinor) = draft.checked(state, nameRequired = false) ?: return
    val linked = selection.linkTransactionId
    val fields =
        draft.scheduleFields(null, amountMinor, amountMaxMinor, creating = true).let { fields ->
            if (linked == null) fields else JsonObject(fields + ("linkTransactionIds" to JsonArray(listOf(JsonPrimitive(linked)))))
        }
    val id = Uuid.random().toString()
    scope.launch {
        val saved =
            state.submitting(SCHEDULE_SHEET_FORM) {
                mobileSession.schedules.manageBudgetSchedule(
                    state.selectedBudgetId,
                    id,
                    CREATE_ACTION,
                    null,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                    fields,
                )
            }
        if (saved) selection.creating = false
    }
}

internal fun deleteSchedule(
    state: AppState,
    mobileSession: TandemMobileSession,
    selectedSchedule: LiveScheduleSummary,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
) {
    mobileSession.sessionScope.launch {
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        val deleted = mobileSession.deleteScheduleWithUndo(state.selectedBudgetId, selectedSchedule, password)
        dialog.showDeleteScheduleConfirmation = false
        if (deleted) selection.showScheduleEditor = false else dialog.dialogMode = "menu"
    }
}
