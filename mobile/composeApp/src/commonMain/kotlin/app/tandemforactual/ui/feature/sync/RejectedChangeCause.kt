package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.TARGET_PAYEE_ID_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_deleted_item_account
import app.tandemforactual.ui.generated.resources.sync_deleted_item_category
import app.tandemforactual.ui.generated.resources.sync_deleted_item_group
import app.tandemforactual.ui.generated.resources.sync_deleted_item_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_import_uncertain
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_account
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_category
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_group
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_payee
import app.tandemforactual.ui.generated.resources.sync_rejected_gone_schedule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val CREATE = "create"

internal enum class ChangeTarget(
    val gone: StringResource,
    val deleted: StringResource,
) {
    PAYEE(Res.string.sync_rejected_gone_payee, Res.string.sync_deleted_item_payee),
    ACCOUNT(Res.string.sync_rejected_gone_account, Res.string.sync_deleted_item_account),
    CATEGORY(Res.string.sync_rejected_gone_category, Res.string.sync_deleted_item_category),
    GROUP(Res.string.sync_rejected_gone_group, Res.string.sync_deleted_item_group),
}

private class ChangeRef(
    val target: ChangeTarget,
    val id: (QueuedBudgetReorder) -> String?,
)

private val itemRef = { target: ChangeTarget -> ChangeRef(target) { it.itemId } }

/** Every payee, account, category or group each kind of change names, by where its id is. */
private val refTable: Map<BudgetReorderKind, List<ChangeRef>> =
    buildMap {
        fun on(
            target: ChangeTarget,
            vararg kinds: BudgetReorderKind,
        ) = kinds.forEach { put(it, listOf(itemRef(target))) }
        on(
            ChangeTarget.PAYEE,
            BudgetReorderKind.RENAME_PAYEE,
            BudgetReorderKind.DELETE_PAYEE,
        )
        on(
            ChangeTarget.ACCOUNT,
            BudgetReorderKind.RENAME_ACCOUNT,
            BudgetReorderKind.CLOSE_ACCOUNT,
            BudgetReorderKind.REOPEN_ACCOUNT,
            BudgetReorderKind.SET_ACCOUNT_NOTE,
        )
        on(
            ChangeTarget.CATEGORY,
            BudgetReorderKind.RENAME_CATEGORY,
            BudgetReorderKind.REFRESH_CATEGORY_RENAME,
            BudgetReorderKind.HIDE_CATEGORY,
            BudgetReorderKind.SHOW_CATEGORY,
            BudgetReorderKind.DELETE_CATEGORY,
            BudgetReorderKind.SET_CATEGORY_NOTE,
            BudgetReorderKind.SET_CATEGORY_CARRYOVER,
        )
        on(
            ChangeTarget.GROUP,
            BudgetReorderKind.RENAME_CATEGORY_GROUP,
            BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
            BudgetReorderKind.DELETE_CATEGORY_GROUP,
            BudgetReorderKind.HIDE_CATEGORY_GROUP,
            BudgetReorderKind.SHOW_CATEGORY_GROUP,
            BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
        )
        put(
            BudgetReorderKind.MERGE_PAYEE,
            listOf(itemRef(ChangeTarget.PAYEE), ChangeRef(ChangeTarget.PAYEE) { it.targetId ?: payloadId(it, TARGET_PAYEE_ID_FIELD) }),
        )
        put(
            BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY,
            listOf(itemRef(ChangeTarget.PAYEE), ChangeRef(ChangeTarget.CATEGORY) { payloadId(it, CATEGORY_ID_FIELD) }),
        )
        put(
            BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
            listOf(itemRef(ChangeTarget.CATEGORY), ChangeRef(ChangeTarget.GROUP) { it.parentGroupId }),
        )
    }

private fun payloadId(
    mutation: QueuedBudgetReorder,
    field: String,
): String? = mutationPayload(mutation)?.stringValue(field)

/** What a change that names a [ChangeTarget] of a kind calls the missing item. Null for a kind that names none. */
internal fun deletedItemTarget(kind: BudgetReorderKind): ChangeTarget? = refTable[kind]?.firstOrNull()?.target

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
    return refTable[mutation.kind]
        ?.firstOrNull { ref -> ref.id(mutation)?.let { mobileSession.recordsOf(ref.target).isMissing(it) } == true }
        ?.target
        ?.gone
}

/** The rejection of an edit of an item Actual no longer has, or null for any other change. */
internal fun goneRejection(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    mobileSession: TandemMobileSession,
): StringResource? =
    goneItemReason(operation, mutation, mobileSession)
        ?.takeIf { operation.status == REJECTED_STATUS && operation.lastErrorCode == INVALID_REQUEST_ERROR_CODE }

private fun TandemMobileSession.recordsOf(target: ChangeTarget): List<BudgetRecordEntity> =
    when (target) {
        ChangeTarget.PAYEE -> storedPayeeRecords
        ChangeTarget.ACCOUNT -> accountRecords
        ChangeTarget.CATEGORY -> categoryRecords
        ChangeTarget.GROUP -> categoryGroupRecords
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
