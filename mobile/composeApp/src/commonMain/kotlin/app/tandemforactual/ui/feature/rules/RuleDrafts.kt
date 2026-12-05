package app.tandemforactual.ui.feature.rules
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.signedAmount
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_bulk_set_category
import app.tandemforactual.ui.generated.resources.activity_bulk_set_payee
import app.tandemforactual.ui.generated.resources.rules_action_append_notes
import app.tandemforactual.ui.generated.resources.rules_action_prepend_notes
import app.tandemforactual.ui.generated.resources.rules_action_set_account
import app.tandemforactual.ui.generated.resources.rules_action_set_cleared
import app.tandemforactual.ui.generated.resources.rules_action_set_notes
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
import app.tandemforactual.ui.generated.resources.rules_stage_first
import app.tandemforactual.ui.generated.resources.rules_stage_first_detail
import app.tandemforactual.ui.generated.resources.rules_stage_last
import app.tandemforactual.ui.generated.resources.rules_stage_last_detail
import app.tandemforactual.ui.generated.resources.rules_stage_normal
import app.tandemforactual.ui.generated.resources.rules_stage_normal_detail
import app.tandemforactual.ui.generated.resources.schedules_money_in
import app.tandemforactual.ui.generated.resources.schedules_money_out
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_field_imported_description
import kotlin.math.absoluteValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

internal enum class RuleConditionField(
    val wire: String,
    val label: StringResource,
    val ops: List<String>,
) {
    PAYEE("payee", Res.string.sync_field_payee, ID_OPS),
    IMPORTED_PAYEE("imported_payee", Res.string.sync_history_field_imported_description, TEXT_OPS),
    NOTES("notes", Res.string.sync_field_notes, TEXT_OPS),
    ACCOUNT("account", Res.string.sync_field_account, ID_OPS),
    CATEGORY("category", Res.string.sync_field_category, ID_OPS),
    AMOUNT("amount", Res.string.sync_field_amount, AMOUNT_OPS),
    MONEY_OUT("amount", Res.string.schedules_money_out, AMOUNT_OPS),
    MONEY_IN("amount", Res.string.schedules_money_in, AMOUNT_OPS),
    DATE("date", Res.string.sync_field_date, DATE_OPS),
    ;

    val usesIds: Boolean get() = ops === ID_OPS
    val usesAmount: Boolean get() = ops === AMOUNT_OPS
    val usesDate: Boolean get() = ops === DATE_OPS

    /** The comparisons the server's Actual accepts; a date range needs Actual 26.12. */
    fun ops(dateRanges: Boolean): List<String> = if (usesDate && !dateRanges) ops - "isbetween" else ops
}

private val ID_OPS = listOf("is", "isNot", "oneOf", "notOneOf")
private val TEXT_OPS = listOf("is", "isNot", "contains", "doesNotContain", "matches")
private val AMOUNT_OPS = listOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte")
private val DATE_OPS = listOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte")
private val ISO_DATE = Regex("\\d{4}-\\d{2}-\\d{2}")

internal enum class RuleActionKind(
    val label: StringResource,
    val field: String?,
    val op: String,
) {
    SET_CATEGORY(Res.string.activity_bulk_set_category, "category", "set"),
    SET_PAYEE(Res.string.activity_bulk_set_payee, "payee", "set"),
    SET_ACCOUNT(Res.string.rules_action_set_account, "account", "set"),
    SET_NOTES(Res.string.rules_action_set_notes, "notes", "set"),
    PREPEND_NOTES(Res.string.rules_action_prepend_notes, null, "prepend-notes"),
    APPEND_NOTES(Res.string.rules_action_append_notes, null, "append-notes"),
    SET_CLEARED(Res.string.rules_action_set_cleared, "cleared", "set"),
    ;

    val usesId: Boolean get() = this.field in setOf("category", "payee", "account")
}

internal enum class RuleStage(
    val wire: String,
    val label: StringResource,
    val detail: StringResource,
) {
    PRE("pre", Res.string.rules_stage_first, Res.string.rules_stage_first_detail),
    DEFAULT("default", Res.string.rules_stage_normal, Res.string.rules_stage_normal_detail),
    POST("post", Res.string.rules_stage_last, Res.string.rules_stage_last_detail),
}

/** Why a rule draft can't be saved yet. */
internal class RuleDraftProblem(
    val text: UiText,
) : IllegalArgumentException()

internal data class RuleConditionDraft(
    val field: RuleConditionField = RuleConditionField.PAYEE,
    val op: String = field.ops.first(),
    val text: String = "",
    val ids: List<String> = emptyList(),
    val amountText: String = "",
    val amountMaxText: String = "",
    val date: String = "",
    val dateTo: String = "",
)

internal data class RuleActionDraft(
    val kind: RuleActionKind = RuleActionKind.SET_CATEGORY,
    val id: String = "",
    val text: String = "",
    val cleared: Boolean = true,
)

