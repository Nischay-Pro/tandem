package app.tandemforactual.ui.core.session.schedules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.READ_ONLY_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.madeAt
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.completeScheduleAction
import app.tandemforactual.data.store.markScheduleActionConflict
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.markScheduleActionUncertain
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.returnScheduleActionToQueue
import app.tandemforactual.data.store.sameActualServer
import app.tandemforactual.data.store.scheduleActionMadeAt
import app.tandemforactual.data.store.serverReasonFor
import app.tandemforactual.data.store.stopScheduleActionForNewerChange
import app.tandemforactual.ui.core.CACHE_OWNER_FIELD
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATED_SCHEDULE_ACTIONS
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.ENCRYPTED_FIELD
import app.tandemforactual.ui.core.EXPECTED_NEXT_DATE_FIELD
import app.tandemforactual.ui.core.EXPECTED_POSTED_FIELD
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_IN_PROGRESS_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_RESULT_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_UNCERTAIN_ERROR_CODE
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.QUEUE_RESTORE_RETRY_MILLIS
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.SCHEDULE_CHANGED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.indicatesTandemReachable
import app.tandemforactual.ui.core.session.recordWhileSending
import app.tandemforactual.ui.core.session.shouldKeepBudgetMutationQueued
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val SCHEDULE_ACTION_RETRY_INTERVAL_MILLIS = 30 * MILLIS_PER_SECOND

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
                    withTimeoutOrNull(SCHEDULE_ACTION_RETRY_INTERVAL_MILLIS) { awaitRetrySignal(observedRetrySignal, host.repository) }
                        ?: controller.scheduleActionRetrySignal
                pauseUntilRetrySignal = false
            }
            val storage = host.repository
            controller.restoreScheduleActionQueue()
            val request = nextQueuedAction()
            if (request == null) {
                observedRetrySignal = awaitRetrySignal(observedRetrySignal, storage)
                controller.refreshScheduleActionQueue()
                continue
            }
            awaitIdleSession()
            var mustWait = false
            controller.sendMutex.withLock {
                when (val prepared = prepare(request)) {
                    Prepared.Wait -> {
                        mustWait = true
                    }

                    Prepared.Skip -> {}

                    is Prepared.Ready -> {
                        pauseUntilRetrySignal = send(request, prepared)
                        observedRetrySignal = controller.scheduleActionRetrySignal
                    }
                }
            }
            if (mustWait) observedRetrySignal = awaitRetrySignal(observedRetrySignal, storage)
        }
    }

    private suspend fun awaitIdleSession() {
        snapshotFlow {
            !host.isSigningOut &&
                host.authenticatedDevice != null &&
                !host.isSyncing &&
                !host.isPerformingBudgetAction &&
                !isRetryingScheduleAction
        }.first { it }
    }

    /** Waits for a retry, or for other storage than [storage] to be bound. */
    private suspend fun awaitRetrySignal(
        observed: Int,
        storage: LocalBudgetRepository?,
    ): Int =
        snapshotFlow { controller.scheduleActionRetrySignal to host.repository }
            .first { (signal, bound) -> signal != observed || bound !== storage }
            .first

    private suspend fun nextQueuedAction(): OutboxOperationEntity? {
        val cacheOwner = host.activeBudgetCacheOwner()
        val actions = controller.pendingScheduleActions
        val elsewhere = actions.map { it.budgetId }.distinct().filter { host.writeLock.serverReasonFor(it) != null }
        return nextScheduleActionToSend(actions, elsewhere.toSet()) { canSendNow(it, cacheOwner) }
    }

    private fun queuedPayload(request: OutboxOperationEntity): JsonObject? = queuedScheduleActionPayload(request)

    /** Whether this action's budget is on the server, signed in and unlocked on this device. */
    private fun canSendNow(
        request: OutboxOperationEntity,
        cacheOwner: String?,
    ): Boolean {
        val payload = queuedPayload(request)?.takeIf { request.budgetId !in host.replacedBudgets } ?: return false
        val expectedOwner = payload[CACHE_OWNER_FIELD]?.jsonPrimitive?.contentOrNull
        // The budget's own owner says whose edits these are; the action only has to be for the same server.
        if (expectedOwner.isNullOrBlank() || !sameActualServer(expectedOwner, cacheOwner.orEmpty())) return false
        return payload[ENCRYPTED_FIELD]?.jsonPrimitive?.booleanOrNull != true ||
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
            val expectedPosted: Int,
        ) : Prepared
    }

    /** Checks the action can be sent by this signed-in account and budget, and claims it; invalid actions are rejected. */
    private suspend fun prepare(request: OutboxOperationEntity): Prepared {
        if (host.writeLock.reasonFor(request.budgetId) != null) return Prepared.Wait
        if (!host.isCurrentIdentityCacheOwner() || !canSendNow(request, host.activeBudgetCacheOwner())) return Prepared.Wait
        val payload = queuedPayload(request) ?: return Prepared.Wait
        val encryptionPassword = host.scheduleActionEncryptionPasswords[request.budgetId]
        val expectedNextDate = payload[EXPECTED_NEXT_DATE_FIELD]?.jsonPrimitive?.contentOrNull
        val fields = payload[FIELDS_FIELD] as? JsonObject
        val validAction =
            when (request.action) {
                in DATED_SCHEDULE_ACTIONS -> !expectedNextDate.isNullOrBlank()
                EDIT_ACTION, CREATE_ACTION -> fields != null
                in WHOLE_SCHEDULE_ACTIONS -> true
                else -> false
            }
        if (!validAction) {
            recordWhileSending { host.repository?.markScheduleActionRejected(request.operationId, "invalid-queued-action") }
            controller.refreshScheduleActionQueue(request.budgetId)
            return Prepared.Skip
        }
        val localRepository = host.repository ?: return Prepared.Skip
        if (!localRepository.beginScheduleAction(request.operationId)) {
            controller.refreshScheduleActionQueue(request.budgetId)
            return Prepared.Skip
        }
        controller.refreshScheduleActionQueue(request.budgetId)
        val name = payload[NAME_FIELD]?.jsonPrimitive?.contentOrNull
        val expectedPosted = payload[EXPECTED_POSTED_FIELD]?.jsonPrimitive?.intOrNull ?: 0
        return Prepared.Ready(localRepository, name, encryptionPassword, expectedNextDate, fields, expectedPosted)
    }

    /** Sends one action to Actual and records the outcome. Returns true when sending should pause until a retry. */
    private suspend fun send(
        request: OutboxOperationEntity,
        ready: Prepared.Ready,
    ): Boolean {
        val localRepository = ready.repository
        isRetryingScheduleAction = true
        return try {
            expectedResult { sendNow(request, ready) }.fold({ false }) { error ->
                if (error is TandemApiException) {
                    recordFailure(localRepository, request, error)
                } else {
                    recordWhileSending { localRepository.returnScheduleActionToQueue(request.operationId, NETWORK_ERROR_CODE) }
                    host.markServerReachable(false)
                    controller.refreshScheduleActionQueue(request.budgetId)
                    true
                }
            }
        } finally {
            isRetryingScheduleAction = false
        }
    }

    private suspend fun sendNow(
        request: OutboxOperationEntity,
        ready: Prepared.Ready,
    ) {
        host.sendForBudget(request.budgetId) {
            madeAt(request.scheduleActionMadeAt) {
                host.apiClient.manageBudgetSchedule(
                    budgetId = request.budgetId,
                    scheduleId = request.recordId,
                    action = request.action,
                    name = ready.name,
                    encryptionPassword = ready.encryptionPassword,
                    fields = ready.fields,
                    expectedNextDate = ready.expectedNextDate,
                    idempotencyKeyOverride = request.operationId,
                    expectedPosted = ready.expectedPosted,
                )
            }
        }
        // Once the server/direct budget commit succeeded, never let post-commit bookkeeping re-queue a committed action.
        expectedResult { ready.repository.completeScheduleAction(request.operationId) }
        expectedResult { controller.refreshScheduleActionQueue(request.budgetId) }
        if (!restoreQueuedBehind(request, controller.pendingScheduleActions)) refresh(request, ready.encryptionPassword)
    }

    private suspend fun refresh(
        request: OutboxOperationEntity,
        encryptionPassword: String?,
    ) {
        expectedResult {
            host.withoutBudgetActionFeedback {
                host.synchronize(request.budgetId, encryptionPassword, retryQueuedBudgetMutations = false)
            }
        }
    }

    private suspend fun recordFailure(
        localRepository: LocalBudgetRepository,
        request: OutboxOperationEntity,
        error: TandemApiException,
    ): Boolean {
        val pause =
            when {
                host.replacedBudgets.report(request.budgetId, error.errorCode) -> {
                    recordWhileSending { localRepository.returnScheduleActionToQueue(request.operationId, error.errorCode) }
                    false
                }

                error.errorCode == SCHEDULE_CHANGED_ERROR_CODE -> {
                    recordWhileSending { localRepository.markScheduleActionConflict(request.operationId, SCHEDULE_CHANGED_ERROR_CODE) }
                    false
                }

                error.errorCode in HELD_ERROR_CODES -> {
                    recordWhileSending { localRepository.returnScheduleActionToQueue(request.operationId, error.errorCode) }
                    true
                }

                error.errorCode in
                    setOf(OPERATION_UNCERTAIN_ERROR_CODE, OPERATION_IN_PROGRESS_ERROR_CODE, OPERATION_RESULT_UNAVAILABLE_ERROR_CODE) -> {
                    recordWhileSending { localRepository.markScheduleActionUncertain(request.operationId, error.errorCode) }
                    false
                }

                shouldKeepBudgetMutationQueued(error.httpStatus) -> {
                    recordWhileSending { localRepository.returnScheduleActionToQueue(request.operationId, error.errorCode) }
                    host.markServerReachable(error.indicatesTandemReachable())
                    true
                }

                error.errorCode == CHANGED_ON_ANOTHER_DEVICE -> {
                    recordWhileSending { localRepository.stopScheduleActionForNewerChange(request.operationId) }
                    refresh(request, host.scheduleActionEncryptionPasswords[request.budgetId])
                    false
                }

                else -> {
                    recordWhileSending { localRepository.markScheduleActionRejected(request.operationId, error.errorCode) }
                    if (request.action == RESTORE_ACTION) refresh(request, host.scheduleActionEncryptionPasswords[request.budgetId])
                    false
                }
            }
        controller.refreshScheduleActionQueue(request.budgetId)
        return pause
    }
}

