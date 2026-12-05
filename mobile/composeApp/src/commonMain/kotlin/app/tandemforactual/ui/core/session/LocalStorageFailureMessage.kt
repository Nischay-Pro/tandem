package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_storage_full

private val storageFullIndicators =
    listOf(
        "sqlite_full",
        "database or disk is full",
        "disk is full",
        "no space left on device",
    )

internal fun localStorageFailureMessage(
    error: Throwable,
    fallback: UiText,
): UiText {
    val visited = mutableSetOf<Throwable>()
    var cause: Throwable? = error
    while (cause != null && visited.add(cause)) {
        if (cause is BudgetReadOnlyException) return readOnlyRefusalText(cause.reason)
        val message = cause.message?.lowercase().orEmpty()
        if (storageFullIndicators.any(message::contains)) {
            return uiText(Res.string.session_storage_full)
        }
        cause = cause.cause
    }
    return fallback
}