internal data class RuleDraft(
    val stage: RuleStage = RuleStage.DEFAULT,
    val matchAll: Boolean = true,
    val conditions: List<RuleConditionDraft> = listOf(RuleConditionDraft()),
    val actions: List<RuleActionDraft> = listOf(RuleActionDraft()),
)

/** Returns null when the rule uses anything the editor can't show faithfully. */
internal fun JsonObject.toRuleDraftOrNull(formatAmount: (Long) -> String): RuleDraft? {
    val stage =
        when ((this["stage"] as? JsonPrimitive)?.contentOrNull) {
            "pre" -> RuleStage.PRE
            "post" -> RuleStage.POST
            null, "default" -> RuleStage.DEFAULT
            else -> return null
        }
    val matchAll =
        when ((this["conditionsOp"] as? JsonPrimitive)?.contentOrNull) {
            "or" -> false
            null, "and" -> true
            else -> return null
        }
    val conditions =
        (this["conditions"] as? JsonArray ?: return null).map {
            (it as? JsonObject)?.toConditionDraft(formatAmount)
                ?: return null
        }
    val actions = (this["actions"] as? JsonArray ?: return null).map { (it as? JsonObject)?.toActionDraft() ?: return null }
    if (conditions.isEmpty() || actions.isEmpty()) return null
    return RuleDraft(stage, matchAll, conditions, actions)
}

