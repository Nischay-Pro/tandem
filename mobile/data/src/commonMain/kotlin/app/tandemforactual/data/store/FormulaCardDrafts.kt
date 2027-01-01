package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.ReportTimeFrame
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Actual's report time frame modes a formula card query can use, by the value Actual stores. */
enum class FormulaTimeFrameMode(
    val stored: String,
) {
    SLIDING_WINDOW("sliding-window"),
    STATIC("static"),
    FULL("full"),
    LAST_MONTH("lastMonth"),
    LAST_YEAR("lastYear"),
    YEAR_TO_DATE("yearToDate"),
    PRIOR_YEAR_TO_DATE("priorYearToDate"),
    CURRENT_QUARTER("currentQuarter"),
    PREVIOUS_QUARTER("previousQuarter"),
    ;

    /** Whether the query's own start and end dates set the range. */
    val usesDates get() = this == SLIDING_WINDOW || this == STATIC
}

/** One named query of a formula card, kept as Actual saved it so settings Tandem doesn't edit, such as filters, stay. */
data class FormulaQuery(
    val name: String,
    val body: JsonObject,
) {
    private val timeFrame get() = body["timeFrame"] as? JsonObject

    val mode: FormulaTimeFrameMode?
        get() = timeFrame?.text("mode")?.let { mode -> FormulaTimeFrameMode.entries.firstOrNull { it.stored == mode } }

    val start: String? get() = timeFrame?.text("start")

    val end: String? get() = timeFrame?.text("end")

    /** The dates to edit: what a live range covers on [today], as Actual 27.1 shows it, and otherwise the saved ones. */
    fun datesOn(today: String): Pair<String?, String?> {
        val live = timeFrame?.takeIf { mode == FormulaTimeFrameMode.SLIDING_WINDOW && start != null && end != null }
        return live?.let { ReportTimeFrame(today).days(it) } ?: (start to end)
    }

    val filterCount: Int get() = (body["conditions"] as? JsonArray)?.size ?: 0

    val matchesAny: Boolean get() = body.text("conditionsOp") == "or"

    /** The time frame set to [mode], keeping its dates, or Actual's dates for a new query when it had none. */
    fun withMode(
        mode: FormulaTimeFrameMode,
        today: String,
    ): FormulaQuery = withTimeFrame(start ?: firstOfMonth(today), end ?: today, mode)

    fun withDates(
        start: String,
        end: String,
    ): FormulaQuery = withTimeFrame(start, end, mode ?: FormulaTimeFrameMode.SLIDING_WINDOW)

    fun withMatchesAny(any: Boolean): FormulaQuery = copy(body = body.withField("conditionsOp", JsonPrimitive(if (any) "or" else "and")))

    private fun withTimeFrame(
        start: String,
        end: String,
        mode: FormulaTimeFrameMode,
    ): FormulaQuery {
        val frame = (timeFrame ?: JsonObject(emptyMap())).withField("start", JsonPrimitive(start)).withField("end", JsonPrimitive(end))
        return copy(body = body.withField("timeFrame", frame.withField("mode", JsonPrimitive(mode.stored))))
    }
}

/** A query as Actual's query manager adds one: no filters, from the first of this month to [today], as a live range. */
fun newFormulaQuery(
    name: String,
    today: String,
): FormulaQuery =
    FormulaQuery(
        name.trim(),
        JsonObject(
            linkedMapOf(
                "conditions" to JsonArray(emptyList()),
                "conditionsOp" to JsonPrimitive("and"),
                "timeFrame" to
                    JsonObject(
                        linkedMapOf(
                            "start" to JsonPrimitive(firstOfMonth(today)),
                            "end" to JsonPrimitive(today),
                            "mode" to JsonPrimitive(FormulaTimeFrameMode.SLIDING_WINDOW.stored),
                        ),
                    ),
            ),
        ),
    )

/** What the formula card editor changes: the card's name, its formula and its named queries. */
data class FormulaCardDraft(
    val name: String,
    val formula: String,
    val queries: List<FormulaQuery>,
) {
    val queriesJson: JsonObject get() = JsonObject(queries.associateTo(LinkedHashMap()) { it.name to it.body })

    /** The card's settings with this draft applied, to preview it as the card will show. */
    fun applyTo(saved: FormulaCardMeta?): FormulaCardMeta =
        (saved ?: formulaCardMeta(null)).copy(name = name.trim(), formula = formula, queries = queriesJson)
}

/** The draft an edit starts from. */
fun FormulaCardMeta.draft(): FormulaCardDraft =
    FormulaCardDraft(name, formula, queries.orEmpty().mapNotNull { (key, value) -> (value as? JsonObject)?.let { FormulaQuery(key, it) } })

/** A new card's draft: Actual's starting formula and no queries. */
fun newFormulaCardDraft(): FormulaCardDraft = formulaCardMeta(null).draft()

/**
 * The card's `meta` as Actual's formula editor saves it: the [saved] settings with the name, formula and queries
 * replaced, so settings Tandem doesn't edit, such as the colour formula and text size, stay. A blank name is left
 * out and the card shows Actual's default title.
 */
internal fun formulaCardMetaJson(
    saved: String?,
    draft: FormulaCardDraft,
): String {
    val parsed = saved?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    val meta = LinkedHashMap<String, JsonElement>(parsed.orEmpty())
    val name = draft.name.trim()
    if (name.isEmpty()) meta.remove("name") else meta["name"] = JsonPrimitive(name)
    meta["formula"] = JsonPrimitive(draft.formula)
    // The editor only holds the queries it can read; any other entry stays as it was.
    val unread = (meta["queries"] as? JsonObject).orEmpty().filterValues { it !is JsonObject }
    meta["queries"] = JsonObject(unread + draft.queriesJson)
    return Json.encodeToString(JsonObject.serializer(), JsonObject(meta))
}

/** Functions the editor offers to insert, Actual's own first, all ones Tandem can calculate. */
val FORMULA_HELP_FUNCTIONS =
    listOf(
        "QUERY",
        "QUERY_COUNT",
        "BALANCE_OF",
        "BUDGET_QUERY",
        "INTEGER_TO_AMOUNT",
        "SUM",
        "ROUND",
        "IF",
        "ABS",
        "MIN",
        "MAX",
        "AVERAGE",
        "FORMATCURRENCY",
        "CONCATENATE",
    )

private fun firstOfMonth(today: String) = today.take(CivilCalendar.MONTH_TEXT_LENGTH) + "-01"

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)

private fun JsonObject.withField(
    key: String,
    value: JsonElement,
): JsonObject = JsonObject(LinkedHashMap(this).apply { put(key, value) })
