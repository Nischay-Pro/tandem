package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.savingsGoals(): Flow<List<SavingsGoal>> =
    observe(SavingsGoal.TYPE).map { list -> list.map { (id, body) -> SavingsGoal.fromJson(id, body) } }

suspend fun PlanningStore.save(goal: SavingsGoal) = put(goal.id, SavingsGoal.TYPE, goal.toJson())

fun PlanningStore.debtTerms(): Flow<List<DebtTerms>> =
    observe(DebtTerms.TYPE).map { list -> list.map { (id, body) -> DebtTerms.fromJson(id, body) } }

suspend fun PlanningStore.save(terms: DebtTerms) = put(terms.id, DebtTerms.TYPE, terms.toJson())

fun PlanningStore.depositTerms(): Flow<List<DepositTerms>> =
    observe(DepositTerms.TYPE).map { list -> list.map { (id, body) -> DepositTerms.fromJson(id, body) } }

suspend fun PlanningStore.save(terms: DepositTerms) = put(terms.id, DepositTerms.TYPE, terms.toJson())

suspend fun PlanningStore.deleteDepositTerms(id: String) = delete(id, DepositTerms.TYPE)
