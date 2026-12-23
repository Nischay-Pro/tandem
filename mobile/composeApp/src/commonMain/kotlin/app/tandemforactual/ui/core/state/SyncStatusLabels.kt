@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.CURRENCY_CODE_LENGTH
import app.tandemforactual.ui.core.DISCARDED_BY_USER_ERROR_CODE
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SUPERSEDED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review
import app.tandemforactual.ui.generated.resources.activity_sync_waiting
import app.tandemforactual.ui.generated.resources.bank_synced_at
import app.tandemforactual.ui.generated.resources.budget_category_count
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import app.tandemforactual.ui.generated.resources.session_list_comma
import app.tandemforactual.ui.generated.resources.sync_caption_failed
import app.tandemforactual.ui.generated.resources.sync_caption_just_now
import app.tandemforactual.ui.generated.resources.sync_caption_minutes_ago
import app.tandemforactual.ui.generated.resources.sync_caption_waiting_changes
import app.tandemforactual.ui.generated.resources.sync_cloud_attention
import app.tandemforactual.ui.generated.resources.sync_cloud_conflicts
import app.tandemforactual.ui.generated.resources.sync_cloud_off
import app.tandemforactual.ui.generated.resources.sync_cloud_reasons_three
import app.tandemforactual.ui.generated.resources.sync_cloud_rejected_edits
import app.tandemforactual.ui.generated.resources.sync_cloud_review
import app.tandemforactual.ui.generated.resources.sync_cloud_synced
import app.tandemforactual.ui.generated.resources.sync_cloud_syncing
import app.tandemforactual.ui.generated.resources.sync_cloud_unknown_edits
import app.tandemforactual.ui.generated.resources.sync_cloud_waiting
import app.tandemforactual.ui.generated.resources.sync_history_added
import app.tandemforactual.ui.generated.resources.sync_history_deleted
import app.tandemforactual.ui.generated.resources.sync_history_edited
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_change
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_status_offline_title
import app.tandemforactual.ui.generated.resources.sync_syncing
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.sync_write_discarded
import app.tandemforactual.ui.generated.resources.sync_write_saved
import app.tandemforactual.ui.generated.resources.sync_write_sending
import app.tandemforactual.ui.generated.resources.sync_write_sent
import app.tandemforactual.ui.generated.resources.sync_write_status_unknown
import app.tandemforactual.ui.generated.resources.sync_write_superseded
import app.tandemforactual.ui.generated.resources.sync_write_undone
import app.tandemforactual.ui.generated.resources.transaction_sync_unconfirmed
import app.tandemforactual.ui.generated.resources.transaction_sync_waiting
import org.jetbrains.compose.resources.StringResource

internal fun budgetDisplayNameForHeader(name: String): String {
    val segments = name.split(" · ")
    return segments.firstOrNull { segment ->
        val codeStart = segment.lastIndexOf('(')
        segment.endsWith(')') &&
            codeStart >= 0 &&
            segment.substring(codeStart + 1, segment.lastIndex).length == CURRENCY_CODE_LENGTH &&
            segment.substring(codeStart + 1, segment.lastIndex).all { it in 'A'..'Z' }
    } ?: segments.firstOrNull().orEmpty()
}

internal fun categoryCountLabel(count: Int): UiText = count.coerceAtLeast(0).let { pluralUiText(Res.plurals.budget_category_count, it, it) }

