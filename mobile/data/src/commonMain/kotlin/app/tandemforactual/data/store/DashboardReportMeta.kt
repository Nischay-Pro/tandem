package app.tandemforactual.data.store

import app.tandemforactual.data.flow.reportTimeFrame
import app.tandemforactual.data.formula.field
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** How finely an Age of Money card's line steps, by the `granularity` Actual saves. */
enum class AgeOfMoneyGranularity(
    internal val key: String,
) {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
}

/** A calendar or Age of Money card's settings as Actual saves them. [granularity] only matters for Age of Money. */
data class DashboardReportMeta(
    val timeFrame: JsonObject,
    val conditions: JsonArray,
    val conditionsOp: String?,
    val granularity: AgeOfMoneyGranularity,
)

internal fun dashboardReportMeta(meta: JsonObject?): DashboardReportMeta {
    val saved = meta ?: JsonObject(emptyMap())
    val granularity = saved.field("granularity")
    return DashboardReportMeta(
        timeFrame = reportTimeFrame(saved["timeFrame"] as? JsonObject),
        conditions = unnamed(saved["conditions"]),
        conditionsOp = saved.field("conditionsOp"),
        granularity = AgeOfMoneyGranularity.entries.firstOrNull { it.key == granularity } ?: AgeOfMoneyGranularity.MONTHLY,
    )
}
