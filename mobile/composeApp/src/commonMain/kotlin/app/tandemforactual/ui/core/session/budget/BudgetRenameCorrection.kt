package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.MAX_NAME_LENGTH
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BUDGET_QUEUE_RESTORE_ERROR
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.replaceRejectedOperation
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_category_name_invalid
import app.tandemforactual.ui.generated.resources.session_correction_busy
import app.tandemforactual.ui.generated.resources.session_correction_gone
import app.tandemforactual.ui.generated.resources.session_correction_same_name
import app.tandemforactual.ui.generated.resources.session_correction_save_failed
import app.tandemforactual.ui.generated.resources.session_correction_unreadable
import app.tandemforactual.ui.generated.resources.session_read_only_mode_short
import app.tandemforactual.ui.generated.resources.session_unlock_encrypted_first
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.withLock

internal suspend fun BudgetEditQueue.correctRejectedCategoryRename(
    budgetId: String,
    operationId: String,
    correctedName: String,
    encryptionPassword: String?,
): Boolean {
    budgetMutationCorrectionMessage = null
    val correction =
        when (val target = correctionTarget(budgetId, operationId)) {
            is Refused -> target
            is RenameTarget.Found -> target.renamedTo(correctedName, encryptionPassword)
        }
    return when (correction) {
        is Refused -> {
            budgetMutationCorrectionMessage = correction.message
            false
        }

        is RenameCorrection.Ready -> {
            saveCorrectedRename(correction.localRepository, budgetId, operationId, correction.replacement)
        }
    }
}

private sealed interface RenameTarget {
    class Found(
        val localRepository: LocalBudgetRepository,
        val request: QueuedBudgetReorder,
    ) : RenameTarget
}

private sealed interface RenameCorrection {
    class Ready(
        val localRepository: LocalBudgetRepository,
        val replacement: QueuedBudgetReorder,
    ) : RenameCorrection
}

private class Refused(
    val message: UiText,
) : RenameTarget,
    RenameCorrection

private suspend fun BudgetEditQueue.correctionTarget(
    budgetId: String,
    operationId: String,
): RenameTarget {
    val localRepository = host.repository
    return when {
        host.refuseWriteInReadOnlyMode() -> Refused(host.transactionWriteMessage ?: uiText(Res.string.session_read_only_mode_short))
        isPersistingBudgetMutation || isCorrectingBudgetMutation -> Refused(uiText(Res.string.session_correction_busy))
        localRepository == null -> Refused(uiText(Res.string.session_budget_data_unavailable))
        !restoreBudgetReorderQueue() -> Refused(BUDGET_QUEUE_RESTORE_ERROR)
        else -> rejectedRename(localRepository, budgetId, operationId)
    }
}

private suspend fun rejectedRename(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    operationId: String,
): RenameTarget {
    val operation =
        localRepository.findWrite(operationId)?.takeIf {
            it.budgetId == budgetId && it.status == REJECTED_STATUS && it.action == BudgetReorderKind.RENAME_CATEGORY.name
        }
    val request =
        operation?.let { rejected ->
            decodeBudgetReorderQueue(rejected.patchJson).moves.singleOrNull()?.takeIf {
                it.kind == BudgetReorderKind.RENAME_CATEGORY && it.itemId == rejected.recordId
            }
        }
    return when {
        operation == null -> Refused(uiText(Res.string.session_correction_gone))
        request == null -> Refused(uiText(Res.string.session_correction_unreadable))
        else -> RenameTarget.Found(localRepository, request)
    }
}

private fun RenameTarget.Found.renamedTo(
    correctedName: String,
    encryptionPassword: String?,
): RenameCorrection {
    val cleanName = correctedName.trim()
    val password = encryptionPassword?.takeIf(String::isNotBlank) ?: request.encryptionPassword
    return when {
        cleanName.isBlank() || cleanName.length > MAX_NAME_LENGTH -> {
            Refused(uiText(Res.string.session_category_name_invalid))
        }

        cleanName == request.name -> {
            Refused(uiText(Res.string.session_correction_same_name))
        }

        request.requiresEncryptionPassword && password.isNullOrBlank() -> {
            Refused(uiText(Res.string.session_unlock_encrypted_first))
        }

        else -> {
            RenameCorrection.Ready(
                localRepository,
                request.copy(
                    name = cleanName,
                    operationId = Uuid.random().toString(),
                    encryptionPassword = password,
                    refreshBeforeSend = true,
                ),
            )
        }
    }
}

private suspend fun BudgetEditQueue.saveCorrectedRename(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    operationId: String,
    replacement: QueuedBudgetReorder,
): Boolean {
    isCorrectingBudgetMutation = true
    isPersistingBudgetMutation = true
    return try {
        recoverExpected({
            val saved =
                budgetQueuePersistenceMutex.withLock {
                    val next = budgetReorderQueueState.replaceRejectedOperation(operationId, replacement, sendingBudgetMutationOperationId)
                    host.repository === localRepository && persistBudgetReorderQueueNow(next, setOf(operationId))
                }
            if (saved) {
                runCatching { host.refreshPendingWrites(localRepository, budgetId) }
                retryQueuedBudgetReorders()
            } else {
                budgetMutationCorrectionMessage = uiText(Res.string.session_correction_save_failed)
            }
            saved
        }) { error ->
            budgetMutationCorrectionMessage =
                localStorageFailureMessage(
                    error,
                    uiText(Res.string.session_correction_save_failed),
                )
            false
        }
    } finally {
        isPersistingBudgetMutation = false
        isCorrectingBudgetMutation = false
    }
}

internal fun BudgetEditQueue.clearBudgetMutationCorrectionMessage() {
    budgetMutationCorrectionMessage = null
}