internal fun mainCloudStatusAccessibilityDescription(
    status: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
): UiText {
    val conflictCount = pendingWriteStatuses.count { it == CONFLICT_STATUS }
    val uncertainCount = pendingWriteStatuses.count { it == UNCERTAIN_STATUS }
    val rejectedCount = pendingWriteStatuses.count { it == REJECTED_STATUS }
    val reviewCount = conflictCount + uncertainCount + rejectedCount
    if (reviewCount == 0) {
        return when (status) {
            MainCloudStatus.OFF -> uiText(Res.string.sync_cloud_off)
            MainCloudStatus.OFFLINE -> uiText(Res.string.sync_status_offline_title)
            MainCloudStatus.SYNCED -> uiText(Res.string.sync_cloud_synced)
            MainCloudStatus.SYNCING -> uiText(Res.string.sync_cloud_syncing)
            MainCloudStatus.WAITING -> uiText(Res.string.sync_cloud_waiting)
            MainCloudStatus.ERROR -> uiText(Res.string.sync_cloud_attention)
        }
    }

    val reasons =
        buildList {
            if (conflictCount > 0) add(pluralUiText(Res.plurals.sync_cloud_conflicts, conflictCount, conflictCount))
            if (uncertainCount > 0) add(pluralUiText(Res.plurals.sync_cloud_unknown_edits, uncertainCount, uncertainCount))
            if (rejectedCount > 0) add(pluralUiText(Res.plurals.sync_cloud_rejected_edits, rejectedCount, rejectedCount))
        }
    val joined =
        when (reasons.size) {
            1 -> reasons[0]
            2 -> uiText(Res.string.session_list_comma, reasons[0], reasons[1])
            else -> uiText(Res.string.sync_cloud_reasons_three, reasons[0], reasons[1], reasons[2])
        }
    return pluralUiText(Res.plurals.sync_cloud_review, reviewCount, reviewCount, joined)
}

internal enum class MainCloudStatus {
    OFF,
    OFFLINE,
    SYNCED,
    SYNCING,
    WAITING,
    ERROR,
    ;

    /** Offline as soon as the device has no network, rather than synced or waiting until a sync fails. */
    fun offlineWhen(deviceOffline: Boolean): MainCloudStatus =
        when {
            !deviceOffline -> this
            this == SYNCED || this == WAITING -> OFFLINE
            else -> this
        }
}

internal fun resolveMainCloudStatus(
    syncEnabled: Boolean,
    isSyncing: Boolean,
    hasSyncError: Boolean,
    persistedSyncStatus: String?,
    pendingWriteStatuses: Collection<String>,
    hasSuccessfulSync: Boolean,
    hasPendingBudgetChanges: Boolean = false,
    budgetChangesWaitingForConnection: Boolean = false,
): MainCloudStatus {
    val hasWriteNeedingReview = pendingWriteStatuses.any { it in setOf(CONFLICT_STATUS, UNCERTAIN_STATUS, REJECTED_STATUS) }
    if (hasWriteNeedingReview) return MainCloudStatus.ERROR
    if (isSyncing || persistedSyncStatus == "SYNCING") return MainCloudStatus.SYNCING
    if (budgetChangesWaitingForConnection) return MainCloudStatus.ERROR
    if (!syncEnabled) return if (hasPendingBudgetChanges) MainCloudStatus.ERROR else MainCloudStatus.OFF

    if (hasSyncError || persistedSyncStatus in setOf("FAILED", "NEEDS_FULL_SYNC")) {
        return MainCloudStatus.ERROR
    }
    if (pendingWriteStatuses.any { it in setOf(QUEUED_STATUS, SENDING_STATUS) } || hasPendingBudgetChanges) return MainCloudStatus.WAITING
    return if (hasSuccessfulSync) MainCloudStatus.SYNCED else MainCloudStatus.ERROR
}

/** What happened to [subject] in one edit sent from this device, such as “Added Market”. */
internal fun deviceWriteActionLabel(
    action: String,
    subject: Any,
): UiText =
    when (action) {
        LocalWriteAction.CREATE.name -> uiText(Res.string.sync_history_added, subject)
        LocalWriteAction.DELETE.name -> uiText(Res.string.sync_history_deleted, subject)
        else -> uiText(Res.string.sync_history_edited, subject)
    }

