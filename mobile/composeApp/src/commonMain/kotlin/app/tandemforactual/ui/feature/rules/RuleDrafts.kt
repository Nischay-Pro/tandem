package app.tandemforactual.ui.feature.rules
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_GROUP_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.APPEND_NOTES_ACTION
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CONTAINS_OPERATOR
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DEFAULT_STAGE
import app.tandemforactual.ui.core.DOES_NOT_CONTAIN_OPERATOR
import app.tandemforactual.ui.core.GTE_OPERATOR
import app.tandemforactual.ui.core.GT_OPERATOR
import app.tandemforactual.ui.core.HAS_ANY_TAG_OPERATOR
import app.tandemforactual.ui.core.HAS_NONE_OF_TAGS_OPERATOR
import app.tandemforactual.ui.core.HAS_TAGS_OPERATOR
import app.tandemforactual.ui.core.IMPORTED_PAYEE_COLUMN
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_NOT_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.LTE_OPERATOR
import app.tandemforactual.ui.core.LT_OPERATOR
import app.tandemforactual.ui.core.MATCHES_OPERATOR
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOT_ONE_OF_OPERATOR
import app.tandemforactual.ui.core.OFF_BUDGET_OPERATOR
import app.tandemforactual.ui.core.ONE_OF_OPERATOR
import app.tandemforactual.ui.core.ON_BUDGET_OPERATOR
import app.tandemforactual.ui.core.OPTIONS_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.POST_STAGE
import app.tandemforactual.ui.core.PREPEND_NOTES_ACTION
import app.tandemforactual.ui.core.PRE_STAGE
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.SET_OPERATOR
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_group
import app.tandemforactual.ui.generated.resources.activity_bulk_set_category
import app.tandemforactual.ui.generated.resources.activity_bulk_set_payee
import app.tandemforactual.ui.generated.resources.rules_action_append_notes
import app.tandemforactual.ui.generated.resources.rules_action_prepend_notes
import app.tandemforactual.ui.generated.resources.rules_action_set_account
import app.tandemforactual.ui.generated.resources.rules_action_set_cleared
import app.tandemforactual.ui.generated.resources.rules_action_set_notes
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.StringResource

internal enum class RuleConditionField(
    val wire: String,
    val label: StringResource,
    val ops: List<String>,
) {
    PAYEE(PAYEE_FIELD, Res.string.sync_field_payee, ID_OPS),
    IMPORTED_PAYEE(IMPORTED_PAYEE_COLUMN, Res.string.sync_history_field_imported_description, TEXT_OPS + LIST_OPS),
    NOTES(NOTES_FIELD, Res.string.sync_field_notes, TEXT_OPS + TAG_OPS),
    ACCOUNT(ACCOUNT_FIELD, Res.string.sync_field_account, ID_OPS + BUDGET_OPS),
    CATEGORY(CATEGORY_FIELD, Res.string.sync_field_category, ID_OPS),
    ACCOUNT_GROUP(ACCOUNT_GROUP_FIELD, Res.string.accounts_group, ID_OPS),
    AMOUNT(AMOUNT_FIELD, Res.string.sync_field_amount, AMOUNT_OPS),
    MONEY_OUT(AMOUNT_FIELD, Res.string.schedules_money_out, AMOUNT_OPS),
    MONEY_IN(AMOUNT_FIELD, Res.string.schedules_money_in, AMOUNT_OPS),
    DATE(DATE_FIELD, Res.string.sync_field_date, DATE_OPS),
    ;

    val usesIds: Boolean get() = this in setOf(PAYEE, ACCOUNT, CATEGORY, ACCOUNT_GROUP)
    val usesAmount: Boolean get() = ops === AMOUNT_OPS
    val usesDate: Boolean get() = ops === DATE_OPS

    /** Whether the server's Actual knows this field. */
    fun offeredOn(release: ActualRelease): Boolean = this != ACCOUNT_GROUP || release.groupAndTagConditions

    /** The comparisons the server's Actual accepts. */
    fun ops(release: ActualRelease): List<String> =
        ops.filter { op ->
            when (op) {
                IS_BETWEEN_OPERATOR -> !usesDate || release.dateRanges
                HAS_NONE_OF_TAGS_OPERATOR -> release.groupAndTagConditions
                else -> true
            }
        }
}

/** Actual's list comparisons: one of several ids, or for text, one of several texts. */
internal val LIST_OPS = listOf(ONE_OF_OPERATOR, NOT_ONE_OF_OPERATOR)

