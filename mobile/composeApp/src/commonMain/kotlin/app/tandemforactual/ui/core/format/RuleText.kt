package app.tandemforactual.ui.core.format

import app.tandemforactual.data.actual.noteTagMatches
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_GROUP_FIELD
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.APPEND_NOTES_ACTION
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CONDITIONS_FIELD
import app.tandemforactual.ui.core.CONDITIONS_OP_FIELD
import app.tandemforactual.ui.core.CONTAINS_OPERATOR
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DOES_NOT_CONTAIN_OPERATOR
import app.tandemforactual.ui.core.GTE_OPERATOR
import app.tandemforactual.ui.core.GT_OPERATOR
import app.tandemforactual.ui.core.HAS_ANY_TAG_OPERATOR
import app.tandemforactual.ui.core.HAS_NONE_OF_TAGS_OPERATOR
import app.tandemforactual.ui.core.HAS_TAGS_OPERATOR
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.IMPORTED_PAYEE_COLUMN
import app.tandemforactual.ui.core.INFLOW_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_NOT_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.LINK_SCHEDULE_ACTION
import app.tandemforactual.ui.core.LTE_OPERATOR
import app.tandemforactual.ui.core.LT_OPERATOR
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.MATCHES_OPERATOR
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOT_ONE_OF_OPERATOR
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.OFF_BUDGET_OPERATOR
import app.tandemforactual.ui.core.ONE_OF_OPERATOR
import app.tandemforactual.ui.core.ON_BUDGET_OPERATOR
import app.tandemforactual.ui.core.OPTIONS_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.OR_CONDITIONS_OP
import app.tandemforactual.ui.core.OUTFLOW_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.POST_STAGE
import app.tandemforactual.ui.core.PREPEND_NOTES_ACTION
import app.tandemforactual.ui.core.PRE_STAGE
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.STAGE_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_group
import app.tandemforactual.ui.generated.resources.activity_bulk_mark_cleared
import app.tandemforactual.ui.generated.resources.budget_undo_set
import app.tandemforactual.ui.generated.resources.rules_action_append_notes_value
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
import app.tandemforactual.ui.generated.resources.rules_condition_has_any_tag
import app.tandemforactual.ui.generated.resources.rules_condition_has_none_of_tags
import app.tandemforactual.ui.generated.resources.rules_condition_has_tags
import app.tandemforactual.ui.generated.resources.rules_condition_is
import app.tandemforactual.ui.generated.resources.rules_condition_is_not
import app.tandemforactual.ui.generated.resources.rules_condition_less_than
import app.tandemforactual.ui.generated.resources.rules_condition_matches
import app.tandemforactual.ui.generated.resources.rules_condition_more_than
import app.tandemforactual.ui.generated.resources.rules_condition_no_value
import app.tandemforactual.ui.generated.resources.rules_condition_not_one_of
import app.tandemforactual.ui.generated.resources.rules_condition_off_budget
import app.tandemforactual.ui.generated.resources.rules_condition_on_budget
import app.tandemforactual.ui.generated.resources.rules_condition_one_of
import app.tandemforactual.ui.generated.resources.rules_condition_other
import app.tandemforactual.ui.generated.resources.rules_every_transaction
import app.tandemforactual.ui.generated.resources.rules_field
import app.tandemforactual.ui.generated.resources.rules_no_actions
import app.tandemforactual.ui.generated.resources.rules_noun_account_group
import app.tandemforactual.ui.generated.resources.rules_noun_field
import app.tandemforactual.ui.generated.resources.rules_noun_imported_payee
import app.tandemforactual.ui.generated.resources.rules_op_about
import app.tandemforactual.ui.generated.resources.rules_op_at_least
import app.tandemforactual.ui.generated.resources.rules_op_at_most
import app.tandemforactual.ui.generated.resources.rules_op_between
import app.tandemforactual.ui.generated.resources.rules_op_contains
import app.tandemforactual.ui.generated.resources.rules_op_does_not_contain
import app.tandemforactual.ui.generated.resources.rules_op_has_any_tag
import app.tandemforactual.ui.generated.resources.rules_op_has_none_of_tags
import app.tandemforactual.ui.generated.resources.rules_op_has_tags
import app.tandemforactual.ui.generated.resources.rules_op_is
import app.tandemforactual.ui.generated.resources.rules_op_is_not
import app.tandemforactual.ui.generated.resources.rules_op_less_than
import app.tandemforactual.ui.generated.resources.rules_op_matches
import app.tandemforactual.ui.generated.resources.rules_op_more_than
import app.tandemforactual.ui.generated.resources.rules_op_not_one_of
import app.tandemforactual.ui.generated.resources.rules_op_off_budget
import app.tandemforactual.ui.generated.resources.rules_op_on_budget
import app.tandemforactual.ui.generated.resources.rules_op_one_of
import app.tandemforactual.ui.generated.resources.rules_runs_first
import app.tandemforactual.ui.generated.resources.rules_runs_last
import app.tandemforactual.ui.generated.resources.rules_value_empty
import app.tandemforactual.ui.generated.resources.schedules_money_in
import app.tandemforactual.ui.generated.resources.schedules_money_out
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val ruleFieldLabels =
    mapOf(
        PAYEE_FIELD to Res.string.sync_field_payee,
        IMPORTED_PAYEE_COLUMN to Res.string.sync_history_field_imported_description,
        NOTES_FIELD to Res.string.sync_field_notes,
        ACCOUNT_FIELD to Res.string.sync_field_account,
        CATEGORY_FIELD to Res.string.sync_field_category,
        ACCOUNT_GROUP_FIELD to Res.string.accounts_group,
        AMOUNT_FIELD to Res.string.sync_field_amount,
    )

