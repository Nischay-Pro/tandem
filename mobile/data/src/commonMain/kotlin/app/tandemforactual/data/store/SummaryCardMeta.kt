package app.tandemforactual.data.store

import app.tandemforactual.data.flow.reportTimeFrame
import app.tandemforactual.data.formula.field
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** How a summary card turns its transactions into one number, by the `type` Actual saves in the card's content. */
enum class SummaryKind(
    internal val key: String,
) {
    SUM("sum"),
    AVERAGE_PER_MONTH("avgPerMonth"),
    AVERAGE_PER_YEAR("avgPerYear"),
    AVERAGE_PER_TRANSACTION("avgPerTransact"),
    PERCENTAGE("percentage"),
}

/**
 * A summary card's settings as Actual saves them. [kind] is null for a content type Actual can't calculate either.
 * The divisor settings only matter for [SummaryKind.PERCENTAGE].
 */
data class SummaryCardMeta(
    val kind: SummaryKind?,
    val timeFrame: JsonObject,
    val conditions: JsonArray,
    val conditionsOp: String?,
    val divisorConditions: JsonArray,
    val divisorConditionsOp: String?,
    val divisorAllTime: Boolean,
    val staticFontSize: Double? = null,
)

internal fun summaryCardMeta(meta: JsonObject?): SummaryCardMeta {
    val saved = meta ?: JsonObject(emptyMap())
    val content = summaryContent(saved.field("content"))
    return SummaryCardMeta(
        kind = content?.field("type")?.let { type -> SummaryKind.entries.firstOrNull { it.key == type } },
        timeFrame = reportTimeFrame(saved["timeFrame"] as? JsonObject),
        conditions = unnamed(saved["conditions"]),
        conditionsOp = saved.field("conditionsOp"),
        divisorConditions = unnamed(content?.get("divisorConditions")),
        divisorConditionsOp = content?.field("divisorConditionsOp"),
        divisorAllTime = (content?.get("divisorAllTimeDateRange") as? JsonPrimitive)?.booleanOrNull == true,
        staticFontSize = staticFontSize(saved),
    )
}

/** The card's content: a sum when it's missing or unreadable, as Actual falls back, and null when it isn't an object. */
private fun summaryContent(text: String?): JsonObject? {
    if (text.isNullOrEmpty()) return SUM_CONTENT
    return try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        SUM_CONTENT
    }
}

/** Saved filters with named ones left out, as Actual leaves them out of the card's query. */
internal fun unnamed(saved: JsonElement?): JsonArray =
    JsonArray((saved as? JsonArray).orEmpty().filter { (it as? JsonObject)?.field("customName").isNullOrEmpty() })

private val SUM_CONTENT = JsonObject(mapOf("type" to JsonPrimitive(SummaryKind.SUM.key)))
