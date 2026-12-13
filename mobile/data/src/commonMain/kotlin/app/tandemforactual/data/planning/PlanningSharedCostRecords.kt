package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.reimbursements(): Flow<List<Reimbursement>> =
    observe(Reimbursement.TYPE).map { list -> list.map { (id, body) -> Reimbursement.fromJson(id, body) } }

suspend fun PlanningStore.save(reimbursement: Reimbursement) = put(reimbursement.transactionId, Reimbursement.TYPE, reimbursement.toJson())

suspend fun PlanningStore.deleteReimbursement(transactionId: String) = delete(transactionId, Reimbursement.TYPE)

fun PlanningStore.sharedBills(): Flow<List<SharedBill>> =
    observe(SharedBill.TYPE).map { list -> list.mapNotNull { (id, body) -> SharedBill.fromJson(id, body) } }

suspend fun PlanningStore.save(bill: SharedBill) = put(bill.id, SharedBill.TYPE, bill.toJson())

suspend fun PlanningStore.deleteSharedBill(id: String) = delete(id, SharedBill.TYPE)
