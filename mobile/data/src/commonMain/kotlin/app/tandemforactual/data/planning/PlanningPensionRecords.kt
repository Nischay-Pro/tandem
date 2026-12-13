package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.pensionEstimates(): Flow<List<PensionEstimate>> =
    observe(PensionEstimate.TYPE).map { list -> list.mapNotNull { (id, body) -> PensionEstimate.fromJson(id, body) } }

suspend fun PlanningStore.save(estimate: PensionEstimate) = put(estimate.pensionId, PensionEstimate.TYPE, estimate.toJson())

suspend fun PlanningStore.deletePensionEstimate(pensionId: String) = delete(pensionId, PensionEstimate.TYPE)

fun PlanningStore.spouseBenefit(): Flow<SpouseBenefit?> =
    observe(SpouseBenefit.TYPE).map { list -> list.firstNotNullOfOrNull { SpouseBenefit.fromJson(it.second) } }

suspend fun PlanningStore.save(spouse: SpouseBenefit) = put(SpouseBenefit.ID, SpouseBenefit.TYPE, spouse.toJson())

suspend fun PlanningStore.deleteSpouseBenefit() = delete(SpouseBenefit.ID, SpouseBenefit.TYPE)

fun PlanningStore.ukPensionRelief(): Flow<UkReliefSetting?> =
    observe(UkReliefSetting.TYPE).map { list -> list.firstOrNull()?.let { UkReliefSetting.fromJson(it.second) } }

suspend fun PlanningStore.save(relief: UkReliefSetting) = put(UkReliefSetting.ID, UkReliefSetting.TYPE, relief.toJson())
