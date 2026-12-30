package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Whether this budget's Year in review is turned off. */
object YearReviewSetting {
    const val TYPE = "planning.year_review"
    const val ID = "year_review"
    private const val OFF = "off"

    fun isOff(body: JsonObject?): Boolean = body?.text(OFF) == "true"

    fun toJson(off: Boolean): JsonObject = jsonOf(OFF to JsonPrimitive(off))
}

fun PlanningStore.yearReviewOff(): Flow<Boolean> =
    observe(YearReviewSetting.TYPE).map { list -> list.any { (_, body) -> YearReviewSetting.isOff(body) } }

suspend fun PlanningStore.isYearReviewOff(): Boolean = YearReviewSetting.isOff(find(YearReviewSetting.ID))

suspend fun PlanningStore.setYearReviewOff(off: Boolean) {
    put(YearReviewSetting.ID, YearReviewSetting.TYPE, YearReviewSetting.toJson(off))
}
