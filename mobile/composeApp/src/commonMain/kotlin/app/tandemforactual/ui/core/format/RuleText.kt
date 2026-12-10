package app.tandemforactual.ui.core.format

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.MASKED_NAME
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_bulk_mark_cleared
import app.tandemforactual.ui.generated.resources.budget_undo_set
import app.tandemforactual.ui.generated.resources.rules_action_append_notes_value
import app.tandemforactual.ui.generated.resources.rules_action_link_schedule
import app.tandemforactual.ui.generated.resources.rules_action_mark_not_cleared
import app.tandemforactual.ui.generated.resources.rules_action_prepend_notes_value
import app.tandemforactual.ui.generated.resources.rules_action_set_account_to
import app.tandemforactual.ui.generated.resources.rules_action_set_amount_to
import app.tandemforactual.ui.generated.resources.rules_action_set_category_to
import app.tandemforactual.ui.generated.resources.rules_action_set_imported_payee_to
import app.tandemforactual.ui.generated.resources.rules_action_set_notes_to
import app.tandemforactual.ui.generated.resources.rules_action_set_payee_to
import app.tandemforactual.ui.generated.resources.rules_condition_about
import app.tandemforactual.ui.generated.resources.rules_condition_at_least
import app.tandemforactual.ui.generated.resources.rules_condition_at_most
import app.tandemforactual.ui.generated.resources.rules_condition_between
import app.tandemforactual.ui.generated.resources.rules_condition_contains
import app.tandemforactual.ui.generated.resources.rules_condition_does_not_contain
import app.tandemforactual.ui.generated.resources.rules_condition_is
import app.tandemforactual.ui.generated.resources.rules_condition_is_not
import app.tandemforactual.ui.generated.resources.rules_condition_less_than
import app.tandemforactual.ui.generated.resources.rules_condition_matches
import app.tandemforactual.ui.generated.resources.rules_condition_more_than
import app.tandemforactual.ui.generated.resources.rules_condition_no_value
import app.tandemforactual.ui.generated.resources.rules_condition_not_one_of
import app.tandemforactual.ui.generated.resources.rules_condition_one_of
import app.tandemforactual.ui.generated.resources.rules_condition_other
import app.tandemforactual.ui.generated.resources.rules_every_transaction
import app.tandemforactual.ui.generated.resources.rules_field
import app.tandemforactual.ui.generated.resources.rules_no_actions
import app.tandemforactual.ui.generated.resources.rules_noun_field
import app.tandemforactual.ui.generated.resources.rules_noun_imported_payee
import app.tandemforactual.ui.generated.resources.rules_op_about
import app.tandemforactual.ui.generated.resources.rules_op_at_least
import app.tandemforactual.ui.generated.resources.rules_op_at_most
import app.tandemforactual.ui.generated.resources.rules_op_between
import app.tandemforactual.ui.generated.resources.rules_op_contains
import app.tandemforactual.ui.generated.resources.rules_op_does_not_contain
import app.tandemforactual.ui.generated.resources.rules_op_is
import app.tandemforactual.ui.generated.resources.rules_op_is_not
import app.tandemforactual.ui.generated.resources.rules_op_less_than
import app.tandemforactual.ui.generated.resources.rules_op_matches
import app.tandemforactual.ui.generated.resources.rules_op_more_than
import app.tandemforactual.ui.generated.resources.rules_op_not_one_of
import app.tandemforactual.ui.generated.resources.rules_op_one_of
import app.tandemforactual.ui.generated.resources.rules_runs_first
import app.tandemforactual.ui.generated.resources.rules_runs_last
import app.tandemforactual.ui.generated.resources.schedules_money_in
import app.tandemforactual.ui.generated.resources.schedules_money_out
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.sync_conflict_field_account
import app.tandemforactual.ui.generated.resources.sync_conflict_field_amount
import app.tandemforactual.ui.generated.resources.sync_conflict_field_category
import app.tandemforactual.ui.generated.resources.sync_conflict_field_notes
import app.tandemforactual.ui.generated.resources.sync_conflict_field_payee
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_field_imported_description
import app.tandemforactual.ui.generated.resources.templates_delete_transaction
import app.tandemforactual.ui.generated.resources.transactions_split_transaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

private val ruleFieldLabels =
    mapOf(
        "payee" to Res.string.sync_field_payee,
        "imported_payee" to Res.string.sync_history_field_imported_description,
        "notes" to Res.string.sync_field_notes,
        "account" to Res.string.sync_field_account,
        "category" to Res.string.sync_field_category,
        "amount" to Res.string.sync_field_amount,
    )