/** Nothing is wrong with the action itself: the budget is closed to this sign-in for now, so it waits. */
private val HELD_ERROR_CODES =
    setOf(
        INVALID_DEVICE_CREDENTIAL_ERROR_CODE,
        SIGN_IN_REQUIRED_ERROR_CODE,
        SIGN_IN_EXPIRED_ERROR_CODE,
        IDENTITY_MISMATCH_ERROR_CODE,
        READ_ONLY_ERROR,
    )

/**
 * Undo was tapped while [delete] was being sent: its restore is queued, so refreshing between the two would flash the
 * delete. A refused restore refreshes instead.
 */
private fun restoreQueuedBehind(
    delete: OutboxOperationEntity,
    pending: List<OutboxOperationEntity>,
): Boolean =
    delete.action == DELETE_ACTION &&
        pending.any { it.action == RESTORE_ACTION && it.status == QUEUED_STATUS && it.recordId == delete.recordId }

internal fun queuedScheduleActionPayload(request: OutboxOperationEntity): JsonObject? =
    try {
        Json.parseToJsonElement(request.patchJson) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

/** The payee a queued schedule create or edit names, if any. */
internal fun OutboxOperationEntity.schedulePayeeId(): String? =
    ((queuedScheduleActionPayload(this)?.get(FIELDS_FIELD)) as? JsonObject)?.get(PAYEE_ID_FIELD)?.jsonPrimitive?.contentOrNull

/** The next action to send: not for a budget held elsewhere, not one that can't go yet, and not one whose payee Actual hasn't created. */
internal fun nextScheduleActionToSend(
    actions: List<OutboxOperationEntity>,
    elsewhere: Set<String>,
    canSend: (OutboxOperationEntity) -> Boolean,
): OutboxOperationEntity? = nextQueuedScheduleAction(actions) { it.budgetId in elsewhere || !canSend(it) || it.waitsForNewPayee() }

/** A schedule that names a payee still only on this device waits until Actual has created that payee. */
private fun OutboxOperationEntity.waitsForNewPayee(): Boolean = schedulePayeeId()?.startsWith(LOCAL_PAYEE_ID_PREFIX) == true
