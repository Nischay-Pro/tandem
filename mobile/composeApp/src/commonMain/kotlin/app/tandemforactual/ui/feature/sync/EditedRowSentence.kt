package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.ui.core.ACCOUNT_NOTE_PREFIX
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.ACTIVE_COLUMN
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AND_CONDITIONS_OP
import app.tandemforactual.ui.core.BASE_NEXT_DATE_COLUMN
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.BUDGET_NOTE_PREFIX
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.COLOR_COLUMN
import app.tandemforactual.ui.core.COMPLETED_COLUMN
import app.tandemforactual.ui.core.CONDITIONS_FIELD
import app.tandemforactual.ui.core.CONDITIONS_OP_COLUMN
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DESCRIPTION_FIELD
import app.tandemforactual.ui.core.FAVORITE_COLUMN
import app.tandemforactual.ui.core.GOAL_DEF_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.LEARN_CATEGORIES_COLUMN
import app.tandemforactual.ui.core.LOCAL_NEXT_DATE_COLUMN
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NEXT_DATE_COLUMN
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.POSTS_TRANSACTION_COLUMN
import app.tandemforactual.ui.core.POST_STAGE
import app.tandemforactual.ui.core.PRE_STAGE
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SCHEDULES_NEXT_DATE_TABLE
import app.tandemforactual.ui.core.STAGE_FIELD
import app.tandemforactual.ui.core.TAGS_TABLE
import app.tandemforactual.ui.core.TAG_COLUMN
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_all_match
import app.tandemforactual.ui.generated.resources.rules_any_match
import app.tandemforactual.ui.generated.resources.rules_stage_first
import app.tandemforactual.ui.generated.resources.rules_stage_last
import app.tandemforactual.ui.generated.resources.rules_stage_normal
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_pair
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_cleared
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_a_category
import app.tandemforactual.ui.generated.resources.sync_history_budget_changed
import app.tandemforactual.ui.generated.resources.sync_history_budget_set
import app.tandemforactual.ui.generated.resources.sync_history_budget_subject
import app.tandemforactual.ui.generated.resources.sync_history_changed_on
import app.tandemforactual.ui.generated.resources.sync_history_edited
import app.tandemforactual.ui.generated.resources.sync_history_field_actions
import app.tandemforactual.ui.generated.resources.sync_history_field_active
import app.tandemforactual.ui.generated.resources.sync_history_field_budgeted
import app.tandemforactual.ui.generated.resources.sync_history_field_carryover
import app.tandemforactual.ui.generated.resources.sync_history_field_cat_group
import app.tandemforactual.ui.generated.resources.sync_history_field_closed
import app.tandemforactual.ui.generated.resources.sync_history_field_completed
import app.tandemforactual.ui.generated.resources.sync_history_field_conditions
import app.tandemforactual.ui.generated.resources.sync_history_field_conditions_op
import app.tandemforactual.ui.generated.resources.sync_history_field_favorite
import app.tandemforactual.ui.generated.resources.sync_history_field_goal
import app.tandemforactual.ui.generated.resources.sync_history_field_goal_def
import app.tandemforactual.ui.generated.resources.sync_history_field_hidden
import app.tandemforactual.ui.generated.resources.sync_history_field_imported_description
import app.tandemforactual.ui.generated.resources.sync_history_field_is_income
import app.tandemforactual.ui.generated.resources.sync_history_field_learn_categories
import app.tandemforactual.ui.generated.resources.sync_history_field_name
import app.tandemforactual.ui.generated.resources.sync_history_field_next_date
import app.tandemforactual.ui.generated.resources.sync_history_field_offbudget
import app.tandemforactual.ui.generated.resources.sync_history_field_posts_transaction
import app.tandemforactual.ui.generated.resources.sync_history_field_reconciled
import app.tandemforactual.ui.generated.resources.sync_history_field_stage
import app.tandemforactual.ui.generated.resources.sync_history_field_tombstone
import app.tandemforactual.ui.generated.resources.sync_history_field_transfer_acct
import app.tandemforactual.ui.generated.resources.sync_history_fields_list_more
import app.tandemforactual.ui.generated.resources.sync_history_next_date_moved
import app.tandemforactual.ui.generated.resources.sync_history_next_date_moved_a
import app.tandemforactual.ui.generated.resources.sync_history_note_changed
import app.tandemforactual.ui.generated.resources.sync_history_note_changed_a
import app.tandemforactual.ui.generated.resources.sync_history_note_month
import app.tandemforactual.ui.generated.resources.sync_history_value_updated
import app.tandemforactual.ui.generated.resources.tags_color
import app.tandemforactual.ui.generated.resources.tags_description
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The title of an edit to one row, as a plain sentence: a category's budget for a month with its amounts, a note with
 * what it belongs to, and anything else with the fields that changed in words.
 */
