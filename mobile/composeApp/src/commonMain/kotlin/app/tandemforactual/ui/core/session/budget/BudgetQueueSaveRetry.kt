package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.sync_try_again

/** Saves the queue; when that fails, says so and offers to try again. True once it's saved. */
internal suspend fun BudgetEditQueue.saveBudgetReorderQueueOrOfferRetry(): Boolean =
    recoverExpected({
        persistCurrentBudgetReorderQueue()
        true
    }) { error ->
        offerBudgetReorderQueueSaveRetry(error)
        false
    }

internal fun BudgetEditQueue.offerBudgetReorderQueueSaveRetry(error: Exception) {
    host.feedback.setBudgetActionMessage(
        text = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed)),
        actionLabel = uiText(Res.string.sync_try_again),
        retryAction = { saveBudgetReorderQueueOrOfferRetry().also { saved -> if (saved) host.feedback.clearBudgetActionMessage() } },
    )
}