private val ruleFieldNouns =
    mapOf(
        "payee" to Res.string.sync_conflict_field_payee,
        "imported_payee" to Res.string.rules_noun_imported_payee,
        "notes" to Res.string.sync_conflict_field_notes,
        "account" to Res.string.sync_conflict_field_account,
        "category" to Res.string.sync_conflict_field_category,
        "amount" to Res.string.sync_conflict_field_amount,
    )

private val ruleSetTemplates =
    mapOf(
        "payee" to Res.string.rules_action_set_payee_to,
        "imported_payee" to Res.string.rules_action_set_imported_payee_to,
        "notes" to Res.string.rules_action_set_notes_to,
        "account" to Res.string.rules_action_set_account_to,
        "category" to Res.string.rules_action_set_category_to,
        "amount" to Res.string.rules_action_set_amount_to,
    )

private val ruleOperators =
    mapOf(
        "is" to (Res.string.rules_op_is to Res.string.rules_condition_is),
        "isNot" to (Res.string.rules_op_is_not to Res.string.rules_condition_is_not),
        "oneOf" to (Res.string.rules_op_one_of to Res.string.rules_condition_one_of),
        "notOneOf" to (Res.string.rules_op_not_one_of to Res.string.rules_condition_not_one_of),
        "contains" to (Res.string.rules_op_contains to Res.string.rules_condition_contains),
        "doesNotContain" to (Res.string.rules_op_does_not_contain to Res.string.rules_condition_does_not_contain),
        "matches" to (Res.string.rules_op_matches to Res.string.rules_condition_matches),
        "isapprox" to (Res.string.rules_op_about to Res.string.rules_condition_about),
        "isbetween" to (Res.string.rules_op_between to Res.string.rules_condition_between),
        "gt" to (Res.string.rules_op_more_than to Res.string.rules_condition_more_than),
        "gte" to (Res.string.rules_op_at_least to Res.string.rules_condition_at_least),
        "lt" to (Res.string.rules_op_less_than to Res.string.rules_condition_less_than),
        "lte" to (Res.string.rules_op_at_most to Res.string.rules_condition_at_most),
    )

private fun plainFieldName(wireField: String?): String? = wireField?.replace('_', ' ')

internal fun ruleFieldLabel(wireField: String?): UiText =
    ruleFieldLabels[wireField]?.let(::uiText)
        ?: plainFieldName(wireField)?.replaceFirstChar { it.uppercase() }?.asUiText()
        ?: uiText(Res.string.rules_field)

/** The field as a noun inside a sentence, such as “payee”. */
internal fun ruleFieldNoun(wireField: String?): UiText =
    ruleFieldNouns[wireField]?.let(::uiText)
        ?: plainFieldName(wireField)?.asUiText()
        ?: uiText(Res.string.rules_noun_field)

internal fun ruleOperatorLabel(op: String): UiText = ruleOperators[op]?.first?.let(::uiText) ?: op.asUiText()

/** Names of accounts, categories, groups and payees by id, keyed by the rule field that refers to them. */
internal fun ruleNamesByField(
    accountRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    categoryGroupRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
): Map<String, Map<String, String>> =
    mapOf(
        "account" to accountRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "category" to categoryRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "category_group" to categoryGroupRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "payee" to payeeRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
    )

private val ruleNameFields = setOf("payee", "imported_payee", "account", "category", "category_group")

/** What Privacy Mode hides in rule text: amounts, and the names rules refer to while names are hidden too. */
internal data class RulePrivacy(
    val hideAmounts: Boolean = false,
    val maskNames: Boolean = false,
)

/** A rule's conditions, actions and stage in words, as the rules list shows it. */
internal data class RuleText(
    val conditions: UiText,
    val actions: UiText,
    val stage: UiText?,
)