private val ruleFieldNouns =
    mapOf(
        PAYEE_FIELD to Res.string.sync_conflict_field_payee,
        IMPORTED_PAYEE_COLUMN to Res.string.rules_noun_imported_payee,
        NOTES_FIELD to Res.string.sync_conflict_field_notes,
        ACCOUNT_FIELD to Res.string.sync_conflict_field_account,
        CATEGORY_FIELD to Res.string.sync_conflict_field_category,
        ACCOUNT_GROUP_FIELD to Res.string.rules_noun_account_group,
        AMOUNT_FIELD to Res.string.sync_conflict_field_amount,
    )

private val ruleSetTemplates =
    mapOf(
        PAYEE_FIELD to Res.string.rules_action_set_payee_to,
        IMPORTED_PAYEE_COLUMN to Res.string.rules_action_set_imported_payee_to,
        NOTES_FIELD to Res.string.rules_action_set_notes_to,
        ACCOUNT_FIELD to Res.string.rules_action_set_account_to,
        CATEGORY_FIELD to Res.string.rules_action_set_category_to,
        AMOUNT_FIELD to Res.string.rules_action_set_amount_to,
    )

private val ruleOperators =
    mapOf(
        IS_OPERATOR to (Res.string.rules_op_is to Res.string.rules_condition_is),
        IS_NOT_OPERATOR to (Res.string.rules_op_is_not to Res.string.rules_condition_is_not),
        ONE_OF_OPERATOR to (Res.string.rules_op_one_of to Res.string.rules_condition_one_of),
        NOT_ONE_OF_OPERATOR to (Res.string.rules_op_not_one_of to Res.string.rules_condition_not_one_of),
        CONTAINS_OPERATOR to (Res.string.rules_op_contains to Res.string.rules_condition_contains),
        DOES_NOT_CONTAIN_OPERATOR to (Res.string.rules_op_does_not_contain to Res.string.rules_condition_does_not_contain),
        MATCHES_OPERATOR to (Res.string.rules_op_matches to Res.string.rules_condition_matches),
        ISAPPROX_OPERATOR to (Res.string.rules_op_about to Res.string.rules_condition_about),
        IS_BETWEEN_OPERATOR to (Res.string.rules_op_between to Res.string.rules_condition_between),
        GT_OPERATOR to (Res.string.rules_op_more_than to Res.string.rules_condition_more_than),
        GTE_OPERATOR to (Res.string.rules_op_at_least to Res.string.rules_condition_at_least),
        LT_OPERATOR to (Res.string.rules_op_less_than to Res.string.rules_condition_less_than),
        LTE_OPERATOR to (Res.string.rules_op_at_most to Res.string.rules_condition_at_most),
        HAS_TAGS_OPERATOR to (Res.string.rules_op_has_tags to Res.string.rules_condition_has_tags),
        HAS_ANY_TAG_OPERATOR to (Res.string.rules_op_has_any_tag to Res.string.rules_condition_has_any_tag),
        HAS_NONE_OF_TAGS_OPERATOR to (Res.string.rules_op_has_none_of_tags to Res.string.rules_condition_has_none_of_tags),
        ON_BUDGET_OPERATOR to (Res.string.rules_op_on_budget to Res.string.rules_condition_on_budget),
        OFF_BUDGET_OPERATOR to (Res.string.rules_op_off_budget to Res.string.rules_condition_off_budget),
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
    scheduleRecords: List<BudgetRecordEntity> = emptyList(),
    accountGroupRecords: List<BudgetRecordEntity> = emptyList(),
): Map<String, Map<String, String>> =
    mapOf(
        ACCOUNT_FIELD to accountRecords.namesById(),
        CATEGORY_FIELD to categoryRecords.namesById(),
        "category_group" to categoryGroupRecords.namesById(),
        PAYEE_FIELD to payeeRecords.namesById(),
        SCHEDULE_FIELD to scheduleRecords.namesById(),
        ACCOUNT_GROUP_FIELD to accountGroupRecords.namesById(),
    )

