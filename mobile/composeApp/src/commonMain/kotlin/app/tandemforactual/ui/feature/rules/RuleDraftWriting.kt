package app.tandemforactual.ui.feature.rules

import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AND_CONDITIONS_OP
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CONDITIONS_FIELD
import app.tandemforactual.ui.core.CONDITIONS_OP_FIELD
import app.tandemforactual.ui.core.INFLOW_FIELD
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.MATCHES_OPERATOR
import app.tandemforactual.ui.core.NOT_ONE_OF_OPERATOR
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.ONE_OF_OPERATOR
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.OR_CONDITIONS_OP
import app.tandemforactual.ui.core.OUTFLOW_FIELD
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.STAGE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_problem_amount
import app.tandemforactual.ui.generated.resources.rules_problem_both_amounts
import app.tandemforactual.ui.generated.resources.rules_problem_both_dates
import app.tandemforactual.ui.generated.resources.rules_problem_choose_account
import app.tandemforactual.ui.generated.resources.rules_problem_choose_category
import app.tandemforactual.ui.generated.resources.rules_problem_choose_payee
import app.tandemforactual.ui.generated.resources.rules_problem_date
import app.tandemforactual.ui.generated.resources.rules_problem_field_set_twice
import app.tandemforactual.ui.generated.resources.rules_problem_lower_amount_first
import app.tandemforactual.ui.generated.resources.rules_problem_no_action
import app.tandemforactual.ui.generated.resources.rules_problem_no_condition
import app.tandemforactual.ui.generated.resources.rules_problem_pattern
import app.tandemforactual.ui.generated.resources.rules_problem_text
import app.tandemforactual.ui.generated.resources.rules_problem_value
import kotlin.math.absoluteValue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

/** Returns the request body, or a [RuleDraftProblem] explaining what still needs filling in. */
internal fun RuleDraft.toRequestBody(parseAmount: (String) -> Long?): Result<JsonObject> {
    val problem = firstProblem(parseAmount)
    return if (problem != null) {
        Result.failure(RuleDraftProblem(problem))
    } else {
        Result.success(
            buildJsonObject {
                put(STAGE_FIELD, stage.wire)
                put(CONDITIONS_OP_FIELD, if (matchAll) AND_CONDITIONS_OP else OR_CONDITIONS_OP)
                put(CONDITIONS_FIELD, buildJsonArray { conditions.forEach { add(it.toWire(parseAmount)) } })
                put(ACTIONS_FIELD, buildJsonArray { actions.forEach { add(it.toWire()) } })
            },
        )
    }
}

private fun RuleDraft.firstProblem(parseAmount: (String) -> Long?): UiText? {
    val setFields = actions.mapNotNull { it.kind.field }
    return when {
        conditions.isEmpty() -> {
            uiText(Res.string.rules_problem_no_condition)
        }

        actions.isEmpty() -> {
            uiText(Res.string.rules_problem_no_action)
        }

        else -> {
            conditions.firstNotNullOfOrNull { it.problem(parseAmount) }
                ?: actions.firstNotNullOfOrNull { it.problem() }
                ?: uiText(Res.string.rules_problem_field_set_twice).takeIf { setFields.size != setFields.toSet().size }
        }
    }
}

/** Just the finished conditions, so a preview can run before the rule's actions are filled in. */
internal fun RuleDraft.toPreviewBody(parseAmount: (String) -> Long?): JsonObject? {
    val ready = conditions.filter { it.problem(parseAmount) == null }
    if (ready.isEmpty()) return null
    return buildJsonObject {
        put(CONDITIONS_OP_FIELD, if (matchAll) AND_CONDITIONS_OP else OR_CONDITIONS_OP)
        put(CONDITIONS_FIELD, buildJsonArray { ready.forEach { add(it.toWire(parseAmount)) } })
    }
}

private fun RuleConditionDraft.problem(parseAmount: (String) -> Long?): UiText? {
    val label = uiText(field.label)
    return when {
        field.usesAmount -> amountProblem(parseAmount, label)
        field.usesDate -> dateProblem(label)
        field.usesIds -> if (ids.isEmpty()) uiText(field.chooseProblem()) else null
        text.isBlank() -> uiText(Res.string.rules_problem_text, label)
        op == MATCHES_OPERATOR && runCatching { Regex(text) }.isFailure -> uiText(Res.string.rules_problem_pattern, label)
        else -> null
    }
}

