package app.tandemforactual.data.flow

import app.tandemforactual.data.formula.field
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/** A Sankey card's settings as Actual saves them in the card, with Actual's defaults for anything missing or unreadable. */
data class SankeyCardMeta(
    val mode: SankeyMode,
    val topN: Int,
    /** From Actual 27.1, the share of its column, in percent, below which a node can be grouped into Other. */
    val groupBelow: Double,
    val sort: FlowSort,
    val showPercentages: Boolean,
    val groupAccounts: Boolean,
    val showTransfers: Boolean,
    val layerFrom: FlowLayer,
    val layerTo: FlowLayer,
    val timeFrame: JsonObject,
    val conditions: JsonArray,
    val conditionsOp: String?,
)

internal fun sankeyCardMeta(meta: JsonObject?): SankeyCardMeta {
    val saved = meta ?: JsonObject(emptyMap())
    val mode = if (saved.field("mode") == "budgeted") SankeyMode.BUDGETED else SankeyMode.SPENT
    val available = FlowLayer.entries - if (mode == SankeyMode.BUDGETED) FlowLayer.PAYEE else FlowLayer.BUDGET
    val from = FlowLayer.entries.firstOrNull { it.key == saved.field("layerFrom") }
    val to = FlowLayer.entries.firstOrNull { it.key == saved.field("layerTo") }
    val chosen = if (from != null && to != null) from to to else null
    val layers =
        chosen?.takeIf { (first, last) -> first in available && last in available && first < last }
            ?: (available.first() to FlowLayer.CATEGORY)
    val topN = saved.number("topNcategories")?.takeIf { it >= 1.0 }
    return SankeyCardMeta(
        mode = mode,
        topN = topN?.coerceAtMost(MAX_TOP_N.toDouble())?.toInt() ?: DEFAULT_TOP_N,
        groupBelow = groupBelow(saved),
        sort =
            when (saved.field("categorySort")) {
                "global" -> FlowSort.GLOBAL
                "budget-order" -> FlowSort.BUDGET_ORDER
                else -> FlowSort.PER_GROUP
            },
        showPercentages = saved.bool("showPercentages"),
        groupAccounts = saved.bool("groupAccounts"),
        showTransfers = saved.bool("showTransfers"),
        layerFrom = layers.first,
        layerTo = layers.second,
        timeFrame = reportTimeFrame(saved["timeFrame"] as? JsonObject),
        conditions =
            JsonArray(
                (saved["conditions"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.field("customName").isNullOrEmpty() },
            ),
        conditionsOp = saved.field("conditionsOp"),
    )
}

/** Actual 27.1 reads the old "Show up to: All" as no grouping, and any other limit as its own default. */
private fun groupBelow(saved: JsonObject): Double =
    saved.number("categoryPercentage")
        ?: if (saved.number("topNcategories") == ALL_SHOWN) NO_GROUPING else DEFAULT_GROUP_BELOW

/** The saved time frame with any start or end that isn't a month or day left out, so a bad value falls back to the default. */
internal fun reportTimeFrame(saved: JsonObject?): JsonObject =
    JsonObject(
        saved.orEmpty().filter { (key, value) ->
            val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            when (key) {
                "start", "end" -> text != null && (MONTH.matches(text) || DAY.matches(text))
                "mode" -> text != null
                else -> false
            }
        },
    )

private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true

private val MONTH = Regex("""\d{4}-\d{2}""")
private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")
private const val DEFAULT_TOP_N = 15
private const val MAX_TOP_N = 1_000
private const val ALL_SHOWN = 100_000.0
private const val DEFAULT_GROUP_BELOW = 1.0

/** A share nothing is below, as Actual saves "No percentage grouping". */
internal const val NO_GROUPING = 100.0