private fun JsonObject.toConditionDraft(formatAmount: (Long) -> String): RuleConditionDraft? {
    val wireField = (this["field"] as? JsonPrimitive)?.contentOrNull ?: return null
    val op = (this["op"] as? JsonPrimitive)?.contentOrNull ?: return null
    val options = this["options"] as? JsonObject
    val inflow = (options?.get("inflow") as? JsonPrimitive)?.booleanOrNull == true
    val outflow = (options?.get("outflow") as? JsonPrimitive)?.booleanOrNull == true
    if (options != null && options.keys.any { it !in setOf("inflow", "outflow") }) return null
    if (inflow && outflow) return null
    val field =
        when {
            wireField == "amount" && outflow -> RuleConditionField.MONEY_OUT
            wireField == "amount" && inflow -> RuleConditionField.MONEY_IN
            wireField == "amount" -> RuleConditionField.AMOUNT
            options != null && (inflow || outflow) -> return null
            else -> RuleConditionField.entries.firstOrNull { it.wire == wireField && !it.usesAmount } ?: return null
        }
    if (op !in field.ops) return null
    val value = this["value"] ?: return null
    return when {
        field.usesAmount && op == "isbetween" -> {
            val range = value as? JsonObject ?: return null
            val low = (range["num1"] as? JsonPrimitive)?.longOrNull ?: return null
            val high = (range["num2"] as? JsonPrimitive)?.longOrNull ?: return null
            RuleConditionDraft(field, op, amountText = formatAmount(low), amountMaxText = formatAmount(high))
        }

        field.usesAmount -> {
            RuleConditionDraft(field, op, amountText = formatAmount((value as? JsonPrimitive)?.longOrNull ?: return null))
        }

        field.usesDate && op == "isbetween" -> {
            val range = value as? JsonObject ?: return null
            RuleConditionDraft(field, op, date = range["num1"].isoDate() ?: return null, dateTo = range["num2"].isoDate() ?: return null)
        }

        field.usesDate -> {
            RuleConditionDraft(field, op, date = value.isoDate() ?: return null)
        }

        field.usesIds && op in setOf("oneOf", "notOneOf") -> {
            val ids = (value as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull ?: return null } ?: return null
            RuleConditionDraft(field, op, ids = ids)
        }

        field.usesIds -> {
            val id = (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            RuleConditionDraft(field, op, ids = listOf(id))
        }

        else -> {
            RuleConditionDraft(field, op, text = (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null)
        }
    }
}

private fun JsonElement?.isoDate(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ISO_DATE.matches(it) }

private fun JsonObject.toActionDraft(): RuleActionDraft? {
    if (this["options"] != null) return null
    val op = (this["op"] as? JsonPrimitive)?.contentOrNull ?: return null
    val field = (this["field"] as? JsonPrimitive)?.contentOrNull
    val kind = RuleActionKind.entries.firstOrNull { it.op == op && it.field == (if (op == "set") field else null) } ?: return null
    val value = this["value"] as? JsonPrimitive ?: return null
    return when {
        kind == RuleActionKind.SET_CLEARED -> RuleActionDraft(kind, cleared = value.booleanOrNull ?: return null)
        kind.usesId -> RuleActionDraft(kind, id = value.takeIf { it.isString }?.contentOrNull ?: return null)
        else -> RuleActionDraft(kind, text = value.takeIf { it.isString }?.contentOrNull ?: return null)
    }
}

/** Returns the request body, or a [RuleDraftProblem] explaining what still needs filling in. */
internal fun RuleDraft.toRequestBody(parseAmount: (String) -> Long?): Result<JsonObject> {
    if (conditions.isEmpty()) return problem(uiText(Res.string.rules_problem_no_condition))
    if (actions.isEmpty()) return problem(uiText(Res.string.rules_problem_no_action))
    conditions.forEach { condition -> condition.problem(parseAmount)?.let { return problem(it) } }
    actions.forEach { action -> action.problem()?.let { return problem(it) } }
    val setFields = actions.mapNotNull { it.kind.field }
    if (setFields.size != setFields.toSet().size) return problem(uiText(Res.string.rules_problem_field_set_twice))
    return Result.success(
        buildJsonObject {
            put("stage", stage.wire)
            put("conditionsOp", if (matchAll) "and" else "or")
            put("conditions", buildJsonArray { conditions.forEach { add(it.toWire(parseAmount)) } })
            put("actions", buildJsonArray { actions.forEach { add(it.toWire()) } })
        },
    )
}

/** Just the finished conditions, so a preview can run before the rule's actions are filled in. */
internal fun RuleDraft.toPreviewBody(parseAmount: (String) -> Long?): JsonObject? {
    val ready = conditions.filter { it.problem(parseAmount) == null }
    if (ready.isEmpty()) return null
    return buildJsonObject {
        put("conditionsOp", if (matchAll) "and" else "or")
        put("conditions", buildJsonArray { ready.forEach { add(it.toWire(parseAmount)) } })
    }
}

private fun problem(text: UiText): Result<JsonObject> = Result.failure(RuleDraftProblem(text))

private fun RuleConditionDraft.problem(parseAmount: (String) -> Long?): UiText? {
    val low = signedAmount(amountText, parseAmount)
    val high = signedAmount(amountMaxText, parseAmount)
    val label = uiText(field.label)
    return when {
        field.usesAmount && op == "isbetween" -> {
            when {
                low == null || high == null -> uiText(Res.string.rules_problem_both_amounts, label)
                field == RuleConditionField.AMOUNT && low > high -> uiText(Res.string.rules_problem_lower_amount_first, label)
                else -> null
            }
        }

        field.usesAmount -> {
            if (low == null) uiText(Res.string.rules_problem_amount, label) else null
        }

        field.usesDate && op == "isbetween" -> {
            if (date.isEmpty() || dateTo.isEmpty()) uiText(Res.string.rules_problem_both_dates, label) else null
        }

        field.usesDate -> {
            if (date.isEmpty()) uiText(Res.string.rules_problem_date, label) else null
        }

        field.usesIds -> {
            if (ids.isEmpty()) uiText(field.chooseProblem()) else null
        }

        text.isBlank() -> {
            uiText(Res.string.rules_problem_text, label)
        }

        op == "matches" && runCatching { Regex(text) }.isFailure -> {
            uiText(Res.string.rules_problem_pattern, label)
        }

        else -> {
            null
        }
    }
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
        put("field", field.wire)
        put("op", op)
        when {
            field.usesAmount && op == "isbetween" -> {
                val ends =
                    listOf(amountText, amountMaxText)
                        .map { signedAmount(it, parseAmount)!!.signedFor(field) }
                        .sorted()
                put(
                    "range",
                    buildJsonObject {
                        put("num1", ends.first())
                        put("num2", ends.last())
                    },
                )
            }

            field.usesAmount -> {
                put("amountMinor", signedAmount(amountText, parseAmount)!!.signedFor(field))
            }

            field.usesDate && op == "isbetween" -> {
                val ends = listOf(date, dateTo).sorted()
                put(
                    "range",
                    buildJsonObject {
                        put("num1", ends.first())
                        put("num2", ends.last())
                    },
                )
            }

            field.usesDate -> {
                put("text", date)
            }

            field.usesIds && op in setOf("oneOf", "notOneOf") -> {
                put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
            }

            field.usesIds -> {
                put("text", ids.first())
            }

            else -> {
                put("text", text)
            }
        }
        if (field == RuleConditionField.MONEY_IN) put("inflow", true)
        if (field == RuleConditionField.MONEY_OUT) put("outflow", true)
    }

private fun Long.signedFor(field: RuleConditionField): Long = if (field == RuleConditionField.AMOUNT) this else absoluteValue

private fun RuleActionDraft.toWire(): JsonObject =
    buildJsonObject {
        kind.field?.let { put("field", it) }
        put("op", kind.op)
        when {
            kind == RuleActionKind.SET_CLEARED -> put("cleared", cleared)
            kind.usesId -> put("text", id)
            else -> put("text", text)
        }
    }

/** Keeps the value that still makes sense when the field or operator changes. */
internal fun RuleConditionDraft.withField(next: RuleConditionField): RuleConditionDraft =
    when {
        next == field -> this
        next.usesAmount && field.usesAmount -> copy(field = next)
        else -> RuleConditionDraft(field = next)
    }

internal fun RuleConditionDraft.withOp(next: String): RuleConditionDraft =
    when {
        next == op -> this
        field.usesIds && next in setOf("is", "isNot") -> copy(op = next, ids = ids.take(1))
        else -> copy(op = next)
    }
