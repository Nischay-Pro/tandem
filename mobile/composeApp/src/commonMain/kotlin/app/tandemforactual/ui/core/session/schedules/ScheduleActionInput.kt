package app.tandemforactual.ui.core.session.schedules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.MAX_SCHEDULE_NAME_LENGTH
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.ui.core.CACHE_OWNER_FIELD
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATED_SCHEDULE_ACTIONS
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.ENCRYPTED_FIELD
import app.tandemforactual.ui.core.EXPECTED_NEXT_DATE_FIELD
import app.tandemforactual.ui.core.EXPECTED_POSTED_FIELD
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.schedules.ScheduleActionController
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_action_wrong_account
import app.tandemforactual.ui.generated.resources.session_open_budget_first
import app.tandemforactual.ui.generated.resources.session_schedule_action_save_failed
import app.tandemforactual.ui.generated.resources.session_schedule_action_unsupported
import app.tandemforactual.ui.generated.resources.session_schedule_action_waiting
import app.tandemforactual.ui.generated.resources.session_schedule_name_required
import app.tandemforactual.ui.generated.resources.session_schedule_name_too_long
import app.tandemforactual.ui.generated.resources.session_schedule_queue_load_failed
import app.tandemforactual.ui.generated.resources.session_schedule_refresh_first
import app.tandemforactual.ui.generated.resources.session_schedule_save_failed
import app.tandemforactual.ui.generated.resources.session_schedule_storage_unavailable
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal suspend fun ScheduleActionController.manageBudgetSchedule(
    budgetId: String,
    scheduleId: String,
    action: String,
    name: String?,
    encryptionPassword: String?,
    fields: JsonObject? = null,
    expectedNextDate: String? = null,
    expectedPosted: Int = 0,
): Boolean {
    val cleanName = name?.trim()
    if (action == RENAME_ACTION && cleanName.isNullOrBlank()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_name_required))
        return false
    }
    if (cleanName != null && cleanName.length > MAX_SCHEDULE_NAME_LENGTH) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_name_too_long))
        return false
    }
    if (action in DATED_SCHEDULE_ACTIONS && expectedNextDate.isNullOrBlank()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_refresh_first))
        return false
    }
    if (action !in DATED_SCHEDULE_ACTIONS + WHOLE_SCHEDULE_ACTIONS + setOf(EDIT_ACTION, CREATE_ACTION)) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_action_unsupported))
        return false
    }
    if (action in setOf(EDIT_ACTION, CREATE_ACTION) && fields == null) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_save_failed))
        return false
    }
    return enqueueScheduleAction(
        budgetId = budgetId,
        scheduleId = scheduleId,
        action = action,
        expectedNextDate = expectedNextDate,
        expectedPosted = expectedPosted,
        name = cleanName,
        fields = fields,
        encryptionPassword = encryptionPassword,
    )
}

private suspend fun ScheduleActionController.enqueueScheduleAction(
    budgetId: String,
    scheduleId: String,
    action: String,
    expectedNextDate: String?,
    expectedPosted: Int,
    name: String? = null,
    fields: JsonObject? = null,
    encryptionPassword: String?,
): Boolean {
    val localRepository = host.repository
    if (host.refuseWriteInReadOnlyMode()) {
        host.reportBudgetActionMessage(host.transactionWriteMessage)
        return false
    }
    if (localRepository == null) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_storage_unavailable))
        return false
    }
    if (budgetId.isBlank()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_open_budget_first))
        return false
    }
    val cacheOwner = host.budgetCacheOwnerForLocalEdit()
    if (cacheOwner.isNullOrBlank() || !host.isCurrentIdentityCacheOwner()) {
        host.reportBudgetActionMessage(host.notOwnerMessage(uiText(Res.string.session_budget_action_wrong_account)))
        return false
    }
    if (!restoreScheduleActionQueue()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_queue_load_failed))
        return false
    }
    val payload =
        buildJsonObject {
            expectedNextDate?.let { put(EXPECTED_NEXT_DATE_FIELD, it) }
            if (expectedPosted > 0) put(EXPECTED_POSTED_FIELD, expectedPosted)
            name?.let { put(NAME_FIELD, it) }
            fields?.let { put(FIELDS_FIELD, it) }
            put(CACHE_OWNER_FIELD, cacheOwner)
            put(ENCRYPTED_FIELD, !encryptionPassword.isNullOrBlank())
        }.toString()
    return saveScheduleAction(
        localRepository,
        LocalScheduleActionOutboxItem(
            operationId = Uuid.random().toString(),
            budgetId = budgetId,
            scheduleId = scheduleId,
            action = action,
            payloadJson = payload,
            createdAtEpochMs = host.nowEpochMillis(),
        ),
        encryptionPassword,
    )
}

private suspend fun ScheduleActionController.saveScheduleAction(
    localRepository: LocalBudgetRepository,
    item: LocalScheduleActionOutboxItem,
    encryptionPassword: String?,
): Boolean {
    val budgetId = item.budgetId
    return recoverExpected(
        {
            val operation = localRepository.enqueueScheduleAction(item)
            if (!encryptionPassword.isNullOrBlank()) host.scheduleActionEncryptionPasswords[budgetId] = encryptionPassword
            refreshScheduleActionQueue(budgetId)
            host.loadLocalRecords(budgetId)
            host.reportBudgetActionMessage(null)
            scheduleActionRetrySignal += 1
            operation.status in setOf(QUEUED_STATUS, SENDING_STATUS, COMMITTED_STATUS)
        },
    ) { error ->
        host.reportBudgetActionMessage(
            when (error) {
                is LocalOperationConflictException -> uiText(Res.string.session_schedule_action_waiting)
                else -> localStorageFailureMessage(error, uiText(Res.string.session_schedule_action_save_failed))
            },
        )
        false
    }
}

/** Schedule actions that need only the schedule's id. */
internal val WHOLE_SCHEDULE_ACTIONS = setOf(COMPLETE_ACTION, RESTART_ACTION, DELETE_ACTION, RESTORE_ACTION)