/** Actual's account comparisons that look at the account's budget and take no value. */
internal val BUDGET_OPS = listOf(ON_BUDGET_OPERATOR, OFF_BUDGET_OPERATOR)
private val TAG_OPS = listOf(HAS_TAGS_OPERATOR, HAS_ANY_TAG_OPERATOR, HAS_NONE_OF_TAGS_OPERATOR)
private val ID_OPS = listOf(IS_OPERATOR, IS_NOT_OPERATOR) + LIST_OPS
private val TEXT_OPS = listOf(IS_OPERATOR, IS_NOT_OPERATOR, CONTAINS_OPERATOR, DOES_NOT_CONTAIN_OPERATOR, MATCHES_OPERATOR)
private val AMOUNT_OPS = listOf(IS_OPERATOR, ISAPPROX_OPERATOR, IS_BETWEEN_OPERATOR, GT_OPERATOR, GTE_OPERATOR, LT_OPERATOR, LTE_OPERATOR)
private val DATE_OPS = listOf(IS_OPERATOR, ISAPPROX_OPERATOR, IS_BETWEEN_OPERATOR, GT_OPERATOR, GTE_OPERATOR, LT_OPERATOR, LTE_OPERATOR)

internal enum class RuleActionKind(
    val label: StringResource,
    val field: String?,
    val op: String,
) {
    SET_CATEGORY(Res.string.activity_bulk_set_category, CATEGORY_FIELD, SET_OPERATOR),
    SET_PAYEE(Res.string.activity_bulk_set_payee, PAYEE_FIELD, SET_OPERATOR),
    SET_ACCOUNT(Res.string.rules_action_set_account, ACCOUNT_FIELD, SET_OPERATOR),
    SET_NOTES(Res.string.rules_action_set_notes, NOTES_FIELD, SET_OPERATOR),
    PREPEND_NOTES(Res.string.rules_action_prepend_notes, null, PREPEND_NOTES_ACTION),
    APPEND_NOTES(Res.string.rules_action_append_notes, null, APPEND_NOTES_ACTION),
    SET_CLEARED(Res.string.rules_action_set_cleared, CLEARED_FIELD, SET_OPERATOR),
    ;

    val usesId: Boolean get() = this.field in setOf(CATEGORY_FIELD, PAYEE_FIELD, ACCOUNT_FIELD)
}

internal enum class RuleStage(
    val wire: String,
    val label: StringResource,
    val detail: StringResource,
) {
    PRE(PRE_STAGE, Res.string.rules_stage_first, Res.string.rules_stage_first_detail),
    DEFAULT(DEFAULT_STAGE, Res.string.rules_stage_normal, Res.string.rules_stage_normal_detail),
    POST(POST_STAGE, Res.string.rules_stage_last, Res.string.rules_stage_last_detail),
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

internal fun JsonObject.toActionDraft(): RuleActionDraft? {
    val op = (this[OP_FIELD] as? JsonPrimitive)?.contentOrNull
    val field = (this[RULE_FIELD_KEY] as? JsonPrimitive)?.contentOrNull
    val kind = RuleActionKind.entries.firstOrNull { op != null && it.op == op && it.field == (if (op == SET_OPERATOR) field else null) }
    val value = this[VALUE_FIELD] as? JsonPrimitive
    return if (this[OPTIONS_FIELD] != null || kind == null || value == null) null else actionDraft(kind, value)
}

private fun actionDraft(
    kind: RuleActionKind,
    value: JsonPrimitive,
): RuleActionDraft? {
    val text = value.takeIf { it.isString }?.contentOrNull
    return when {
        kind == RuleActionKind.SET_CLEARED -> value.booleanOrNull?.let { RuleActionDraft(kind, cleared = it) }
        text == null -> null
        kind.usesId -> RuleActionDraft(kind, id = text)
        else -> RuleActionDraft(kind, text = text)
    }
}

internal data class RuleDraft(
    val stage: RuleStage = RuleStage.DEFAULT,
    val matchAll: Boolean = true,
    val conditions: List<RuleConditionDraft> = listOf(RuleConditionDraft()),
    val actions: List<RuleActionDraft> = listOf(RuleActionDraft()),
)

/** The texts of a text "is one of" condition, typed one per line, without blank lines. */
internal val RuleConditionDraft.textList: List<String> get() = text.lines().map(String::trim).filter(String::isNotEmpty)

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
        field.usesIds && next in setOf(IS_OPERATOR, IS_NOT_OPERATOR) -> copy(op = next, ids = ids.take(1))
        !field.usesIds && op in LIST_OPS && next !in LIST_OPS -> copy(op = next, text = text.lineSequence().first())
        else -> copy(op = next)
    }