private fun List<BudgetRecordEntity>.namesById(): Map<String, String> =
    mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap()

private val ruleNameFields =
    setOf(PAYEE_FIELD, IMPORTED_PAYEE_COLUMN, ACCOUNT_FIELD, CATEGORY_FIELD, "category_group", ACCOUNT_GROUP_FIELD, SCHEDULE_FIELD)

/** What Privacy Mode hides in rule text: amounts, and the names rules refer to while names are hidden too. */
internal data class RulePrivacy(
    val hideAmounts: Boolean = false,
    val maskNames: Boolean = false,
    /** Tags that stay readable while names are hidden: shared bill members'. */
    val shownTags: Set<String> = emptySet(),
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
    val conditions = (body?.get(CONDITIONS_FIELD) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val actions = (body?.get(ACTIONS_FIELD) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val stage =
        when (body?.stringValue(STAGE_FIELD)) {
            PRE_STAGE -> uiText(Res.string.rules_runs_first)
            POST_STAGE -> uiText(Res.string.rules_runs_last)
            else -> null
        }
    val values = RuleValueText(namesByField, displaySettings, privacy)
    val anyMatch = body?.stringValue(CONDITIONS_OP_FIELD) == OR_CONDITIONS_OP
    return RuleText(ruleConditionSummary(conditions, values, anyMatch), ruleActionSummary(actions, values), stage)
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
        when {
            raw is JsonArray -> raw.mapNotNull { primitive(wireField, it as? JsonPrimitive)?.asUiText() }.joinedWithOr()
            wireField == DATE_FIELD && raw is JsonObject -> scheduleRepeatLabel(raw.toString())
            wireField == DATE_FIELD && raw is JsonPrimitive -> raw.contentOrNull?.let { formatLiveDate(it).asUiText() }
            raw is JsonPrimitive -> primitive(wireField, raw)?.asUiText()
            raw is JsonObject -> range(wireField, raw)
            else -> null
        }

    /** Text a rule adds to notes: while names are hidden, so is every tag but a shared bill member's. */
    fun noteText(raw: JsonElement?): UiText {
        val text = (raw as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (!privacy.maskNames) return text.asUiText()
        return noteTagMatches(text)
            .toList()
            .asReversed()
            .fold(text) { note, tag ->
                if (tag.groupValues[1] in privacy.shownTags) note else note.replaceRange(tag.range, "#$MASKED_NAME")
            }.asUiText()
    }

    private fun primitive(
        wireField: String?,
        raw: JsonPrimitive?,
    ): String? {
        val content = raw?.contentOrNull ?: return null
        val amount = raw.longOrNull?.takeIf { wireField == AMOUNT_FIELD }
        return when {
            amount != null && privacy.hideAmounts -> HIDDEN_AMOUNT
            amount != null -> formatCurrency(amount, displaySettings)
            privacy.maskNames && wireField in ruleNameFields -> MASKED_NAME
            else -> namesByField[wireField]?.get(content) ?: content.takeIf { wireField != SCHEDULE_FIELD }
        }
    }

    private fun range(
        wireField: String?,
        raw: JsonObject,
    ): UiText? {
        val low = primitive(wireField, raw[NUM1_FIELD] as? JsonPrimitive) ?: return null
        val high = primitive(wireField, raw[NUM2_FIELD] as? JsonPrimitive) ?: return null
        return uiText(Res.string.session_list_and, low, high)
    }
}

internal fun ruleConditionSummary(
    conditions: List<JsonObject>,
    values: RuleValueText,
    anyMatch: Boolean = false,
): UiText =
    (if (anyMatch) conditions.asOneOf() else conditions)
        .map { condition ->
            val wireField = condition.stringValue(RULE_FIELD_KEY)
            val options = condition[OPTIONS_FIELD] as? JsonObject
            val field =
                when {
                    wireField == AMOUNT_FIELD && options
                        ?.stringValue(
                            OUTFLOW_FIELD,
                        )?.toBooleanStrictOrNull() == true -> uiText(Res.string.schedules_money_out)

                    wireField == AMOUNT_FIELD && options
                        ?.stringValue(
                            INFLOW_FIELD,
                        )?.toBooleanStrictOrNull() == true -> uiText(Res.string.schedules_money_in)

                    else -> ruleFieldLabel(wireField)
                }
            val raw = condition[VALUE_FIELD]
            ruleCondition(
                field,
                condition.stringValue(OP_FIELD) ?: IS_OPERATOR,
                values.text(wireField, raw),
                raw == null || raw is JsonNull,
            )
        }.let { if (anyMatch) it.joinedWithOrs() else it.joinedWithDots() } ?: uiText(Res.string.rules_every_transaction)

private val NULLABLE_OPERATORS = setOf(IS_OPERATOR, IS_NOT_OPERATOR)

private fun ruleCondition(
    field: UiText,
    op: String,
    value: UiText?,
    valueIsEmpty: Boolean,
): UiText {
    val template = ruleOperators[op]?.second
    return when {
        value == null && valueIsEmpty && template != null && op in NULLABLE_OPERATORS -> {
            uiText(
                template,
                field,
                uiText(Res.string.rules_value_empty),
            )
        }

        value == null -> {
            uiText(Res.string.rules_condition_no_value, field, ruleOperatorLabel(op))
        }

        template != null -> {
            uiText(template, field, value)
        }

        else -> {
            uiText(Res.string.rules_condition_other, field, op, value)
        }
    }
}

internal fun ruleActionSummary(
    actions: List<JsonObject>,
    values: RuleValueText,
): UiText =
    actions
        .map { action ->
            val wireField = action.stringValue(RULE_FIELD_KEY)
            val value = values.text(wireField, action[VALUE_FIELD] as? JsonPrimitive) ?: "".asUiText()
            when (action.stringValue(OP_FIELD)) {
                APPEND_NOTES_ACTION -> uiText(Res.string.rules_action_append_notes_value, values.noteText(action[VALUE_FIELD]))
                PREPEND_NOTES_ACTION -> uiText(Res.string.rules_action_prepend_notes_value, values.noteText(action[VALUE_FIELD]))
                "delete-transaction" -> uiText(Res.string.templates_delete_transaction)
                LINK_SCHEDULE_ACTION -> linkSchedule(values.text(SCHEDULE_FIELD, action[VALUE_FIELD] as? JsonPrimitive))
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
        wireField == CLEARED_FIELD && value == true.toString().asUiText() -> uiText(Res.string.activity_bulk_mark_cleared)
        wireField == CLEARED_FIELD -> uiText(Res.string.rules_action_mark_not_cleared)
        template != null -> uiText(template, value)
        else -> uiText(Res.string.budget_undo_set, ruleFieldNoun(wireField), value)
    }
}
