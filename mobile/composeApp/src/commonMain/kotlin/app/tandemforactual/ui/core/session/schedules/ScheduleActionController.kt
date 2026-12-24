package app.tandemforactual.ui.core.session.schedules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.cancelQueuedScheduleAction
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.data.store.recoverInterruptedScheduleActions
import app.tandemforactual.data.store.retryScheduleActionCheck
import app.tandemforactual.data.store.sendChosenScheduleAction
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.EXPECTED_NEXT_DATE_FIELD
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SCHEDULE_CHANGED_ERROR_CODE
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val blockingStatuses = setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS)

/**
 * The oldest queued action for each schedule that has no earlier action still awaiting an outcome. Actions that can't be
 * sent yet are passed over so they don't hold up other budgets.
 */
internal fun nextQueuedScheduleAction(
    actions: List<OutboxOperationEntity>,
    isWaiting: (OutboxOperationEntity) -> Boolean = { false },
): OutboxOperationEntity? =
    actions.firstOrNull { candidate ->
        candidate.status == QUEUED_STATUS &&
            !isWaiting(candidate) &&
            actions.none { earlier ->
                earlier.operationId != candidate.operationId &&
                    earlier.budgetId == candidate.budgetId &&
                    earlier.recordId == candidate.recordId &&
                    (earlier.status in blockingStatuses || earlier.waitsForNewerChoice()) &&
                    earlier.createdAtEpochMs <= candidate.createdAtEpochMs &&
                    (earlier.createdAtEpochMs < candidate.createdAtEpochMs || earlier.operationId < candidate.operationId)
            }
    }

/** Schedule actions (post, skip, edit, create, delete) saved on the device and sent to Actual in order once there's a connection. */
internal class ScheduleActionController(
    internal val host: SessionHost,
) {
    internal var scheduleActionRetrySignal by mutableStateOf(0)

    private val scheduleActionQueueMutex = Mutex()

    /** Held while an action is sent, and to keep any from being sent. */
    internal val sendMutex = Mutex()

    private var scheduleActionQueueLoaded = false

    var pendingScheduleActions by mutableStateOf<List<OutboxOperationEntity>>(emptyList())
        private set

    private val sender = ScheduleActionSender(this)

    fun pendingScheduleActionsFor(
        budgetId: String,
        scheduleId: String,
    ): List<OutboxOperationEntity> = pendingScheduleActions.filter { it.budgetId == budgetId && it.recordId == scheduleId }

    fun scheduleActionStatusMessage(operation: OutboxOperationEntity): UiText = scheduleActionStatusText(operation)

    fun scheduleActionStatusActionLabel(operation: OutboxOperationEntity): UiText? =
        scheduleActionStatusAction(operation)?.label?.let(::uiText)

    fun performScheduleActionStatusAction(operation: OutboxOperationEntity) {
        when (scheduleActionStatusAction(operation)) {
            ScheduleStatusAction.CHECK_STATUS -> {
                retryScheduleActionStatus(operation.operationId)
            }

            ScheduleStatusAction.UNDO -> {
                host.sessionScope.launch {
                    val localRepository = host.repository ?: return@launch
                    if (localRepository.cancelQueuedScheduleAction(operation.operationId)) {
                        refreshScheduleActionQueue()
                        host.reportBudgetActionMessage(null)
                    }
                }
            }

            ScheduleStatusAction.RETRY -> {
                retryQueuedScheduleActions()
            }

            null -> {}
        }
    }

    fun scheduleActionCanBeReplaced(
        operation: OutboxOperationEntity,
        currentNextDate: String,
    ): Boolean {
        if (operation.status != CONFLICT_STATUS || operation.lastErrorCode != SCHEDULE_CHANGED_ERROR_CODE) return false
        val pendingDate =
            runCatching {
                Json
                    .parseToJsonElement(operation.patchJson)
                    .jsonObject[EXPECTED_NEXT_DATE_FIELD]
                    ?.jsonPrimitive
                    ?.contentOrNull
            }.getOrNull()
        return !pendingDate.isNullOrBlank() && pendingDate != currentNextDate
    }

    fun retryScheduleActionStatus(operationId: String) {
        host.sessionScope.launch {
            val localRepository = host.repository ?: return@launch
            val operation = localRepository.findWrite(operationId) ?: return@launch
            if (operation.recordType != SCHEDULE_ACTION_RECORD || operation.status != UNCERTAIN_STATUS) return@launch
            runCatching { localRepository.retryScheduleActionCheck(operationId) }
            refreshScheduleActionQueue(operation.budgetId)
            scheduleActionRetrySignal += 1
        }
    }

    /** Sends an action a newer change from another device stopped, as the person chose; false when it can't be queued. */
    suspend fun useOverNewerChange(operation: OutboxOperationEntity): Boolean {
        val localRepository = host.repository ?: return false
        val queued =
            recoverExpected({ localRepository.sendChosenScheduleAction(operation.operationId).status == QUEUED_STATUS }) { false }
        refreshScheduleActionQueue(operation.budgetId)
        retryQueuedScheduleActions()
        return queued
    }

    internal suspend fun restoreScheduleActionQueue(): Boolean =
        scheduleActionQueueMutex.withLock {
            if (scheduleActionQueueLoaded) return@withLock true
            val localRepository = host.repository
            if (localRepository == null) {
                scheduleActionQueueLoaded = true
                return@withLock true
            }
            recoverExpected(
                {
                    localRepository.recoverInterruptedScheduleActions()
                    pendingScheduleActions = localRepository.readScheduleActionQueue()
                    scheduleActionQueueLoaded = true
                    true
                },
            ) { false }
        }

    internal suspend fun refreshScheduleActionQueue(budgetId: String? = null) {
        val localRepository = host.repository ?: return
        // The posts are what show or hide a bill's transactions, so a change in them changes the rows the lists show.
        val posts = { actions: List<OutboxOperationEntity> ->
            actions.filter { it.action == POST_ACTION || it.action == UNPOST_ACTION }.associateBy { it.operationId to it.status }
        }
        val changedBudgets =
            scheduleActionQueueMutex.withLock {
                val before = posts(pendingScheduleActions)
                pendingScheduleActions = localRepository.readScheduleActionQueue()
                scheduleActionQueueLoaded = true
                if (!budgetId.isNullOrBlank()) host.replacePendingWrites(localRepository.readPendingWrites(budgetId))
                val after = posts(pendingScheduleActions)
                ((before - after.keys).values + (after - before.keys).values).map { it.budgetId }.toSet()
            }
        changedBudgets.forEach { host.loadLocalRecords(it) }
    }

    fun retryQueuedScheduleActions() {
        scheduleActionRetrySignal += 1
    }

    /** Sends saved schedule changes in order after a connection is available. */
    suspend fun processQueuedScheduleActions() = sender.run()
}
