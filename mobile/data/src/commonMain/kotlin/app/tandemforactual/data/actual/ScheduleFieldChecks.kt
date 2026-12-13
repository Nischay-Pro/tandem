package app.tandemforactual.data.actual

import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

private const val MAX_SCHEDULE_AMOUNT = 1_000_000_000L
private const val MAX_REPEAT_INTERVAL = 999L
private const val MAX_REPEAT_PATTERNS = 31
private const val LAST_DAY_OF_MONTH = 31L
private const val MAX_OCCURRENCES = 100_000L
private const val FIRST_PRINTABLE = ' '
private const val DELETE = '\u007f'
private const val DATE_FORMAT = "Enter a schedule date as YYYY-MM-DD"
private const val INVALID_PATTERN = "Choose a valid repeat pattern"
private val FREQUENCIES = setOf("daily", "weekly", "monthly", "yearly")
private val PATTERN_TYPES = setOf("SU", "MO", "TU", "WE", "TH", "FR", "SA", "day")

private fun invalid(message: String): Nothing = throw ActualEditException(message)

private fun wholeNumber(element: JsonElement?): Long? = (element as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

/** The gateway's checks on a schedule create or edit, before anything in the budget is looked at. */
internal fun validateScheduleFields(fields: JsonObject) {
    if (fields.isEmpty()) invalid("Add at least one schedule change")
    (fields.value("accountId") as String?)?.let { if (it.isBlank()) invalid("Choose an account") }
    (fields.value("payeeId") as String?)?.let { if (it.isBlank()) invalid("Choose a payee") }
    fields["categoryId"]?.let { if (it !is JsonNull && (scalar(it) as? String).isNullOrBlank()) invalid("Choose a category") }
    fields["postsTransaction"]?.let { if (scalar(it) !is Boolean) invalid("Choose whether the schedule adds transactions") }
    (fields.value("name") as String?)?.let { name ->
        if (name.any { it < FIRST_PRINTABLE || it == DELETE }) invalid("Schedule names must not contain control characters")
    }
    validateAmount(fields)
    fields["date"]?.let(::validateDate)
}

private fun validateAmount(fields: JsonObject) {
    val single = fields["amountMinor"]
    val range = fields["amountRangeMinor"] as? JsonObject
    val op = fields.value("amountOp") as String?
    when {
        single != null && range != null -> invalid("Choose a single amount or an amount range")
        range != null -> validateAmountValues(op, listOf(range["num1"], range["num2"]), ranged = true)
        single != null -> validateAmountValues(op, listOf(single), ranged = false)
        op != null -> invalid("An amount rule requires an amount")
    }
}

private fun validateAmountValues(
    op: String?,
    values: List<JsonElement?>,
    ranged: Boolean,
) {
    if (op == null) invalid("Choose an amount rule")
    if (ranged != (op == "isbetween")) invalid("The amount rule does not match the amount values")
    val numbers = values.map(::wholeNumber)
    if (numbers.any { it == null || it == Long.MIN_VALUE || abs(it) > MAX_SCHEDULE_AMOUNT }) {
        invalid("Schedule amounts must be whole cents within the supported limit")
    }
    if (ranged && numbers[0]!! > numbers[1]!!) invalid("The minimum amount must not exceed the maximum")
}

private fun validateDate(value: JsonElement) {
    when (value) {
        is JsonPrimitive -> if (!value.isString || !isIsoDate(value.content)) invalid(DATE_FORMAT)
        is JsonObject -> validateRecurrence(value)
        else -> invalid(DATE_FORMAT)
    }
}

private fun validateRecurrence(config: JsonObject) {
    val start = config.value("start") as? String
    if (config.value("frequency") !in FREQUENCIES || start == null || !isIsoDate(start)) invalid("Choose a valid recurrence and start date")
    config["interval"]?.let { interval ->
        val n = wholeNumber(interval)
        if (n == null || n !in 1..MAX_REPEAT_INTERVAL) invalid("Repeat interval must be between 1 and 999")
    }
    config["skipWeekend"]?.let {
        if (it !is JsonPrimitive || it.isString || it.contentOrNull !in setOf("true", "false")) invalid("Invalid weekend setting")
    }
    config["weekendSolveMode"]?.let { if (scalar(it) !in setOf("before", "after")) invalid("Choose a valid weekend adjustment") }
    config["patterns"]?.let(::validatePatterns)
    validateEnd(config, start)
}

private fun validatePatterns(patterns: JsonElement) {
    val list = patterns as? JsonArray ?: invalid(INVALID_PATTERN)
    val valid =
        list.size <= MAX_REPEAT_PATTERNS &&
            list.all { pattern -> (pattern as? JsonObject)?.let(::isValidPattern) == true }
    if (!valid) invalid(INVALID_PATTERN)
}

private fun isValidPattern(pattern: JsonObject): Boolean {
    val n = wholeNumber(pattern["value"])
    return n != null && n in -LAST_DAY_OF_MONTH..LAST_DAY_OF_MONTH && pattern.value("type") in PATTERN_TYPES
}

private fun validateEnd(
    config: JsonObject,
    start: String,
) {
    val endMode = config.value("endMode")
    if (config["endMode"] != null && endMode !in setOf("never", "after_n_occurrences", "on_date")) invalid("Choose a valid repeat end")
    if (endMode == "after_n_occurrences") {
        val n = wholeNumber(config["endOccurrences"])
        if (n == null || n !in 1..MAX_OCCURRENCES) invalid("Occurrence count must be between 1 and 100,000")
    }
    if (endMode == "on_date") {
        val end = config.value("endDate") as? String
        if (end == null || !isIsoDate(end) || end < start) invalid("The end date must be on or after the start date")
    }
}

/** Checks the account, payee and category an edit points at are still open and in the budget. */
internal fun ActualScheduleEdits.requireEditTargets(
    accountId: String?,
    payeeId: String?,
    categoryId: String?,
) {
    if (accountId != null) {
        val account = db.first("SELECT closed FROM accounts WHERE id = ? AND tombstone = 0", accountId)
        if (account == null || truthy(account["closed"])) fail("Choose an open account in this budget")
    }
    if (payeeId != null && !reader.hasPayee(payeeId)) {
        fail("Choose a payee in this budget")
    }
    if (categoryId != null && db.first("SELECT id FROM categories WHERE id = ? AND tombstone = 0", categoryId) == null) {
        fail("Choose a category in this budget")
    }
}
