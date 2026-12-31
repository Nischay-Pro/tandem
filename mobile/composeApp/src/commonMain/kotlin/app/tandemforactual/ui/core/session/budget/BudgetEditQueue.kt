package app.tandemforactual.ui.core.session.budget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.BUDGET_ORDER_FLUSH_INTERVAL_MS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import kotlinx.coroutines.sync.Mutex

/** Budget edits saved on the device while offline or busy, sent to Actual in order and reconciled afterwards. */
internal class BudgetEditQueue(
    internal val host: SessionHost,
    internal val editsProvider: () -> BudgetEdits,
) {
    internal val edits: BudgetEdits get() = editsProvider()

    internal var budgetReorderQueueState by mutableStateOf(BudgetReorderQueueState())

    var isPersistingBudgetMutation by mutableStateOf(false)
        internal set

    var isCorrectingBudgetMutation by mutableStateOf(false)
        internal set

    var budgetMutationCorrectionMessage by mutableStateOf<UiText?>(null)
        internal set

    internal val budgetReorderQueue: BudgetReorderQueueState
        get() = budgetReorderQueueState

    internal var sendingBudgetMutationOperationId by mutableStateOf<String?>(null)

    /** Reviewed edits being sent again, so a second tap waits for the first. */
    internal var retryingOperationIds by mutableStateOf(emptySet<String>())

    /** Unsure edits whose check found no answer: only these offer Send again, until their page is left. */
    internal var cannotTellOperationIds by mutableStateOf(emptySet<String>())

    /** Edits whose review page is open now, so a check that ends after it was left offers nothing. */
    internal var reviewedOperationIds by mutableStateOf(emptySet<String>())

    internal var budgetReorderRetrySignal by mutableStateOf(0)

    internal var budgetOrderFlushSignal by mutableStateOf(0)

    /** When the oldest unsent reorder draft was queued; drafts are flushed [BUDGET_ORDER_FLUSH_INTERVAL_MS] later. */
    internal var orderDraftsHeldSinceEpochMs: Long? = null

    internal val budgetQueuePersistenceMutex = Mutex()

    /** Held while an edit is sent, and to keep any from being sent. */
    internal val sendMutex = Mutex()

    /** False until the stored queue is read, when its being empty says nothing about what waits. */
    internal var budgetQueueLoaded by mutableStateOf(false)

    internal val budgetQueueRestoreMutex = Mutex()
}