internal fun ruleText(
    body: JsonObject?,
    namesByField: Map<String, Map<String, String>>,
    displaySettings: BudgetDisplaySettings?,
    privacy: RulePrivacy = RulePrivacy(),
): RuleText {
    val conditions = (body?.get("conditions") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val actions = (body?.get("actions") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val stage =
        when (body?.stringValue("stage")) {
            "pre" -> uiText(Res.string.rules_runs_first)
            "post" -> uiText(Res.string.rules_runs_last)
            else -> null
        }
    val values = RuleValueText(namesByField, displaySettings, privacy)
    return RuleText(ruleConditionSummary(conditions, values), ruleActionSummary(actions, values), stage)
}

/** A condition or action value in words: names for ids, money for amounts, each hidden as [privacy] asks. */
internal class RuleValueText(
    private val namesByField: Map<String, Map<String, String>>,
    private val displaySettings: BudgetDisplaySettings?,
    private val privacy: RulePrivacy = RulePrivacy(),
) {
    fun text(
        wireField: String?,
        raw: JsonElement?,
    ): UiText? =
        when (raw) {
            is JsonArray -> raw.mapNotNull { primitive(wireField, it as? JsonPrimitive) }.joinToString(", ").asUiText()
            is JsonPrimitive -> primitive(wireField, raw)?.asUiText()
            is JsonObject -> range(wireField, raw)
            else -> null
        }

    private fun primitive(
        wireField: String?,
        raw: JsonPrimitive?,
    ): String? {
        val content = raw?.contentOrNull ?: return null
        val amount = raw.longOrNull?.takeIf { wireField == "amount" }
        return when {
            amount != null && privacy.hideAmounts -> HIDDEN_AMOUNT
            amount != null -> formatCurrency(amount, displaySettings)
            privacy.maskNames && wireField in ruleNameFields -> MASKED_NAME
            else -> namesByField[wireField]?.get(content) ?: content
        }
    }

    private fun range(
        wireField: String?,
        raw: JsonObject,
    ): UiText? {
        val low = primitive(wireField, raw["num1"] as? JsonPrimitive) ?: return null
        val high = primitive(wireField, raw["num2"] as? JsonPrimitive) ?: return null
        return uiText(Res.string.session_list_and, low, high)
    }
}

/** Joins parts with a middle dot, the way the rules list separates conditions and actions. */
private fun List<UiText>.joinedWithDots(): UiText? = reduceOrNull { joined, next -> uiText(Res.string.session_dot_pair, joined, next) }

internal fun ruleConditionSummary(
    conditions: List<JsonObject>,
    values: RuleValueText,
): UiText =
    conditions
        .map { condition ->
            val wireField = condition.stringValue("field")
            val options = condition["options"] as? JsonObject
            val field =
                when {
                    wireField == "amount" && options?.stringValue("outflow") == "true" -> uiText(Res.string.schedules_money_out)
                    wireField == "amount" && options?.stringValue("inflow") == "true" -> uiText(Res.string.schedules_money_in)
                    else -> ruleFieldLabel(wireField)
                }
            ruleCondition(field, condition.stringValue("op") ?: "is", values.text(wireField, condition["value"]))
        }.joinedWithDots() ?: uiText(Res.string.rules_every_transaction)

private fun ruleCondition(
    field: UiText,
    op: String,
    value: UiText?,
): UiText {
    val template = ruleOperators[op]?.second
    return when {
        value == null -> uiText(Res.string.rules_condition_no_value, field, ruleOperatorLabel(op))
        template != null -> uiText(template, field, value)
        else -> uiText(Res.string.rules_condition_other, field, op, value)
    }
}

internal fun ruleActionSummary(
    actions: List<JsonObject>,
    values: RuleValueText,
): UiText =
    actions
        .map { action ->
            val wireField = action.stringValue("field")
            val value = values.text(wireField, action["value"] as? JsonPrimitive) ?: "".asUiText()
            when (action.stringValue("op")) {
                "append-notes" -> uiText(Res.string.rules_action_append_notes_value, value)
                "prepend-notes" -> uiText(Res.string.rules_action_prepend_notes_value, value)
                "delete-transaction" -> uiText(Res.string.templates_delete_transaction)
                "link-schedule" -> uiText(Res.string.rules_action_link_schedule)
                "set-split-amount" -> uiText(Res.string.transactions_split_transaction)
                else -> setAction(wireField, value)
            }
        }.joinedWithDots() ?: uiText(Res.string.rules_no_actions)

private fun setAction(
    wireField: String?,
    value: UiText,
): UiText {
    val template = ruleSetTemplates[wireField]
    return when {
        wireField == "cleared" && value == "true".asUiText() -> uiText(Res.string.activity_bulk_mark_cleared)
        wireField == "cleared" -> uiText(Res.string.rules_action_mark_not_cleared)
        template != null -> uiText(template, value)
        else -> uiText(Res.string.budget_undo_set, ruleFieldNoun(wireField), value)
    }
}
