package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_pending
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import org.jetbrains.compose.resources.StringResource

/** Whether this edit waits for the person to choose between it and a newer change from another device. */
internal fun OutboxOperationEntity.waitsForNewerChoice(): Boolean = status == REJECTED_STATUS && lastErrorCode == CHANGED_ON_ANOTHER_DEVICE

/** The status to show and count this edit under: one waiting for a choice needs review, and was never rejected by Actual. */
internal val OutboxOperationEntity.shownStatus: String get() = if (waitsForNewerChoice()) CONFLICT_STATUS else status

internal fun budgetMutationStatusLabel(operation: OutboxOperationEntity): StringResource = budgetMutationStatusLabel(operation.shownStatus)

internal fun budgetMutationStatusLabel(status: String): StringResource =
    when (status) {
        CONFLICT_STATUS -> Res.string.sync_needs_review
        UNCERTAIN_STATUS -> Res.string.sync_uncertain_heading_unknown
        REJECTED_STATUS -> Res.string.sync_rejected_title
        QUEUED_STATUS -> Res.string.sync_uncertain_heading_queued
        SENDING_STATUS -> Res.string.sync_uncertain_heading_sending
        else -> Res.string.sync_mutation_pending
    }
