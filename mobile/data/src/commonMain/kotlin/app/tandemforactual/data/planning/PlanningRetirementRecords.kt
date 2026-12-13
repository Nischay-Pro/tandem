package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.retirementProfiles(): Flow<List<RetirementProfile>> =
    observe(RetirementProfile.TYPE).map { list ->
        list.mapNotNull { (id, body) -> runCatching { RetirementProfile.fromJson(id, body) }.getOrNull() }
    }

suspend fun PlanningStore.save(profile: RetirementProfile) = put(profile.planId, RetirementProfile.TYPE, profile.toJson())

suspend fun PlanningStore.deleteRetirementProfile(planId: String) = delete(planId, RetirementProfile.TYPE)

fun PlanningStore.jurisdictionPeriods(): Flow<List<JurisdictionPeriod>> =
    observe(JurisdictionPeriod.TYPE).map { list -> list.mapNotNull { (id, body) -> JurisdictionPeriod.fromJson(id, body) } }

suspend fun PlanningStore.save(period: JurisdictionPeriod) = put(period.id, JurisdictionPeriod.TYPE, period.toJson())

suspend fun PlanningStore.deleteJurisdictionPeriod(id: String) = delete(id, JurisdictionPeriod.TYPE)

fun PlanningStore.retirementOutlook(): Flow<RetirementOutlook?> =
    observe(RetirementOutlook.TYPE).map { list -> list.firstNotNullOfOrNull { RetirementOutlook.fromJson(it.second) } }

suspend fun PlanningStore.save(outlook: RetirementOutlook) = put(RetirementOutlook.ID, RetirementOutlook.TYPE, outlook.toJson())
