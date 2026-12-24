package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.scheduleRepeatLabel
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.withQueuedEdit
import app.tandemforactual.ui.core.ui.noteForDisplay
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_field_name
import app.tandemforactual.ui.generated.resources.sync_history_field_posts_transaction
import app.tandemforactual.ui.generated.resources.sync_mutation_off
import app.tandemforactual.ui.generated.resources.sync_mutation_on
import app.tandemforactual.ui.generated.resources.sync_value_none
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** The note or name an edit waiting for a choice sets, next to the one Actual has now; empty for any other edit, or without Actual's. */
@Composable
internal fun newerBudgetVersions(
    mutation: QueuedBudgetReorder?,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<ConflictFieldComparison> {
    val records = mutation?.let { mobileSession.recordsOf(it.kind) } ?: return emptyList()
    val actual = records.firstOrNull { it.recordId == mutation.itemId } ?: return emptyList()
    val payload = mutationPayload(mutation)
    val none = stringResource(Res.string.sync_value_none)
    val isNote = mutation.kind in noteKinds
    val real =
        if (isNote) {
            listOf(payload?.stringValue(NOTE_FIELD), actual.recordBody()?.stringValue(NOTE_FIELD))
        } else {
            listOf(payload?.stringValue(NAME_FIELD) ?: mutation.name, actual.recordName())
        }
    val privacy = state.conflictPrivacy
    val versions =
        real.map { text ->
            text?.let { if (isNote) noteForDisplay(it, state.privacyModeEnabled) else privacy.name(it) }
        }
    val label = stringResource(if (isNote) Res.string.sync_field_notes else Res.string.sync_history_field_name)
    return listOf(ConflictFieldComparison(label, versions[0] ?: none, versions[1] ?: none, differs = real[0] != real[1]))
}

private val noteKinds =
    setOf(
        BudgetReorderKind.SET_CATEGORY_NOTE,
        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
        BudgetReorderKind.SET_ACCOUNT_NOTE,
        BudgetReorderKind.SET_MONTH_NOTE,
    )

/** Where Actual's version of a note or name is, or null for an edit of anything else. */
private fun TandemMobileSession.recordsOf(kind: BudgetReorderKind): List<BudgetRecordEntity>? =
    when (kind) {
        BudgetReorderKind.SET_CATEGORY_NOTE, BudgetReorderKind.RENAME_CATEGORY -> categoryRecords
        BudgetReorderKind.SET_CATEGORY_GROUP_NOTE, BudgetReorderKind.RENAME_CATEGORY_GROUP -> categoryGroupRecords
        BudgetReorderKind.SET_ACCOUNT_NOTE, BudgetReorderKind.RENAME_ACCOUNT -> accountRecords
        BudgetReorderKind.RENAME_PAYEE -> storedPayeeRecords
        BudgetReorderKind.SET_MONTH_NOTE -> listOfNotNull(selectedBudgetMonthRecord)
        else -> null
    }

/** What the schedule edit [operation] sets differently from the schedule as [actual] has it now; empty for other changes. */
@Composable
internal fun newerScheduleVersions(
    operation: OutboxOperationEntity,
    actual: LiveScheduleSummary?,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<ConflictFieldComparison> {
    val fields = parseQueuePayload(operation.patchJson)?.get(FIELDS_FIELD) as? JsonObject
    if (operation.action != EDIT_ACTION || actual == null || fields == null) return emptyList()
    val accounts = mobileSession.accountRecords.names()
    val payees = mobileSession.storedPayeeRecords.names()
    val mine = actual.withQueuedEdit(fields, accounts)
    val privacy = state.conflictPrivacy
    val real = scheduleDetails(mine, state, accounts, payees, null).zip(scheduleDetails(actual, state, accounts, payees, null))
    val shown = scheduleDetails(mine, state, accounts, payees, privacy).zip(scheduleDetails(actual, state, accounts, payees, privacy))
    return real.zip(shown).mapNotNull { (raw, masked) ->
        val (label, edited) = masked.first
        ConflictFieldComparison(label, edited, masked.second.second, differs = raw.first.second != raw.second.second)
            .takeIf { it.differs }
    }
}

private fun List<BudgetRecordEntity>.names(): Map<String, String> =
    mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap()

@Composable
private fun scheduleDetails(
    schedule: LiveScheduleSummary,
    state: AppState,
    accounts: Map<String, String>,
    payees: Map<String, String>,
    privacy: ConflictPrivacy?,
): List<Pair<String, String>> {
    val none = stringResource(Res.string.sync_value_none)
    val name = { text: String -> privacy?.name(text) ?: text }
    return listOf(
        stringResource(Res.string.sync_history_field_name) to name(schedule.name),
        stringResource(Res.string.sync_field_amount) to schedule.amountLabel(state, hidden = privacy != null),
        stringResource(Res.string.sync_field_date) to scheduleRepeatLabel(schedule.dateValueJson).resolve(),
        stringResource(Res.string.sync_field_payee) to (schedule.payeeId?.let(payees::get)?.let(name) ?: none),
        stringResource(Res.string.sync_field_account) to (schedule.accountId?.let(accounts::get)?.let(name) ?: none),
        stringResource(Res.string.sync_history_field_posts_transaction) to
            stringResource(if (schedule.postsTransaction) Res.string.sync_mutation_on else Res.string.sync_mutation_off),
    )
}
