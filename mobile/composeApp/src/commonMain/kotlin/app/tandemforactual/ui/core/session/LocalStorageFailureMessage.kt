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
): UiText =
    when (val decisive = causeChain(error).firstOrNull { it is BudgetReadOnlyException || it.reportsStorageFull() }) {
        null -> fallback
        is BudgetReadOnlyException -> readOnlyRefusalText(decisive.reason)
        else -> uiText(Res.string.session_storage_full)
    }

private fun Throwable.reportsStorageFull(): Boolean {
    val text = message?.lowercase().orEmpty()
    return storageFullIndicators.any(text::contains)
}

private fun causeChain(error: Throwable): List<Throwable> {
    val chain = mutableListOf<Throwable>()
    var cause: Throwable? = error
    while (cause != null && cause !in chain) {
        chain += cause
        cause = cause.cause
    }
    return chain
}
