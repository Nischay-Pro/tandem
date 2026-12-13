package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.maritalStatus(): Flow<MaritalStatus?> =
    observe(MaritalStatusRecord.TYPE).map { list -> list.firstNotNullOfOrNull { MaritalStatusRecord.fromJson(it.second) } }

suspend fun PlanningStore.save(status: MaritalStatus) =
    put(MaritalStatusRecord.ID, MaritalStatusRecord.TYPE, MaritalStatusRecord.toJson(status))

fun PlanningStore.household(): Flow<Household?> =
    observe(Household.TYPE).map { list ->
        list.firstOrNull()?.let {
            Household.fromJson(it.second)
        }
    }

suspend fun PlanningStore.save(household: Household) = put(Household.ID, Household.TYPE, household.toJson())

suspend fun PlanningStore.deleteHousehold() = delete(Household.ID, Household.TYPE)

fun PlanningStore.paySchedule(): Flow<PaySchedule?> =
    observe(PaySchedule.TYPE).map { list ->
        list.firstNotNullOfOrNull {
            PaySchedule.fromJson(it.second)
        }
    }

suspend fun PlanningStore.save(pay: PaySchedule) = put(PaySchedule.ID, PaySchedule.TYPE, pay.toJson())

suspend fun PlanningStore.deletePaySchedule() = delete(PaySchedule.ID, PaySchedule.TYPE)
