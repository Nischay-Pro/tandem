package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AND_CONDITIONS_OP
import app.tandemforactual.ui.core.CONDITIONS_FIELD
import app.tandemforactual.ui.core.CONDITIONS_OP_FIELD
import app.tandemforactual.ui.core.DEFAULT_STAGE
import app.tandemforactual.ui.core.INFLOW_FIELD
import app.tandemforactual.ui.core.ISO_DATE
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.OPTIONS_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.OR_CONDITIONS_OP
import app.tandemforactual.ui.core.OUTFLOW_FIELD
import app.tandemforactual.ui.core.POST_STAGE
import app.tandemforactual.ui.core.PRE_STAGE
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.STAGE_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** Returns null when the rule uses anything the editor can't show faithfully. */
internal fun JsonObject.toRuleDraftOrNull(formatAmount: (Long) -> String): RuleDraft? {
    val stage =
        when ((this[STAGE_FIELD] as? JsonPrimitive)?.contentOrNull) {
            PRE_STAGE -> RuleStage.PRE
            POST_STAGE -> RuleStage.POST
            null, DEFAULT_STAGE -> RuleStage.DEFAULT
            else -> return null
        }
    val matchAll =
        when ((this[CONDITIONS_OP_FIELD] as? JsonPrimitive)?.contentOrNull) {
            OR_CONDITIONS_OP -> false
            null, AND_CONDITIONS_OP -> true
            else -> return null
        }
    val conditions =
        (this[CONDITIONS_FIELD] as? JsonArray ?: return null).map {
            (it as? JsonObject)?.toConditionDraft(formatAmount)
                ?: return null
        }
    val actions = (this[ACTIONS_FIELD] as? JsonArray ?: return null).map { (it as? JsonObject)?.toActionDraft() ?: return null }
    if (conditions.isEmpty() || actions.isEmpty()) return null
    return RuleDraft(stage, matchAll, conditions, actions)
}

private fun JsonObject.toConditionDraft(formatAmount: (Long) -> String): RuleConditionDraft? {
    val op = (this[OP_FIELD] as? JsonPrimitive)?.contentOrNull ?: return null
    val value = this[VALUE_FIELD] ?: return null
    val field =
        (this[RULE_FIELD_KEY] as? JsonPrimitive)
            ?.contentOrNull
            ?.let { conditionField(it, this[OPTIONS_FIELD] as? JsonObject) }
            ?.takeIf { op in it.ops }
    return field?.let { conditionDraft(it, op, value, formatAmount) }
}

private fun JsonObject?.flag(key: String): Boolean = (this?.get(key) as? JsonPrimitive)?.booleanOrNull == true

private fun conditionField(
    wireField: String,
    options: JsonObject?,
): RuleConditionField? {
    val inflow = options.flag(INFLOW_FIELD)
    val outflow = options.flag(OUTFLOW_FIELD)
    val unknownOption = options?.keys?.any { it !in setOf(INFLOW_FIELD, OUTFLOW_FIELD) } == true
    val amount = wireField == AMOUNT_FIELD
    return when {
        unknownOption || (inflow && outflow) -> null
        amount && outflow -> RuleConditionField.MONEY_OUT
        amount && inflow -> RuleConditionField.MONEY_IN
        amount -> RuleConditionField.AMOUNT
        inflow || outflow -> null
        else -> RuleConditionField.entries.firstOrNull { it.wire == wireField && !it.usesAmount }
    }
}

private fun conditionDraft(
    field: RuleConditionField,
    op: String,
    value: JsonElement,
    formatAmount: (Long) -> String,
): RuleConditionDraft? =
    when {
        field.usesAmount -> amountConditionDraft(field, op, value, formatAmount)
        field.usesDate -> dateConditionDraft(field, op, value)
        field.usesIds -> idConditionDraft(field, op, value)
        op in LIST_OPS -> textListConditionDraft(field, op, value)
        else -> value.stringOrNull()?.let { RuleConditionDraft(field, op, text = it) }
    }

private fun amountConditionDraft(
    field: RuleConditionField,
    op: String,
    value: JsonElement,
    formatAmount: (Long) -> String,
): RuleConditionDraft? =
    if (op == IS_BETWEEN_OPERATOR) {
        val range = value as? JsonObject
        val low = (range?.get(NUM1_FIELD) as? JsonPrimitive)?.longOrNull
        val high = (range?.get(NUM2_FIELD) as? JsonPrimitive)?.longOrNull
        if (low != null && high != null) {
            RuleConditionDraft(field, op, amountText = formatAmount(low), amountMaxText = formatAmount(high))
        } else {
            null
        }
    } else {
        (value as? JsonPrimitive)?.longOrNull?.let { RuleConditionDraft(field, op, amountText = formatAmount(it)) }
    }

private fun dateConditionDraft(
    field: RuleConditionField,
    op: String,
    value: JsonElement,
): RuleConditionDraft? =
    if (op == IS_BETWEEN_OPERATOR) {
        val range = value as? JsonObject
        val from = range?.get(NUM1_FIELD).isoDate()
        val to = range?.get(NUM2_FIELD).isoDate()
        if (from == null || to == null) null else RuleConditionDraft(field, op, date = from, dateTo = to)
    } else {
        value.isoDate()?.let { RuleConditionDraft(field, op, date = it) }
    }

private fun idConditionDraft(
    field: RuleConditionField,
    op: String,
    value: JsonElement,
): RuleConditionDraft? =
    when (op) {
        in BUDGET_OPS -> {
            RuleConditionDraft(field, op)
        }

        in LIST_OPS -> {
            val ids = (value as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull }
            if (ids == null || null in ids) null else RuleConditionDraft(field, op, ids = ids.filterNotNull())
        }

        else -> {
            value.stringOrNull()?.let { RuleConditionDraft(field, op, ids = listOf(it)) }
        }
    }

internal fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonElement?.isoDate(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ISO_DATE.matches(it) }
