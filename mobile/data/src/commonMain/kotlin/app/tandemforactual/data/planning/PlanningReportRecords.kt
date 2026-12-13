package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.customReports(): Flow<List<CustomReport>> =
    observe(CustomReport.TYPE).map { list ->
        list.map { (id, body) -> CustomReport.fromJson(id, body) }.sortedBy { it.name.lowercase() }
    }

suspend fun PlanningStore.save(report: CustomReport) = put(report.id, CustomReport.TYPE, report.toJson())

suspend fun PlanningStore.deleteCustomReport(id: String) = delete(id, CustomReport.TYPE)

fun PlanningStore.savedSearches(): Flow<List<SavedSearch>> =
    observe(SavedSearch.TYPE).map { list -> list.map { (id, body) -> SavedSearch.fromJson(id, body) }.sortedBy { it.name.lowercase() } }

suspend fun PlanningStore.save(search: SavedSearch) = put(search.id, SavedSearch.TYPE, search.toJson())

suspend fun PlanningStore.deleteSavedSearch(id: String) = delete(id, SavedSearch.TYPE)
