package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.setYearReviewOff
import app.tandemforactual.data.planning.yearReviewOff
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Whether what is chosen about the review can be saved here. */
internal fun yearReviewCanChange(state: AppState): Boolean = !state.readOnlyMode && !isDemoBudgetId(state.selectedBudgetId)

/** What was chosen about each budget's Year in review. The change returns false when it couldn't be saved. */
internal interface YearReviewPlanning {
    /** Whether what was chosen for this budget has been read. */
    fun yearReviewLoaded(budgetId: String): Boolean

    fun yearReviewOff(budgetId: String): Boolean

    suspend fun setYearReviewOff(
        budgetId: String,
        off: Boolean,
    ): Boolean
}

internal class YearReviewPlanningState(
    private val stores: PlanningStoreAccess,
) : YearReviewPlanning {
    private var choices by mutableStateOf<Choices?>(null)

    override fun yearReviewLoaded(budgetId: String): Boolean = choices(budgetId) != null

    override fun yearReviewOff(budgetId: String): Boolean = choices(budgetId)?.off == true

    override suspend fun setYearReviewOff(
        budgetId: String,
        off: Boolean,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        return expectedResult { store.setYearReviewOff(off) }.isSuccess
    }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
        budgetId: String,
    ) {
        scope.launch { store.yearReviewOff().collect { off -> choices = Choices(budgetId, off) } }
    }

    private fun choices(budgetId: String): Choices? = choices?.takeIf { it.budgetId == budgetId }

    private class Choices(
        val budgetId: String,
        val off: Boolean,
    )
}
