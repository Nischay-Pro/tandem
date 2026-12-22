package app.tandemforactual.ui.feature.rules

import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.INFLOW_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.OUTFLOW_FIELD
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.format.signedAmount
import kotlin.math.absoluteValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A condition in the form the rule requests send, which [app.tandemforactual.data.actual.RuleWire] turns into Actual’s. */
internal fun RuleConditionDraft.toWire(parseAmount: (String) -> Long?): JsonObject =
    buildJsonObject {
        put(RULE_FIELD_KEY, field.wire)
        put(OP_FIELD, op)
        when {
            field.usesAmount -> putAmount(this@toWire, parseAmount)
            field.usesDate -> putDate(this@toWire)
            else -> putValue(this@toWire)
        }
        if (field == RuleConditionField.MONEY_IN) put(INFLOW_FIELD, true)
        if (field == RuleConditionField.MONEY_OUT) put(OUTFLOW_FIELD, true)
    }

private fun JsonObjectBuilder.putAmount(
    condition: RuleConditionDraft,
    parseAmount: (String) -> Long?,
) {
    val field = condition.field
    if (condition.op == IS_BETWEEN_OPERATOR) {
        val ends =
            listOf(condition.amountText, condition.amountMaxText)
                .map { signedAmount(it, parseAmount)!!.signedFor(field) }
                .sorted()
        putRange(JsonPrimitive(ends.first()), JsonPrimitive(ends.last()))
    } else {
        put(AMOUNT_MINOR_FIELD, signedAmount(condition.amountText, parseAmount)!!.signedFor(field))
    }
}

private fun JsonObjectBuilder.putDate(condition: RuleConditionDraft) {
    if (condition.op == IS_BETWEEN_OPERATOR) {
        val ends = listOf(condition.date, condition.dateTo).sorted()
        putRange(JsonPrimitive(ends.first()), JsonPrimitive(ends.last()))
    } else {
        put("text", condition.date)
    }
}

private fun JsonObjectBuilder.putRange(
    low: JsonPrimitive,
    high: JsonPrimitive,
) {
    put(
        "range",
        buildJsonObject {
            put(NUM1_FIELD, low)
            put(NUM2_FIELD, high)
        },
    )
}

/** An id, ids, text or texts; an on- or off-budget comparison takes no value, as in Actual. */
private fun JsonObjectBuilder.putValue(condition: RuleConditionDraft) {
    val list = condition.op in LIST_OPS
    when {
        condition.op in BUDGET_OPS -> Unit
        condition.field.usesIds && list -> put("ids", buildJsonArray { condition.ids.forEach { add(JsonPrimitive(it)) } })
        condition.field.usesIds -> put("text", condition.ids.first())
        list -> put("text", buildJsonArray { condition.textList.forEach { add(JsonPrimitive(it)) } })
        else -> put("text", condition.text)
    }
}

private fun Long.signedFor(field: RuleConditionField): Long = if (field == RuleConditionField.AMOUNT) this else absoluteValue

/** Texts the editor shows one per line, so only texts that each fill exactly one line without spaces around them. */
internal fun textListConditionDraft(
    field: RuleConditionField,
    op: String,
    value: JsonElement,
): RuleConditionDraft? {
    val texts = (value as? JsonArray)?.map { it.stringOrNull() }
    val fit = texts?.all { it != null && it == it.oneLine() } == true
    return if (fit) RuleConditionDraft(field, op, text = texts.orEmpty().filterNotNull().joinToString("\n")) else null
}

private fun String.oneLine(): String? =
    trim()
        .lines()
        .singleOrNull()
        ?.takeIf(String::isNotEmpty)
