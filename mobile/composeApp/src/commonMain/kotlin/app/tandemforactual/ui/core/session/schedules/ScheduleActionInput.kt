package app.tandemforactual.ui.core.session.schedules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.MAX_NAME_LENGTH
import app.tandemforactual.ui.core.session.localStorageFailureMessage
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
): Boolean {
    val cleanName = name?.trim()
    if (action == "rename" && cleanName.isNullOrBlank()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_name_required))
        return false
    }
    if (cleanName != null && cleanName.length > MAX_NAME_LENGTH) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_name_too_long))
        return false
    }
    if (action in setOf("post", "skip") && expectedNextDate.isNullOrBlank()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_refresh_first))
        return false
    }
    if (action !in setOf("post", "skip", "edit", "create", "delete")) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_action_unsupported))
        return false
    }
    if (action in setOf("edit", "create") && fields == null) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_save_failed))
        return false
    }
    return enqueueScheduleAction(
        budgetId = budgetId,
        scheduleId = scheduleId,
        action = action,
        expectedNextDate = expectedNextDate,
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
        host.reportBudgetActionMessage(uiText(Res.string.session_budget_action_wrong_account))
        return false
    }
    if (!restoreScheduleActionQueue()) {
        host.reportBudgetActionMessage(uiText(Res.string.session_schedule_queue_load_failed))
        return false
    }
    val payload =
        buildJsonObject {
            expectedNextDate?.let { put("expectedNextDate", it) }
            name?.let { put("name", it) }
            fields?.let { put("fields", it) }
            put("cacheOwner", cacheOwner)
            put("encrypted", !encryptionPassword.isNullOrBlank())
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
            host.reportBudgetActionMessage(null)
            scheduleActionRetrySignal += 1
            operation.status in setOf("queued", "sending", "committed")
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