internal class EditedRowSentence(
    private val names: Map<String, String>,
    private val money: (Long) -> String,
) {
    /** [subject] names the row and [noun] says what it is when it has no name. */
    @Composable
    fun title(
        row: RowChange,
        subject: String?,
        noun: String,
    ): String =
        when (row.dataset) {
            in BUDGET_AMOUNT_DATASETS -> budgetAmount(row)
            NOTES_FIELD -> note(row.row)
            SCHEDULES_NEXT_DATE_TABLE -> nextDate(row, subject) ?: changedFields(row, subject, noun)
            else -> changedFields(row, subject, noun)
        }

    /** A column's name in words; null for one that means nothing to people, such as an internal id, which stays hidden. */
    @Composable
    fun label(
        column: String,
        dataset: String,
    ): String? =
        when {
            dataset in BUDGET_AMOUNT_DATASETS && column == AMOUNT_FIELD -> Res.string.sync_history_field_budgeted
            dataset == TAGS_TABLE -> tagLabels[column]
            else -> columnLabels[column]
        }?.let { stringResource(it) }

    /** [label] in a change to several rows, where a budget's fields say which category and month they belong to. */
    @Composable
    fun labelInSet(
        column: String,
        row: RowChange,
    ): String? {
        if (row.dataset !in BUDGET_AMOUNT_DATASETS) return label(column, row.dataset)
        if (column in BUDGET_KEY_COLUMNS) return null
        val field = label(column, row.dataset) ?: return null
        val subject = budgetSubject(row)
        return if (column in BUDGET_AMOUNT_COLUMNS) subject else stringResource(Res.string.session_dot_pair, subject, field)
    }

    /** Rule settings in the words the rule editor uses; null for any other value. */
    @Composable
    fun ruleValue(
        column: String,
        value: CrdtValue,
    ): String? {
        val text = (value as? CrdtValue.Text)?.value
        return when (column) {
            STAGE_FIELD -> {
                stringResource(stageLabels[text] ?: Res.string.rules_stage_normal)
            }

            CONDITIONS_OP_COLUMN -> {
                stringResource(if (text == AND_CONDITIONS_OP) Res.string.rules_all_match else Res.string.rules_any_match)
            }

            in STRUCTURED_COLUMNS -> {
                stringResource(Res.string.sync_history_value_updated)
            }

            else -> {
                null
            }
        }
    }

    @Composable
    private fun changedFields(
        row: RowChange,
        subject: String?,
        noun: String,
    ): String {
        val fields = row.fields.mapNotNull { label(it.column, row.dataset)?.lowercase() }.distinct()
        val changed =
            when (fields.size) {
                0 -> null
                1 -> fields[0]
                2 -> stringResource(Res.string.sync_conflict_fields_pair, fields[0], fields[1])
                else -> stringResource(Res.string.sync_history_fields_list_more, fields[0], fields[1])
            }
        val what = subject ?: noun
        return if (changed == null) {
            stringResource(Res.string.sync_history_edited, what)
        } else {
            stringResource(Res.string.sync_history_changed_on, changed, what)
        }
    }

    /** “Changed Groceries in December 2026 from $40.00 to $45.00”, or “Set … to …” when the earlier amount isn't known. */
    @Composable
    private fun budgetAmount(row: RowChange): String {
        val subject = budgetSubject(row)
        val amount =
            row.fields
                .filter { it.column !in BUDGET_KEY_COLUMNS }
                .singleOrNull()
                ?.takeIf { it.column in BUDGET_AMOUNT_COLUMNS }
        val after = amount?.after?.minorUnits()
        val before = amount?.before?.minorUnits()
        return when {
            after == null -> changedFields(row, subject, subject)
            before == null -> stringResource(Res.string.sync_history_budget_set, subject, money(after))
            else -> stringResource(Res.string.sync_history_budget_changed, subject, money(before), money(after))
        }
    }

    /** “Groceries in December 2026”. */
    @Composable
    private fun budgetSubject(row: RowChange): String {
        val category = row.current[CATEGORY_FIELD] ?: row.row.substringAfter('-')
        val month = monthWords(row.current[MONTH_FIELD] ?: row.row.substringBefore('-'))
        val name = names[category] ?: stringResource(Res.string.sync_history_a_category)
        return month?.let { stringResource(Res.string.sync_history_budget_subject, name, it) } ?: name
    }

    /** “Moved the next date of Rent to January 18, 2027”, as a skip does; null when the change wrote no date. */
    @Composable
    private fun nextDate(
        row: RowChange,
        schedule: String?,
    ): String? {
        val written = NEXT_DATE_COLUMNS.firstNotNullOfOrNull { column -> row.fields.lastOrNull { it.column == column } }
        val date = written?.after?.let(::compactDateText) ?: return null
        return if (schedule == null) {
            stringResource(Res.string.sync_history_next_date_moved_a, date)
        } else {
            stringResource(Res.string.sync_history_next_date_moved, schedule, date)
        }
    }

    /** A note names what it belongs to: a category or group by its own id, an account or budget month by a prefixed one. */
    @Composable
    private fun note(id: String): String {
        val month = id.removePrefix(BUDGET_NOTE_PREFIX).takeIf { id.startsWith(BUDGET_NOTE_PREFIX) }?.let(::reportMonthLabel)
        val owner = names[id.removePrefix(ACCOUNT_NOTE_PREFIX)]
        return when {
            month != null -> stringResource(Res.string.sync_history_note_month, month)
            owner != null -> stringResource(Res.string.sync_history_note_changed, owner)
            else -> stringResource(Res.string.sync_history_note_changed_a)
        }
    }

    private fun CrdtValue.minorUnits() = (this as? CrdtValue.Number)?.value?.toLong()
}

