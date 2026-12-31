package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.endedByErase
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.jetbrains.compose.resources.StringResource

/** The device's storage as it was when a save was asked for. */
private class AskedStorage(
    val repository: LocalBudgetRepository?,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<AskedStorage>
}

/**
 * Whether opening or locking an encrypted budget swapped the device's storage since the running save was asked for.
 * What it would write now would land in another budget's database.
 */
internal suspend fun SessionHost.storageSwappedSinceAsked(): Boolean =
    currentCoroutineContext()[AskedStorage]?.let { it.repository !== repository } == true

/**
 * Runs [save] in the session, so leaving the page that asked can't cancel it. The caller still waits, so what it does
 * next happens only while its page is there; once it isn't, a failure is said in a notice. [save] is handed the budget
 * it was asked for and stays on its database, whatever is opened meanwhile; erasing the device ends it.
 */
internal suspend fun TandemMobileSession.finishing(
    budgetId: String,
    notice: () -> UiText = { uiText(Res.string.session_change_save_failed) },
    save: suspend (budgetId: String) -> Boolean,
): Boolean = finishing(budgetId, failed = { !it }, notice = notice, save = save)

/**
 * The same for a save that answers with something else. [failed] has no default: a caller that ignores the answer
 * would otherwise have it typed as [Unit] and no failure would be seen.
 */
internal suspend fun <T> TandemMobileSession.finishing(
    budgetId: String,
    failed: (T) -> Boolean,
    notice: () -> UiText = { uiText(Res.string.session_change_save_failed) },
    save: suspend (budgetId: String) -> T,
): T {
    val context = currentCoroutineContext()
    val page = context.job
    val began = budgetErasures.value
    val asked = context.minusKey(Job) + planning.pinned(budgetId) + AskedStorage(repository)
    return sessionScope
        .async(asked, CoroutineStart.UNDISPATCHED) {
            val result = expectedResult { endedByErase(began) { save(budgetId) } }
            if (!page.isActive && result.fold(failed) { true }) {
                transactions.showNotice(notice(), "", InlineMessageKind.ERROR)
            }
            result.getOrThrow()
        }.await()
}

/** Why a transaction wasn't confirmed: one already stored but unanswered must not be called lost. */
internal fun TandemMobileSession.transactionSaveFailure(): UiText = transactionWriteMessage ?: uiText(Res.string.session_change_save_failed)

/**
 * [finishing] for a change sent to Actual straight away, whose failure is said as [failure]. One that Actual took,
 * though the sync after it failed, isn't called failed.
 */
internal suspend fun TandemMobileSession.finishingEdit(
    budgetId: String,
    failure: StringResource,
    save: suspend (budgetId: String) -> Boolean,
): Boolean =
    finishing(
        budgetId,
        failed = { !it && !feedback.budgetActionWasAppliedButRefreshFailed },
        notice = { uiText(failure) },
        save = save,
    )
