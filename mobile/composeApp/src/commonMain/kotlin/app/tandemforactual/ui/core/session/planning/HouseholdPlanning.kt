package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.deleteHousehold
import app.tandemforactual.data.planning.deletePaySchedule
import app.tandemforactual.data.planning.deleteReimbursement
import app.tandemforactual.data.planning.deleteSharedBill
import app.tandemforactual.data.planning.household
import app.tandemforactual.data.planning.paySchedule
import app.tandemforactual.data.planning.reimbursements
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.sharedBills
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Money shared with others and when pay arrives: shared bills, reimbursements, the household and the pay schedule. */
internal interface HouseholdPlanning {
    var reimbursements: List<Reimbursement>
    var sharedBills: List<SharedBill>

    /** When pay arrives, for the paycheck planner. */
    val paySchedule: PaySchedule?

    /** Who owns which accounts and which costs are shared, when the household has been set up. */
    val household: Household?

    suspend fun saveHousehold(
        budgetId: String,
        household: Household?,
    ): Boolean

    suspend fun saveSharedBill(
        budgetId: String,
        bill: SharedBill,
    ): Boolean

    suspend fun deleteSharedBill(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun saveReimbursement(
        budgetId: String,
        reimbursement: Reimbursement,
    ): Boolean

    suspend fun deleteReimbursement(
        budgetId: String,
        transactionId: String,
    )

    suspend fun savePaySchedule(
        budgetId: String,
        pay: PaySchedule,
    ): Boolean

    suspend fun deletePaySchedule(budgetId: String): Boolean
}

internal class HouseholdPlanningState(
    private val stores: PlanningStoreAccess,
) : HouseholdPlanning {
    override var reimbursements by mutableStateOf<List<Reimbursement>>(emptyList())
    override var sharedBills by mutableStateOf<List<SharedBill>>(emptyList())
    override var paySchedule by mutableStateOf<PaySchedule?>(null)
        private set
    override var household by mutableStateOf<Household?>(null)
        private set

    override suspend fun saveHousehold(
        budgetId: String,
        household: Household?,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        if (household == null) store.deleteHousehold() else store.save(household)
        return true
    }

    override suspend fun saveSharedBill(
        budgetId: String,
        bill: SharedBill,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(bill)
        return true
    }

    override suspend fun deleteSharedBill(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.deleteSharedBill(id)
        return true
    }

    override suspend fun saveReimbursement(
        budgetId: String,
        reimbursement: Reimbursement,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(reimbursement)
        return true
    }

    override suspend fun deleteReimbursement(
        budgetId: String,
        transactionId: String,
    ) {
        stores.writableStore(budgetId)?.deleteReimbursement(transactionId)
    }

    override suspend fun savePaySchedule(
        budgetId: String,
        pay: PaySchedule,
    ): Boolean = stores.writableStore(budgetId)?.save(pay) != null

    override suspend fun deletePaySchedule(budgetId: String): Boolean = stores.writableStore(budgetId)?.deletePaySchedule() != null

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        scope.launch { store.reimbursements().collect { reimbursements = it } }
        scope.launch { store.sharedBills().collect { sharedBills = it } }
        scope.launch { store.paySchedule().collect { paySchedule = it } }
        scope.launch { store.household().collect { household = it } }
    }
}