private fun RuleConditionDraft.amountProblem(
    parseAmount: (String) -> Long?,
    label: UiText,
): UiText? {
    val low = signedAmount(amountText, parseAmount)
    val high = signedAmount(amountMaxText, parseAmount)
    return when {
        op != IS_BETWEEN_OPERATOR -> if (low == null) uiText(Res.string.rules_problem_amount, label) else null
        low == null || high == null -> uiText(Res.string.rules_problem_both_amounts, label)
        field == RuleConditionField.AMOUNT && low > high -> uiText(Res.string.rules_problem_lower_amount_first, label)
        else -> null
    }
}

private fun RuleConditionDraft.dateProblem(label: UiText): UiText? =
    when {
        op == IS_BETWEEN_OPERATOR && (date.isEmpty() || dateTo.isEmpty()) -> uiText(Res.string.rules_problem_both_dates, label)
        op != IS_BETWEEN_OPERATOR && date.isEmpty() -> uiText(Res.string.rules_problem_date, label)
        else -> null
    }

private fun RuleConditionField.chooseProblem(): StringResource =
    when (this) {
        RuleConditionField.ACCOUNT -> Res.string.rules_problem_choose_account
        RuleConditionField.CATEGORY -> Res.string.rules_problem_choose_category
        else -> Res.string.rules_problem_choose_payee
    }

private fun RuleActionDraft.problem(): UiText? =
    when {
        kind.usesId && id.isBlank() -> {
            uiText(Res.string.rules_problem_value, uiText(kind.label))
        }

        kind in setOf(RuleActionKind.PREPEND_NOTES, RuleActionKind.APPEND_NOTES) && text.isBlank() -> {
            uiText(Res.string.rules_problem_text, uiText(kind.label))
        }

        else -> {
            null
        }
    }

private fun RuleConditionDraft.toWire(parseAmount: (String) -> Long?): JsonObject =
    buildJsonObject {
        put(RULE_FIELD_KEY, field.wire)
        put(OP_FIELD, op)
        when {
            field.usesAmount && op == IS_BETWEEN_OPERATOR -> {
                val ends =
                    listOf(amountText, amountMaxText)
                        .map { signedAmount(it, parseAmount)!!.signedFor(field) }
                        .sorted()
                put(
                    "range",
                    buildJsonObject {
                        put(NUM1_FIELD, ends.first())
                        put(NUM2_FIELD, ends.last())
                    },
                )
            }

            field.usesAmount -> {
                put(AMOUNT_MINOR_FIELD, signedAmount(amountText, parseAmount)!!.signedFor(field))
            }

            field.usesDate && op == IS_BETWEEN_OPERATOR -> {
                val ends = listOf(date, dateTo).sorted()
                put(
                    "range",
                    buildJsonObject {
                        put(NUM1_FIELD, ends.first())
                        put(NUM2_FIELD, ends.last())
                    },
                )
            }

            field.usesDate -> {
                put("text", date)
            }

            field.usesIds && op in setOf(ONE_OF_OPERATOR, NOT_ONE_OF_OPERATOR) -> {
                put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
            }

            field.usesIds -> {
                put("text", ids.first())
            }

            else -> {
                put("text", text)
            }
        }
        if (field == RuleConditionField.MONEY_IN) put(INFLOW_FIELD, true)
        if (field == RuleConditionField.MONEY_OUT) put(OUTFLOW_FIELD, true)
    }

private fun Long.signedFor(field: RuleConditionField): Long = if (field == RuleConditionField.AMOUNT) this else absoluteValue

private fun RuleActionDraft.toWire(): JsonObject =
    buildJsonObject {
        kind.field?.let { put(RULE_FIELD_KEY, it) }
        put(OP_FIELD, kind.op)
        when {
            kind == RuleActionKind.SET_CLEARED -> put(CLEARED_FIELD, cleared)
            kind.usesId -> put("text", id)
            else -> put("text", text)
        }
    }
