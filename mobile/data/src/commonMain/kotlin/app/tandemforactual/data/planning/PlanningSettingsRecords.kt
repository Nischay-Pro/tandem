package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The settings record, with checkup findings marked as fine on any device added to its own list. */
fun PlanningStore.settings(): Flow<PlanningSettings> =
    combine(observe(PlanningSettings.TYPE), observe(IgnoredCheck.TYPE)) { settings, checks ->
        val saved = settings.firstOrNull()?.let { PlanningSettings.fromJson(it.second) } ?: PlanningSettings()
        saved.copy(ignoredChecks = (saved.ignoredChecks + checks.mapNotNull { IgnoredCheck.fromJson(it.second) }).distinct())
    }

suspend fun PlanningStore.ignoreChecks(keys: List<String>) =
    keys.distinct().forEach {
        put(IgnoredCheck.id(it), IgnoredCheck.TYPE, IgnoredCheck.toJson(it))
    }

suspend fun PlanningStore.save(settings: PlanningSettings) = put(PlanningSettings.ID, PlanningSettings.TYPE, settings.toJson())

fun PlanningStore.deviceNames(): Flow<List<DeviceName>> =
    observe(DeviceName.TYPE).map { list -> list.map { (_, body) -> DeviceName.fromJson(body) } }

suspend fun PlanningStore.save(name: DeviceName) = put(name.id, DeviceName.TYPE, name.toJson())

fun PlanningStore.targetSnoozes(): Flow<List<TargetSnooze>> =
    observe(TargetSnooze.TYPE).map { list -> list.mapNotNull { (_, body) -> TargetSnooze.fromJson(body) } }

suspend fun PlanningStore.save(snooze: TargetSnooze) = put(snooze.id, TargetSnooze.TYPE, snooze.toJson())

suspend fun PlanningStore.deleteTargetSnooze(categoryId: String) = delete(TargetSnooze.id(categoryId), TargetSnooze.TYPE)
