package app.tandemforactual.ui.core.session.schedules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.completeScheduleAction
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.markScheduleActionConflict
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.markScheduleActionUncertain
import app.tandemforactual.data.store.returnScheduleActionToQueue
import app.tandemforactual.ui.core.session.indicatesTandemReachable
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.shouldKeepBudgetMutationQueued
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val QUEUE_RESTORE_RETRY_MILLIS = 1_000L
private const val SCHEDULE_ACTION_RETRY_INTERVAL_MILLIS = 30_000L

/** Sends queued schedule actions to Actual one at a time, in order, and records each outcome. */
internal class ScheduleActionSender(
    private val controller: ScheduleActionController,
) {
    private val host get() = controller.host

    private var isRetryingScheduleAction by mutableStateOf(false)

    suspend fun run() {
        while (!controller.restoreScheduleActionQueue()) delay(QUEUE_RESTORE_RETRY_MILLIS)
        var observedRetrySignal = controller.scheduleActionRetrySignal
        var pauseUntilRetrySignal = false
        while (true) {
            if (pauseUntilRetrySignal) {
                observedRetrySignal =
                    withTimeoutOrNull(SCHEDULE_ACTION_RETRY_INTERVAL_MILLIS) { awaitRetrySignal(observedRetrySignal) }
                        ?: controller.scheduleActionRetrySignal
                pauseUntilRetrySignal = false
            }
            val request = nextQueuedAction()
            if (request == null) {
                observedRetrySignal = awaitRetrySignal(observedRetrySignal)
                controller.refreshScheduleActionQueue()
                continue
            }
            snapshotFlow {
                !host.isSigningOut &&
                    host.authenticatedDevice != null &&
                    !host.isSyncing &&
                    !host.isPerformingBudgetAction &&
                    !isRetryingScheduleAction
            }.first { it }
            when (val prepared = prepare(request)) {
                Prepared.Wait -> {
                    observedRetrySignal = awaitRetrySignal(observedRetrySignal)
                }

                Prepared.Skip -> {}

                is Prepared.Ready -> {
                    pauseUntilRetrySignal = send(request, prepared)
                    observedRetrySignal = controller.scheduleActionRetrySignal
                }
            }
        }
    }

    private suspend fun awaitRetrySignal(observed: Int): Int =
        snapshotFlow { controller.scheduleActionRetrySignal }.first { it != observed }

    private suspend fun nextQueuedAction(): OutboxOperationEntity? {
        val cacheOwner = host.activeBudgetCacheOwner()
        return nextQueuedScheduleAction(controller.pendingScheduleActions) { !canSendNow(it, cacheOwner) }
    }

    private fun queuedPayload(request: OutboxOperationEntity): JsonObject? =
        runCatching { Json.parseToJsonElement(request.patchJson).jsonObject }.getOrNull()

    /** Whether this action's budget is signed in and unlocked on this device. */
    private fun canSendNow(
        request: OutboxOperationEntity,
        cacheOwner: String?,
    ): Boolean {
        val payload = queuedPayload(request) ?: return false
        val expectedOwner = payload["cacheOwner"]?.jsonPrimitive?.contentOrNull
        if (expectedOwner.isNullOrBlank() || expectedOwner != cacheOwner) return false
        return payload["encrypted"]?.jsonPrimitive?.booleanOrNull != true ||
            !host.scheduleActionEncryptionPasswords[request.budgetId].isNullOrBlank()
    }

    private sealed interface Prepared {
        data object Wait : Prepared

        data object Skip : Prepared

        data class Ready(
            val repository: LocalBudgetRepository,
            val name: String?,
            val encryptionPassword: String?,
            val expectedNextDate: String?,
            val fields: JsonObject?,
        ) : Prepared
    }

    /** Checks the action can be sent by this signed-in account and budget, and claims it; invalid actions are rejected. */
    private suspend fun prepare(request: OutboxOperationEntity): Prepared {
        if (host.writeLock.isLocked()) return Prepared.Wait
        if (!host.isCurrentIdentityCacheOwner() || !canSendNow(request, host.activeBudgetCacheOwner())) return Prepared.Wait
        val payload = queuedPayload(request) ?: return Prepared.Wait
        val encryptionPassword = host.scheduleActionEncryptionPasswords[request.budgetId]
        val expectedNextDate = payload["expectedNextDate"]?.jsonPrimitive?.contentOrNull
        val fields = payload["fields"] as? JsonObject
        val validAction =
            when (request.action) {
                "post", "skip" -> !expectedNextDate.isNullOrBlank()
                "edit", "create" -> fields != null
                "delete" -> true
                else -> false
            }
        if (!validAction) {
            host.repository?.markScheduleActionRejected(request.operationId, "invalid-queued-action")
            controller.refreshScheduleActionQueue(request.budgetId)
            return Prepared.Skip
        }
        val localRepository = host.repository ?: return Prepared.Skip
        if (!localRepository.beginScheduleAction(request.operationId)) {
            controller.refreshScheduleActionQueue(request.budgetId)
            return Prepared.Skip
        }
        controller.refreshScheduleActionQueue(request.budgetId)
        val name = payload["name"]?.jsonPrimitive?.contentOrNull
        return Prepared.Ready(localRepository, name, encryptionPassword, expectedNextDate, fields)
    }

    /** Sends one action to Actual and records the outcome. Returns true when sending should pause until a retry. */
    private suspend fun send(
        request: OutboxOperationEntity,
        ready: Prepared.Ready,
    ): Boolean {
        val localRepository = ready.repository
        isRetryingScheduleAction = true
        return try {
            recoverExpected(
                {
                    try {
                        sendNow(request, ready)
                        false
                    } catch (error: TandemApiException) {
                        recordFailure(localRepository, request, error)
                    }
                },
            ) {
                localRepository.returnScheduleActionToQueue(request.operationId, "network-error")
                host.markServerReachable(false)
                controller.refreshScheduleActionQueue(request.budgetId)
                true
            }
        } finally {
            isRetryingScheduleAction = false
        }
    }

    private suspend fun sendNow(
        request: OutboxOperationEntity,
        ready: Prepared.Ready,
    ) {
        host.apiClient.withExclusiveSession {
            host.apiClient.manageBudgetSchedule(
                budgetId = request.budgetId,
                scheduleId = request.recordId,
                action = request.action,
                name = ready.name,
                encryptionPassword = ready.encryptionPassword,
                fields = ready.fields,
                expectedNextDate = ready.expectedNextDate,
                idempotencyKeyOverride = request.operationId,
            )
        }
        ready.repository.completeScheduleAction(request.operationId)
        controller.refreshScheduleActionQueue(request.budgetId)
        host.withoutBudgetActionFeedback {
            host.synchronize(request.budgetId, ready.encryptionPassword, retryQueuedBudgetMutations = false)
        }
    }

    private suspend fun recordFailure(
        localRepository: LocalBudgetRepository,
        request: OutboxOperationEntity,
        error: TandemApiException,
    ): Boolean {
        val pause =
            when {
                error.errorCode == "schedule_changed" -> {
                    localRepository.markScheduleActionConflict(request.operationId, "schedule_changed")
                    false
                }

                error.errorCode in setOf("invalid_device_credential", "sign_in_required", "sign_in_expired") -> {
                    localRepository.returnScheduleActionToQueue(request.operationId, error.errorCode)
                    true
                }

                error.errorCode in setOf("operation_uncertain", "operation_in_progress", "operation_result_unavailable") -> {
                    localRepository.markScheduleActionUncertain(request.operationId, error.errorCode)
                    false
                }

                shouldKeepBudgetMutationQueued(error.httpStatus) -> {
                    localRepository.returnScheduleActionToQueue(request.operationId, error.errorCode)
                    host.markServerReachable(error.indicatesTandemReachable())
                    true
                }

                else -> {
                    localRepository.markScheduleActionRejected(request.operationId, error.errorCode)
                    false
                }
            }
        controller.refreshScheduleActionQueue(request.budgetId)
        return pause
    }
}