internal fun deviceWriteStatusLabel(
    status: String,
    lastErrorCode: String?,
): UiText =
    when (status) {
        COMMITTED_STATUS -> {
            uiText(Res.string.sync_write_sent)
        }

        QUEUED_STATUS -> {
            uiText(Res.string.transaction_sync_waiting)
        }

        SENDING_STATUS -> {
            uiText(Res.string.sync_write_sending)
        }

        DISCARDED_STATUS -> {
            uiText(
                if (lastErrorCode ==
                    DISCARDED_BY_USER_ERROR_CODE
                ) {
                    Res.string.sync_write_undone
                } else {
                    Res.string.sync_write_discarded
                },
            )
        }

        SUPERSEDED_STATUS -> {
            uiText(Res.string.sync_write_superseded)
        }

        REJECTED_STATUS -> {
            uiText(Res.string.sync_rejected_title)
        }

        CONFLICT_STATUS -> {
            uiText(Res.string.sync_needs_review)
        }

        UNCERTAIN_STATUS -> {
            uiText(Res.string.transaction_sync_unconfirmed)
        }

        else -> {
            uiText(Res.string.sync_write_status_unknown)
        }
    }

/** Short status shown under the budget name, so sync state reads at a glance without opening Sync Center. */
internal fun headerSyncCaption(
    status: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    lastSyncedAtEpochMs: Long?,
    nowEpochMs: Long,
    formatMoment: (Long, Long) -> String = ::formatMomentAtEpochMilliseconds,
): UiText? {
    val needsReview = pendingWriteStatuses.count { it in setOf(CONFLICT_STATUS, UNCERTAIN_STATUS, REJECTED_STATUS) }
    val waiting = pendingWriteStatuses.count { it in setOf(QUEUED_STATUS, SENDING_STATUS) }
    return when {
        needsReview > 0 -> {
            pluralUiText(Res.plurals.activity_sync_needs_review, needsReview, needsReview)
        }

        status == MainCloudStatus.SYNCING -> {
            uiText(Res.string.sync_syncing)
        }

        status == MainCloudStatus.ERROR -> {
            uiText(Res.string.sync_caption_failed)
        }

        status == MainCloudStatus.WAITING && waiting > 0 -> {
            pluralUiText(Res.plurals.sync_caption_waiting_changes, waiting, waiting)
        }

        status == MainCloudStatus.WAITING -> {
            uiText(Res.string.budget_waiting_to_sync)
        }

        waiting > 0 -> {
            pluralUiText(Res.plurals.activity_sync_waiting, waiting, waiting)
        }

        status == MainCloudStatus.OFF -> {
            uiText(Res.string.sync_saved_on_this_device)
        }

        lastSyncedAtEpochMs == null -> {
            null
        }

        nowEpochMs - lastSyncedAtEpochMs < MILLIS_PER_MINUTE -> {
            uiText(Res.string.sync_caption_just_now)
        }

        nowEpochMs - lastSyncedAtEpochMs < MILLIS_PER_HOUR -> {
            minutesAgoCaption(
                ((nowEpochMs - lastSyncedAtEpochMs) / MILLIS_PER_MINUTE).toInt(),
            )
        }

        else -> {
            uiText(Res.string.bank_synced_at, formatMoment(lastSyncedAtEpochMs, nowEpochMs))
        }
    }
}

private fun minutesAgoCaption(minutes: Int): UiText = pluralUiText(Res.plurals.sync_caption_minutes_ago, minutes, minutes)

internal val UNSYNCED_TRANSACTION_WRITE_STATUSES = setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)

/** Edits Actual hasn't accepted yet, without the committed, discarded and superseded history. */
internal fun List<OutboxOperationEntity>.unsentWrites(): List<OutboxOperationEntity> =
    filter { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }

/** Transaction conflicts, the only kind the conflict review screen can resolve. */
internal fun List<OutboxOperationEntity>.transactionConflicts(): List<OutboxOperationEntity> =
    filter { it.recordType == TRANSACTION_RECORD && it.status == CONFLICT_STATUS }

internal fun writeStatusLabel(status: String): StringResource =
    when (status) {
        QUEUED_STATUS -> Res.string.budget_waiting_to_sync
        SENDING_STATUS -> Res.string.sync_uncertain_heading_sending
        UNCERTAIN_STATUS -> Res.string.sync_uncertain_heading_unknown
        CONFLICT_STATUS -> Res.string.sync_needs_review
        REJECTED_STATUS -> Res.string.sync_rejected_title
        COMMITTED_STATUS -> Res.string.sync_write_saved
        DISCARDED_STATUS -> Res.string.sync_write_discarded
        else -> Res.string.sync_mutation_summary_change
    }
