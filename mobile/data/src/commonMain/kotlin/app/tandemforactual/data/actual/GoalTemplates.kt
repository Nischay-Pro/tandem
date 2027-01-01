package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** An `up to` cap: [period] is `monthly`, `weekly` or `daily`; a weekly cap counts weeks from [start]. */
data class GoalTemplateLimit(
    val amount: Double,
    val hold: Boolean = false,
    val period: String = "monthly",
    val start: String? = null,
)

/**
 * One parsed `#template` or `#goal` line, shaped like Actual 26.11's `Template` union (`types/models/templates.ts`).
 * Amounts are in major units, as written in the note.
 */
data class GoalTemplate(
    val type: String,
    val directive: String = "template",
    val priority: Int? = 0,
    val amount: Double = 0.0,
    val monthly: Double? = null,
    val limit: GoalTemplateLimit? = null,
    val percent: Double = 0.0,
    val previous: Boolean = false,
    val category: String = "",
    val period: String = "month",
    val periodCount: Int = 0,
    val starting: String = "",
    val month: String = "",
    val annual: Boolean? = null,
    val repeat: Int? = null,
    val from: String? = null,
    val name: String? = null,
    val scheduleId: String? = null,
    val full: Boolean = false,
    val adjustment: Double? = null,
    val adjustmentType: String? = null,
    val numMonths: Int = 0,
    val numWeeks: Int = 0,
    val weekday: String? = null,
    val lookBack: Int = 0,
    val weight: Int = 1,
    val line: String = "",
    val error: String = "",
    val description: String? = null,
) {
    companion object {
        /** A template saved by Actual's automations editor in `categories.goal_def`. */
        fun fromJson(json: JsonObject): GoalTemplate {
            val type = json.textAt("type") ?: "error"
            val period = json["period"] as? JsonObject
            return GoalTemplate(
                type = type,
                directive = json.textAt("directive") ?: "template",
                priority = json.numberAt("priority")?.toInt(),
                amount = json.numberAt("amount") ?: 0.0,
                monthly = json.numberAt("monthly"),
                limit = limitFrom(if (type == "limit") json else json["limit"] as? JsonObject),
                percent = json.numberAt("percent") ?: 0.0,
                previous = json.flagAt("previous") == true,
                category = json.textAt("category").orEmpty(),
                period = period?.textAt("period") ?: "month",
                periodCount = period?.numberAt("amount")?.toInt() ?: 0,
                starting = json.textAt("starting").orEmpty(),
                month = json.textAt("month").orEmpty(),
                annual = json.flagAt("annual"),
                repeat = json.numberAt("repeat")?.toInt(),
                from = json.textAt("from"),
                name = json.textAt("name"),
                scheduleId = json.textAt("scheduleId"),
                full = json.flagAt("full") == true,
                adjustment = json.numberAt("adjustment"),
                adjustmentType = json.textAt("adjustmentType"),
                numMonths = json.numberAt("numMonths")?.toInt() ?: 0,
                numWeeks = json.numberAt("numWeeks")?.toInt() ?: 0,
                weekday = json.textAt("weekday"),
                lookBack = json.numberAt("lookBack")?.toInt() ?: 0,
                weight = json.numberAt("weight")?.toInt() ?: 1,
            )
        }

        fun fromGoalDef(goalDef: String?): List<GoalTemplate>? =
            goalDef?.let {
                runCatching {
                    val elements = Json.parseToJsonElement(it) as? JsonArray ?: return@runCatching null
                    if (elements.any { element -> element !is JsonObject }) return@runCatching null
                    elements.map { element -> fromJson(element as JsonObject) }
                }.getOrNull()
            }
    }
}

private fun JsonObject.textAt(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.numberAt(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.flagAt(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun limitFrom(source: JsonObject?): GoalTemplateLimit? =
    source?.let {
        GoalTemplateLimit(it.numberAt("amount") ?: 0.0, it.flagAt("hold") == true, it.textAt("period") ?: "monthly", it.textAt("start"))
    }

/** A template line Actual's grammar rejects. */
internal class GoalTemplateSyntaxException(
    message: String,
) : IllegalArgumentException(message)

internal const val TEMPLATE_PREFIX = "#template"
internal const val GOAL_PREFIX = "#goal"
private const val CLEANUP_PREFIX = "#cleanup"

private fun directive(line: String) = line.substring(maxOf(line.indexOf('#'), 0)).trim()

private fun isTemplate(directive: String) = directive.startsWith(TEMPLATE_PREFIX) || directive.startsWith(GOAL_PREFIX)

/** Lines Actual would read as templates or cleanup rules, trimmed. */
internal fun instructionLines(note: String): List<String> =
    note.split("\n").map { it.trim() }.filter { line ->
        isTemplate(directive(line)) ||
            (line.startsWith(CLEANUP_PREFIX, ignoreCase = true) && line.getOrNull(CLEANUP_PREFIX.length)?.isWhitespace() != false)
    }

/**
 * `getCategoriesWithTemplates` in Actual's `template-notes.ts`: every line whose text from its first `#` starts with
 * `#template` or `#goal` becomes a template, and lines that don't parse become `error` templates. Plain lines just
 * above a template are kept as its description. Lines are read with [release]'s grammar.
 */
fun goalTemplatesFromNote(
    note: String,
    release: ActualRelease = ActualRelease.newest,
): List<GoalTemplate> {
    val parsed = mutableListOf<GoalTemplate>()
    var description = mutableListOf<String>()
    note.split("\n").forEach { line ->
        val trimmed = directive(line)
        if (!isTemplate(trimmed)) {
            if (line.trim().isEmpty() ||
                trimmed.startsWith(CLEANUP_PREFIX)
            ) {
                description = mutableListOf()
            } else {
                description.add(line.trimEnd())
            }
            return@forEach
        }
        val text = description.takeIf { it.isNotEmpty() }?.joinToString("\n")
        description = mutableListOf()
        val template =
            try {
                GoalTemplateParser.parse(trimmed, release).also(::checkAdjustment)
            } catch (error: GoalTemplateSyntaxException) {
                GoalTemplate("error", directive = "error", priority = null, line = line, error = error.message.orEmpty())
            }
        parsed += template.copy(description = text)
    }
    return parsed
}

private const val LOWEST_ADJUSTMENT_PERCENT = -100
private const val HIGHEST_ADJUSTMENT_PERCENT = 1000

private fun checkAdjustment(template: GoalTemplate) {
    val adjustment = template.adjustment?.takeIf { template.adjustmentType == "percent" } ?: return
    if (adjustment <= LOWEST_ADJUSTMENT_PERCENT || adjustment > HIGHEST_ADJUSTMENT_PERCENT) {
        throw GoalTemplateSyntaxException(
            "Invalid adjustment percentage (${jsText(adjustment)}%). Must be between -100% and 1000%",
        )
    }
}

/** Whole numbers smaller than this are written without a decimal point or exponent. */
private const val PLAIN_WHOLE_LIMIT = 1e15

/** A number as JavaScript's `String(n)` writes it, for the amounts that appear in messages and notes. */
internal fun jsText(value: Double): String =
    if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < PLAIN_WHOLE_LIMIT) value.toLong().toString() else value.toString()