/** “202612”, as Actual keeps a budget month, written out as “December 2026”; null when it isn't one. */
private fun monthWords(compact: String): String? {
    if (compact.length != YEAR_LENGTH + 2) return null
    val id = "${compact.take(YEAR_LENGTH)}-${compact.drop(YEAR_LENGTH)}"
    return parseReportMonth(id)?.let { reportMonthLabel(id) }
}

private val BUDGET_AMOUNT_DATASETS = setOf("zero_budgets", "reflect_budgets")
private val BUDGET_AMOUNT_COLUMNS = setOf(AMOUNT_FIELD, BUDGETED_FIELD)
private val BUDGET_KEY_COLUMNS = setOf(MONTH_FIELD, CATEGORY_FIELD, ID_FIELD)
private val NEXT_DATE_COLUMNS = listOf(LOCAL_NEXT_DATE_COLUMN, BASE_NEXT_DATE_COLUMN)
private val STRUCTURED_COLUMNS = setOf(CONDITIONS_FIELD, ACTIONS_FIELD, GOAL_DEF_COLUMN)

private val tagLabels =
    mapOf(
        TAG_COLUMN to Res.string.sync_history_field_name,
        COLOR_COLUMN to Res.string.tags_color,
        DESCRIPTION_FIELD to Res.string.tags_description,
        HIDDEN_FIELD to Res.string.sync_history_field_hidden,
        TOMBSTONE_FIELD to Res.string.sync_history_field_tombstone,
    )

private val stageLabels = mapOf(PRE_STAGE to Res.string.rules_stage_first, POST_STAGE to Res.string.rules_stage_last)

private val columnLabels: Map<String, StringResource> =
    mapOf(
        AMOUNT_FIELD to Res.string.sync_field_amount,
        BUDGETED_FIELD to Res.string.sync_history_field_budgeted,
        CATEGORY_FIELD to Res.string.sync_field_category,
        DESCRIPTION_FIELD to Res.string.sync_field_payee,
        "acct" to Res.string.sync_field_account,
        NOTES_FIELD to Res.string.sync_field_notes,
        NOTE_FIELD to Res.string.sync_field_notes,
        DATE_FIELD to Res.string.sync_field_date,
        CLEARED_FIELD to Res.string.sync_field_cleared,
        RECONCILED_FIELD to Res.string.sync_history_field_reconciled,
        TOMBSTONE_FIELD to Res.string.sync_history_field_tombstone,
        HIDDEN_FIELD to Res.string.sync_history_field_hidden,
        NAME_FIELD to Res.string.sync_history_field_name,
        CARRYOVER_FIELD to Res.string.sync_history_field_carryover,
        "goal" to Res.string.sync_history_field_goal,
        "long_goal" to Res.string.sync_history_field_goal,
        CAT_GROUP_COLUMN to Res.string.sync_history_field_cat_group,
        IS_INCOME_COLUMN to Res.string.sync_history_field_is_income,
        OFFBUDGET_FIELD to Res.string.sync_history_field_offbudget,
        CLOSED_FIELD to Res.string.sync_history_field_closed,
        TRANSFER_ACCT_COLUMN to Res.string.sync_history_field_transfer_acct,
        "imported_description" to Res.string.sync_history_field_imported_description,
        STAGE_FIELD to Res.string.sync_history_field_stage,
        CONDITIONS_OP_COLUMN to Res.string.sync_history_field_conditions_op,
        CONDITIONS_FIELD to Res.string.sync_history_field_conditions,
        ACTIONS_FIELD to Res.string.sync_history_field_actions,
        NEXT_DATE_COLUMN to Res.string.sync_history_field_next_date,
        LOCAL_NEXT_DATE_COLUMN to Res.string.sync_history_field_next_date,
        BASE_NEXT_DATE_COLUMN to Res.string.sync_history_field_next_date,
        POSTS_TRANSACTION_COLUMN to Res.string.sync_history_field_posts_transaction,
        COMPLETED_COLUMN to Res.string.sync_history_field_completed,
        ACTIVE_COLUMN to Res.string.sync_history_field_active,
        FAVORITE_COLUMN to Res.string.sync_history_field_favorite,
        LEARN_CATEGORIES_COLUMN to Res.string.sync_history_field_learn_categories,
        GOAL_DEF_COLUMN to Res.string.sync_history_field_goal_def,
    )
