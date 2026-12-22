package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.isTandemId
import kotlinx.coroutines.flow.first

/**
 * Moves reimbursements and payments marked as not a share from ids an earlier version of Tandem made to their
 * transactions' own, as [actualIds] gives them; one it doesn't know stays as it is. A reimbursement already saved under
 * the new id is kept over the old one. Returns whether anything moved.
 */
suspend fun PlanningStore.adoptTransactionIds(actualIds: suspend (Set<String>) -> Map<String, String>): Boolean {
    val owed = reimbursements().first()
    val bills = sharedBills().first()
    val saved = owed.mapTo(mutableSetOf()) { it.transactionId }
    val waiting = (saved + bills.flatMap { it.notShares }).filterTo(mutableSetOf(), ::isTandemId)
    if (waiting.isEmpty()) return false
    val ids = actualIds(waiting)
    for (item in owed.filter { it.transactionId in ids }) {
        val id = ids.getValue(item.transactionId)
        if (id !in saved) save(item.copy(transactionId = id))
        deleteReimbursement(item.transactionId)
    }
    for (bill in bills.filter { bill -> bill.notShares.any(ids::containsKey) }) {
        save(bill.copy(notShares = bill.notShares.map { ids[it] ?: it }.distinct()))
    }
    return ids.isNotEmpty()
}
