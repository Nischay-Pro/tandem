package app.tandemforactual.api.client

import app.tandemforactual.data.actual.appliedOperations
import app.tandemforactual.data.actual.editPosition
import app.tandemforactual.data.actual.loggedAfter

/** What the device's copy of a budget says about one edit, from the outcome it saved for it. */
enum class CopyEdit {
    NOT_SAVED,

    /** Saved, so the copy's next sync sends it, though no sync has confirmed that Actual has it. */
    UNSENT,

    /** Saved, and Actual has it. */
    CONFIRMED,

    /** Not saved, but the copy was downloaded after the edit was sent, so the copy before may have had it. */
    UNKNOWN,
}

internal suspend fun ActualDirectBudget.copyEdit(
    operationId: String,
    sentAt: Long,
): CopyEdit =
    locked {
        when {
            operationId in db.appliedOperations(listOf(operationId)) -> {
                if (confirms(operationId)) CopyEdit.CONFIRMED else CopyEdit.UNSENT
            }

            db.downloadedAt() >= sentAt -> {
                CopyEdit.UNKNOWN
            }

            else -> {
                CopyEdit.NOT_SAVED
            }
        }
    }

/** Without a saved position, only a copy with nothing left to send confirms an edit. */
private fun ActualDirectBudget.confirms(operationId: String): Boolean {
    val through = db.confirmedThrough() ?: return false
    val logged = db.editPosition(operationId) ?: return db.loggedAfter(through, deviceNode) == 0
    return logged <= through
}
