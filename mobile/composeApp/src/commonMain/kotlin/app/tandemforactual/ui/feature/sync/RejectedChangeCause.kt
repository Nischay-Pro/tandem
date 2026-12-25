package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_import_uncertain
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_account
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_category
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_payee
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_schedule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val CREATE = "create"

private enum class ChangeTarget(
    val gone: StringResource,
) {
    PAYEE(Res.string.sync_rejected_gone_payee),
    ACCOUNT(Res.string.sync_rejected_gone_account),
    CATEGORY(Res.string.sync_rejected_gone_category),
}

private val changeTargets =
    mapOf(
        BudgetReorderKind.RENAME_PAYEE to ChangeTarget.PAYEE,
        BudgetReorderKind.MERGE_PAYEE to ChangeTarget.PAYEE,
        BudgetReorderKind.DELETE_PAYEE to ChangeTarget.PAYEE,
        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY to ChangeTarget.PAYEE,
        BudgetReorderKind.RENAME_ACCOUNT to ChangeTarget.ACCOUNT,
        BudgetReorderKind.CLOSE_ACCOUNT to ChangeTarget.ACCOUNT,
        BudgetReorderKind.REOPEN_ACCOUNT to ChangeTarget.ACCOUNT,
        BudgetReorderKind.SET_ACCOUNT_NOTE to ChangeTarget.ACCOUNT,
        BudgetReorderKind.RENAME_CATEGORY to ChangeTarget.CATEGORY,
        BudgetReorderKind.REFRESH_CATEGORY_RENAME to ChangeTarget.CATEGORY,
        BudgetReorderKind.HIDE_CATEGORY to ChangeTarget.CATEGORY,
        BudgetReorderKind.SHOW_CATEGORY to ChangeTarget.CATEGORY,
        BudgetReorderKind.DELETE_CATEGORY to ChangeTarget.CATEGORY,
        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP to ChangeTarget.CATEGORY,
        BudgetReorderKind.SET_CATEGORY_NOTE to ChangeTarget.CATEGORY,
        BudgetReorderKind.SET_CATEGORY_CARRYOVER to ChangeTarget.CATEGORY,
    )

/** Why Actual refused an edit of a payee, account, category or schedule: it is gone there, as the last sync shows. Null when it exists. */
internal fun goneItemReason(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    mobileSession: TandemMobileSession,
): StringResource? {
    if (mobileSession.pendingWrites.any { it.recordId == operation.recordId && it.action.contains(CREATE, ignoreCase = true) }) {
        return null
    }
    if (operation.recordType == SCHEDULE_ACTION_RECORD) {
        return Res.string.sync_rejected_gone_schedule.takeIf { mobileSession.scheduleRecords.isMissing(operation.recordId) }
    }
    if (mutation == null) return null
    val target = changeTargets[mutation.kind] ?: return null
    val records =
        when (target) {
            ChangeTarget.PAYEE -> mobileSession.storedPayeeRecords
            ChangeTarget.ACCOUNT -> mobileSession.accountRecords
            ChangeTarget.CATEGORY -> mobileSession.categoryRecords
        }
    return target.gone.takeIf { records.isMissing(mutation.itemId) }
}

private fun List<BudgetRecordEntity>.isMissing(id: String): Boolean = isNotEmpty() && none { it.recordId == id && !it.remoteDeleted }

/** Where to look for an import whose result is unknown. */
@Composable
internal fun importCheckReason(
    mutation: QueuedBudgetReorder,
    mobileSession: TandemMobileSession,
): String? {
    val payload = mutationPayload(mutation) ?: return null
    val account = mobileSession.accountRecords.firstOrNull { it.recordId == payload.stringValue(ACCOUNT_ID_FIELD) }?.recordName()
    val dates = importDates(payload)
    return if (account == null || dates.isEmpty()) {
        null
    } else {
        stringResource(
            Res.string.sync_mutation_reason_import_uncertain,
            maskedName(account),
            formatLiveDate(dates.min()),
            formatLiveDate(dates.max()),
        )
    }
}

private fun importDates(payload: JsonObject): List<String> =
    (payload[TRANSACTIONS_FIELD] as? JsonArray)
        .orEmpty()
        .mapNotNull { (it as? JsonObject)?.stringValue(DATE_FIELD) }
