package app.tandemforactual.ui.core.session.conflicts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.UiText

/** What the last check, retry or discard of an uncertain write found, and the problem it ran into. */
internal class UncertainWriteCheck {
    var operation by mutableStateOf<OutboxOperationEntity?>(null)
    var operationId by mutableStateOf<String?>(null)
    var error by mutableStateOf<UiText?>(null)
        private set
    var errorOperationId by mutableStateOf<String?>(null)
        private set

    fun fail(
        operationId: String,
        message: UiText,
    ) {
        error = message
        errorOperationId = operationId
    }

    fun clear() {
        operation = null
        operationId = null
        error = null
        errorOperationId = null
    }
}
