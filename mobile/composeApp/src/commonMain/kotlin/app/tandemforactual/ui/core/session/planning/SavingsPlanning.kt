package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.debtTerms
import app.tandemforactual.data.planning.deleteDepositTerms
import app.tandemforactual.data.planning.deleteHolding
import app.tandemforactual.data.planning.depositTerms
import app.tandemforactual.data.planning.holdings
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savingsGoals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

internal interface SavingsPlanning {
    val savingsGoals: List<SavingsGoal>
    val debtTerms: List<DebtTerms>
    val depositTerms: List<DepositTerms>
    val holdings: List<Holding>

    /** True once the goals, debt terms, deposits and holdings of the open budget have all been read. */
    val planningRead: Boolean

    suspend fun saveSavingsGoal(
        budgetId: String,
        goal: SavingsGoal,
    )

    suspend fun deleteSavingsGoal(
        budgetId: String,
        goalId: String,
    )

    suspend fun saveDepositTerms(
        budgetId: String,
        terms: DepositTerms,
    ): Boolean

    suspend fun deleteDepositTerms(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun saveHolding(
        budgetId: String,
        holding: Holding,
    ): Boolean

    suspend fun deleteHolding(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun saveDebtTerms(
        budgetId: String,
        terms: DebtTerms,
    )
}

internal class SavingsPlanningState(
    private val stores: PlanningStoreAccess,
) : SavingsPlanning {
    override var savingsGoals by mutableStateOf<List<SavingsGoal>>(emptyList())
        private set
    override var debtTerms by mutableStateOf<List<DebtTerms>>(emptyList())
        private set
    override var depositTerms by mutableStateOf<List<DepositTerms>>(emptyList())
        private set
    override var holdings by mutableStateOf<List<Holding>>(emptyList())
        private set
    private var firstReads by mutableIntStateOf(0)
    override val planningRead: Boolean get() = firstReads >= PLANNING_LISTS

    override suspend fun saveSavingsGoal(
        budgetId: String,
        goal: SavingsGoal,
    ) {
        stores.writableStore(budgetId)?.save(goal)
    }

    override suspend fun deleteSavingsGoal(
        budgetId: String,
        goalId: String,
    ) {
        stores.writableStore(budgetId)?.delete(goalId, SavingsGoal.TYPE)
    }

    override suspend fun saveDepositTerms(
        budgetId: String,
        terms: DepositTerms,
    ): Boolean = stores.writableStore(budgetId)?.save(terms) != null

    override suspend fun deleteDepositTerms(
        budgetId: String,
        id: String,
    ): Boolean = stores.writableStore(budgetId)?.deleteDepositTerms(id) != null

    override suspend fun saveHolding(
        budgetId: String,
        holding: Holding,
    ): Boolean = stores.writableStore(budgetId)?.save(holding) != null

    override suspend fun deleteHolding(
        budgetId: String,
        id: String,
    ): Boolean = stores.writableStore(budgetId)?.deleteHolding(id) != null

    override suspend fun saveDebtTerms(
        budgetId: String,
        terms: DebtTerms,
    ) {
        stores.writableStore(budgetId)?.save(terms)
    }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        firstReads = 0
        scope.launch { store.savingsGoals().collectFirstRead { savingsGoals = it } }
        scope.launch { store.debtTerms().collectFirstRead { debtTerms = it } }
        scope.launch { store.depositTerms().collectFirstRead { depositTerms = it } }
        scope.launch { store.holdings().collectFirstRead { holdings = it } }
    }

    private suspend fun <T> Flow<T>.collectFirstRead(set: (T) -> Unit) {
        var first = true
        collect {
            set(it)
            if (first) firstReads += 1
            first = false
        }
    }

    private companion object {
        const val PLANNING_LISTS = 4
    }
}
