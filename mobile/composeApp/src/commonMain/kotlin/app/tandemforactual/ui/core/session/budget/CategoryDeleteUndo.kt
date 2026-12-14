package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.cancelQueuedBudgetMutation
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.resolveCategoryId
import app.tandemforactual.ui.core.session.withdraw
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlinx.coroutines.sync.withLock

/**
 * Takes back a category's delete: one still waiting on this device is dropped, and one already sent is followed by a
 * restore that keeps the category hidden until it brings it back exactly.
 */
internal suspend fun BudgetEditQueue.undoBudgetCategoryDelete(
    budgetId: String,
    categoryId: String,
    encryptionPassword: String?,
): Boolean {
    if (!restoreBudgetReorderQueue()) return false
    val repository = host.repository
    val dropped =
        repository != null &&
            budgetQueuePersistenceMutex.withLock {
                val itemId = budgetReorderQueueState.resolveCategoryId(budgetId, categoryId)
                val waiting =
                    budgetReorderQueueState.moves.lastOrNull {
                        it.budgetId == budgetId && it.itemId == itemId && it.kind == BudgetReorderKind.DELETE_CATEGORY
                    } ?: return@withLock false
                if (!recoverExpected({ repository.cancelQueuedBudgetMutation(waiting.operationId) }) { false }) return@withLock false
                budgetReorderQueueState = budgetReorderQueueState.withdraw(waiting)
                recoverExpected({ persistBudgetReorderQueueNow(budgetReorderQueueState) }) { error ->
                    host.feedback.setBudgetActionMessage(
                        text = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed)),
                        actionLabel = uiText(Res.string.sync_try_again),
                        retryAction = {
                            persistCurrentBudgetReorderQueue()
                            true
                        },
                    )
                }
                true
            }
    return dropped || enqueueBudgetCategoryRestore(budgetId, categoryId, encryptionPassword)
}
