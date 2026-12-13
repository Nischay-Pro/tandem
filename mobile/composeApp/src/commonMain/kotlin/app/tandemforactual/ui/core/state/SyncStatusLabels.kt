@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.ClockUnits.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.format.ClockUnits.MILLIS_PER_MINUTE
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
    val conflictCount = pendingWriteStatuses.count { it == "conflict" }
    val uncertainCount = pendingWriteStatuses.count { it == "uncertain" }
    val rejectedCount = pendingWriteStatuses.count { it == "rejected" }
    val reviewCount = conflictCount + uncertainCount + rejectedCount
    if (reviewCount == 0) {
        return when (status) {
            MainCloudStatus.OFF -> uiText(Res.string.sync_cloud_off)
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
    SYNCED,
    SYNCING,
    WAITING,
    ERROR,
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
    val hasWriteNeedingReview = pendingWriteStatuses.any { it in setOf("conflict", "uncertain", "rejected") }
    if (hasWriteNeedingReview) return MainCloudStatus.ERROR
    if (isSyncing || persistedSyncStatus == "SYNCING") return MainCloudStatus.SYNCING
    if (budgetChangesWaitingForConnection) return MainCloudStatus.ERROR
    if (!syncEnabled) return if (hasPendingBudgetChanges) MainCloudStatus.ERROR else MainCloudStatus.OFF

    if (hasSyncError || persistedSyncStatus in setOf("FAILED", "NEEDS_FULL_SYNC")) {
        return MainCloudStatus.ERROR
    }
    if (pendingWriteStatuses.any { it in setOf("queued", "sending") } || hasPendingBudgetChanges) return MainCloudStatus.WAITING
    return if (hasSuccessfulSync) MainCloudStatus.SYNCED else MainCloudStatus.ERROR
}

/** What happened to [subject] in one edit sent from this device, such as “Added Market”. */
internal fun deviceWriteActionLabel(
    action: String,
    subject: Any,
): UiText =
    when (action) {
        "CREATE" -> uiText(Res.string.sync_history_added, subject)
        "DELETE" -> uiText(Res.string.sync_history_deleted, subject)
        else -> uiText(Res.string.sync_history_edited, subject)
    }

internal fun deviceWriteStatusLabel(
    status: String,
    lastErrorCode: String?,
): UiText =
    when (status) {
        "committed" -> uiText(Res.string.sync_write_sent)
        "queued" -> uiText(Res.string.transaction_sync_waiting)
        "sending" -> uiText(Res.string.sync_write_sending)
        "discarded" -> uiText(if (lastErrorCode == "discarded-by-user") Res.string.sync_write_undone else Res.string.sync_write_discarded)
        "superseded" -> uiText(Res.string.sync_write_superseded)
        "rejected" -> uiText(Res.string.sync_rejected_title)
        "conflict" -> uiText(Res.string.sync_needs_review)
        "uncertain" -> uiText(Res.string.transaction_sync_unconfirmed)
        else -> uiText(Res.string.sync_write_status_unknown)
    }

/** Short status shown under the budget name, so sync state reads at a glance without opening Sync Center. */
internal fun headerSyncCaption(
    status: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    lastSyncedAtEpochMs: Long?,
    nowEpochMs: Long,
    formatMoment: (Long, Long) -> String = ::formatMomentAtEpochMilliseconds,
): UiText? {
    val needsReview = pendingWriteStatuses.count { it in setOf("conflict", "uncertain", "rejected") }
    val waiting = pendingWriteStatuses.count { it in setOf("queued", "sending") }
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

internal val UNSYNCED_TRANSACTION_WRITE_STATUSES = setOf("queued", "sending", "uncertain", "conflict", "rejected")

/** Edits Actual hasn't accepted yet, without the committed, discarded and superseded history. */
internal fun List<OutboxOperationEntity>.unsentWrites(): List<OutboxOperationEntity> =
    filter { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }

/** Transaction conflicts, the only kind the conflict review screen can resolve. */
internal fun List<OutboxOperationEntity>.transactionConflicts(): List<OutboxOperationEntity> =
    filter { it.recordType == "transaction" && it.status == "conflict" }

internal fun writeStatusLabel(status: String): StringResource =
    when (status) {
        "queued" -> Res.string.budget_waiting_to_sync
        "sending" -> Res.string.sync_uncertain_heading_sending
        "uncertain" -> Res.string.sync_uncertain_heading_unknown
        "conflict" -> Res.string.sync_needs_review
        "rejected" -> Res.string.sync_rejected_title
        "committed" -> Res.string.sync_write_saved
        "discarded" -> Res.string.sync_write_discarded
        else -> Res.string.sync_mutation_summary_change
    }

private const val CURRENCY_CODE_LENGTH = 3
