package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.hiddenPurchases
import app.tandemforactual.data.planning.hidePurchase
import app.tandemforactual.data.planning.setYearReviewOff
import app.tandemforactual.data.planning.showPurchases
import app.tandemforactual.data.planning.yearReviewOff
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Whether what is chosen about the review can be saved here. */
internal fun yearReviewCanChange(state: AppState): Boolean = !state.readOnlyMode && !isDemoBudgetId(state.selectedBudgetId)

/** What was chosen about each budget's Year in review. The changes return false when they couldn't be saved. */
internal interface YearReviewPlanning {
    /** Whether what was chosen for this budget has been read. */
    fun yearReviewLoaded(budgetId: String): Boolean

    fun yearReviewOff(budgetId: String): Boolean

    /** The ids of the purchases the review doesn't name. */
    fun hiddenPurchases(budgetId: String): Set<String>

    suspend fun setYearReviewOff(
        budgetId: String,
        off: Boolean,
    ): Boolean

    suspend fun hidePurchase(
        budgetId: String,
        transactionId: String,
    ): Boolean

    suspend fun showPurchases(
        budgetId: String,
        transactionIds: Set<String>,
    ): Boolean
}

internal class YearReviewPlanningState(
    private val stores: PlanningStoreAccess,
) : YearReviewPlanning {
    private var choices by mutableStateOf<Choices?>(null)

    override fun yearReviewLoaded(budgetId: String): Boolean = choices(budgetId) != null

    override fun yearReviewOff(budgetId: String): Boolean = choices(budgetId)?.off == true

    override fun hiddenPurchases(budgetId: String): Set<String> = choices(budgetId)?.hidden.orEmpty()

    override suspend fun setYearReviewOff(
        budgetId: String,
        off: Boolean,
    ): Boolean = write(budgetId) { setYearReviewOff(off) }

    override suspend fun hidePurchase(
        budgetId: String,
        transactionId: String,
    ): Boolean = write(budgetId) { hidePurchase(transactionId) }

    override suspend fun showPurchases(
        budgetId: String,
        transactionIds: Set<String>,
    ): Boolean = write(budgetId) { showPurchases(transactionIds) }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
        budgetId: String,
    ) {
        scope.launch {
            combine(store.yearReviewOff(), store.hiddenPurchases()) { off, hidden -> Choices(budgetId, off, hidden) }
                .collect { choices = it }
        }
    }

    private fun choices(budgetId: String): Choices? = choices?.takeIf { it.budgetId == budgetId }

    private suspend fun write(
        budgetId: String,
        change: suspend PlanningStore.() -> Unit,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        return expectedResult { store.change() }.isSuccess
    }

    private class Choices(
        val budgetId: String,
        val off: Boolean,
        val hidden: Set<String>,
    )
}
