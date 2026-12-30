package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.endedByErase
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

/**
 * Runs [save] in the session, so leaving the page that asked can't cancel it. The caller still waits, so what it does
 * next happens only while its page is there; once it isn't, a failure is said in a notice. [save] is handed the budget
 * it was asked for and stays on its database, whatever is opened meanwhile; erasing the device ends it.
 */
internal suspend fun TandemMobileSession.finishing(
    budgetId: String,
    save: suspend (budgetId: String) -> Boolean,
): Boolean = finishing(budgetId, failed = { !it }, save = save)

/**
 * The same for a save that answers with something else. [failed] has no default: a caller that ignores the answer
 * would otherwise have it typed as [Unit] and no failure would be seen.
 */
internal suspend fun <T> TandemMobileSession.finishing(
    budgetId: String,
    failed: (T) -> Boolean,
    save: suspend (budgetId: String) -> T,
): T {
    val context = currentCoroutineContext()
    val page = context.job
    val began = budgetErasures.value
    return sessionScope
        .async(context.minusKey(Job) + planning.pinned(budgetId), CoroutineStart.UNDISPATCHED) {
            val result = expectedResult { endedByErase(began) { save(budgetId) } }
            if (!page.isActive && result.fold(failed) { true }) {
                transactions.showNotice(uiText(Res.string.session_change_save_failed), "", InlineMessageKind.ERROR)
            }
            result.getOrThrow()
        }.await()
}
