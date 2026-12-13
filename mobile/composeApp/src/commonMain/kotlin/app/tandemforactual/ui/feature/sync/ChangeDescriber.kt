@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DESCRIPTION_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.IS_CHILD_COLUMN
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.PARENT_ID_COLUMN
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SORT_ORDER_COLUMN
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_pair
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_cleared
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_added
import app.tandemforactual.ui.generated.resources.sync_history_changed_items
import app.tandemforactual.ui.generated.resources.sync_history_changed_on
import app.tandemforactual.ui.generated.resources.sync_history_changed_on_a
import app.tandemforactual.ui.generated.resources.sync_history_deleted
import app.tandemforactual.ui.generated.resources.sync_history_field_budgeted
import app.tandemforactual.ui.generated.resources.sync_history_field_carryover
import app.tandemforactual.ui.generated.resources.sync_history_field_cat_group
import app.tandemforactual.ui.generated.resources.sync_history_field_closed
import app.tandemforactual.ui.generated.resources.sync_history_field_goal
import app.tandemforactual.ui.generated.resources.sync_history_field_hidden
import app.tandemforactual.ui.generated.resources.sync_history_field_imported_description
import app.tandemforactual.ui.generated.resources.sync_history_field_is_income
import app.tandemforactual.ui.generated.resources.sync_history_field_name
import app.tandemforactual.ui.generated.resources.sync_history_field_offbudget
import app.tandemforactual.ui.generated.resources.sync_history_field_reconciled
import app.tandemforactual.ui.generated.resources.sync_history_field_tombstone
import app.tandemforactual.ui.generated.resources.sync_history_field_transfer_acct
import app.tandemforactual.ui.generated.resources.sync_history_fields_more
import app.tandemforactual.ui.generated.resources.sync_history_no
import app.tandemforactual.ui.generated.resources.sync_history_noun_account
import app.tandemforactual.ui.generated.resources.sync_history_noun_budget_amount
import app.tandemforactual.ui.generated.resources.sync_history_noun_category
import app.tandemforactual.ui.generated.resources.sync_history_noun_category_group
import app.tandemforactual.ui.generated.resources.sync_history_noun_dashboard_card
import app.tandemforactual.ui.generated.resources.sync_history_noun_item
import app.tandemforactual.ui.generated.resources.sync_history_noun_note
import app.tandemforactual.ui.generated.resources.sync_history_noun_payee
import app.tandemforactual.ui.generated.resources.sync_history_noun_rule
import app.tandemforactual.ui.generated.resources.sync_history_noun_schedule
import app.tandemforactual.ui.generated.resources.sync_history_noun_transaction
import app.tandemforactual.ui.generated.resources.sync_history_title_many
import app.tandemforactual.ui.generated.resources.sync_history_verb_added
import app.tandemforactual.ui.generated.resources.sync_history_verb_changed
import app.tandemforactual.ui.generated.resources.sync_history_verb_deleted
import app.tandemforactual.ui.generated.resources.sync_history_yes
import app.tandemforactual.ui.generated.resources.sync_value_none
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Turns raw cell changes into plain sentences using the budget's names and money format. */
internal class ChangeDescriber(
    private val names: Map<String, String>,
    private val state: AppState,
) {
    @Composable
    fun title(set: ChangeSet): String {
        val rows = set.rows
        val kinds = rows.map { it.dataset }.distinct()
        if (rows.size > 1 && kinds.size == 1) {
            return stringResource(Res.string.sync_history_title_many, verb(rows), rows.size, noun(kinds.single(), rows.size))
        }
        if (rows.size > 1) return pluralStringResource(Res.plurals.sync_history_changed_items, rows.size, formatInteger(rows.size))
        val row = rows.single()
        val subject = subject(row)
        return when {
            row.created -> {
                stringResource(Res.string.sync_history_added, listOfNotNull(noun(row.dataset), subject).joinToString(" "))
            }

            row.deleted -> {
                stringResource(Res.string.sync_history_deleted, listOfNotNull(noun(row.dataset), subject).joinToString(" "))
            }

            else -> {
                val fields = row.fields.map { label(it.column).lowercase() }.distinct()
                val shown =
                    when (fields.size) {
                        0 -> ""
                        1 -> fields.single()
                        else -> stringResource(Res.string.sync_conflict_fields_pair, fields[0], fields[1])
                    }
                val changed = if (fields.size > 2) stringResource(Res.string.sync_history_fields_more, shown) else shown
                subject?.let { stringResource(Res.string.sync_history_changed_on, changed, it) }
                    ?: stringResource(Res.string.sync_history_changed_on_a, changed, noun(row.dataset))
            }
        }
    }

    @Composable
    fun details(row: RowChange): List<Pair<String, String>> =
        row.fields
            .filter { it.column !in HIDDEN_COLUMNS }
            .map { field ->
                val after = format(field.column, field.after)
                label(field.column) to (field.before?.let { "${format(field.column, it)} → $after" } ?: after)
            }

    @Composable
    private fun verb(rows: List<RowChange>) =
        stringResource(
            when {
                rows.all { it.created } -> Res.string.sync_history_verb_added
                rows.all { it.deleted } -> Res.string.sync_history_verb_deleted
                else -> Res.string.sync_history_verb_changed
            },
        )

    private fun subject(row: RowChange): String? {
        if (row.dataset == TRANSACTIONS_FIELD) {
            val payee = row.current[DESCRIPTION_FIELD]?.let { names[it] }
            val amount =
                row.current[AMOUNT_FIELD]
                    ?.toDoubleOrNull()
                    ?.toLong()
                    ?.let(state::maskedCurrency)
            return listOfNotNull(payee, amount).joinToString(" · ").ifBlank { null }
        }
        return row.fields
            .firstOrNull { it.column == NAME_FIELD }
            ?.after
            ?.text() ?: row.current[NAME_FIELD] ?: names[row.row]
    }

    @Composable
    private fun noun(
        dataset: String,
        count: Int = 1,
    ): String {
        val word =
            when (dataset) {
                TRANSACTIONS_FIELD -> Res.plurals.sync_history_noun_transaction
                "payees" -> Res.plurals.sync_history_noun_payee
                CATEGORIES_FIELD -> Res.plurals.sync_history_noun_category
                "category_groups" -> Res.plurals.sync_history_noun_category_group
                ACCOUNTS_SCOPE -> Res.plurals.sync_history_noun_account
                "rules" -> Res.plurals.sync_history_noun_rule
                "schedules" -> Res.plurals.sync_history_noun_schedule
                "dashboard" -> Res.plurals.sync_history_noun_dashboard_card
                "zero_budgets", "reflect_budgets" -> Res.plurals.sync_history_noun_budget_amount
                NOTES_FIELD -> Res.plurals.sync_history_noun_note
                else -> Res.plurals.sync_history_noun_item
            }
        return pluralStringResource(word, count)
    }

    @Composable
    private fun label(column: String) =
        when (column) {
            AMOUNT_FIELD -> stringResource(Res.string.sync_field_amount)
            BUDGETED_FIELD -> stringResource(Res.string.sync_history_field_budgeted)
            CATEGORY_FIELD -> stringResource(Res.string.sync_field_category)
            DESCRIPTION_FIELD -> stringResource(Res.string.sync_field_payee)
            "acct" -> stringResource(Res.string.sync_field_account)
            NOTES_FIELD, NOTE_FIELD -> stringResource(Res.string.sync_field_notes)
            DATE_FIELD -> stringResource(Res.string.sync_field_date)
            CLEARED_FIELD -> stringResource(Res.string.sync_field_cleared)
            RECONCILED_FIELD -> stringResource(Res.string.sync_history_field_reconciled)
            TOMBSTONE_FIELD -> stringResource(Res.string.sync_history_field_tombstone)
            HIDDEN_FIELD -> stringResource(Res.string.sync_history_field_hidden)
            NAME_FIELD -> stringResource(Res.string.sync_history_field_name)
            CARRYOVER_FIELD -> stringResource(Res.string.sync_history_field_carryover)
            "goal" -> stringResource(Res.string.sync_history_field_goal)
            CAT_GROUP_COLUMN -> stringResource(Res.string.sync_history_field_cat_group)
            IS_INCOME_COLUMN -> stringResource(Res.string.sync_history_field_is_income)
            OFFBUDGET_FIELD -> stringResource(Res.string.sync_history_field_offbudget)
            CLOSED_FIELD -> stringResource(Res.string.sync_history_field_closed)
            TRANSFER_ACCT_COLUMN -> stringResource(Res.string.sync_history_field_transfer_acct)
            "imported_description" -> stringResource(Res.string.sync_history_field_imported_description)
            else -> column.replace('_', ' ').replaceFirstChar(Char::uppercaseChar)
        }

    @Composable
    private fun format(
        column: String,
        value: CrdtValue,
    ): String =
        when {
            value == CrdtValue.Null -> {
                stringResource(Res.string.sync_value_none)
            }

            column in MONEY_COLUMNS -> {
                (value as? CrdtValue.Number)?.let { state.maskedCurrency(it.value.toLong()) } ?: value.display()
            }

            column == DATE_FIELD -> {
                (value as? CrdtValue.Number)?.value?.toLong()?.toString()?.let {
                    if (it.length ==
                        8
                    ) {
                        formatLiveDate("${it.take(4)}-${it.substring(4, 6)}-${it.takeLast(2)}")
                    } else {
                        it
                    }
                }
                    ?: value.display()
            }

            column in FLAG_COLUMNS -> {
                stringResource(if ((value as? CrdtValue.Number)?.value == 1.0) Res.string.sync_history_yes else Res.string.sync_history_no)
            }

            else -> {
                value.text()?.let { names[it] ?: it } ?: value.display()
            }
        }

    private fun CrdtValue.text() = (this as? CrdtValue.Text)?.value

    private fun CrdtValue.display(): String =
        when (this) {
            is CrdtValue.Number -> formatNumberText(value)
            is CrdtValue.Text -> value
            else -> "—"
        }

    private fun formatNumberText(value: Double) = if (value == kotlin.math.floor(value)) value.toLong().toString() else value.toString()

    private companion object {
        val MONEY_COLUMNS = setOf(AMOUNT_FIELD, BUDGETED_FIELD, "goal", "long_goal")
        val FLAG_COLUMNS =
            setOf(
                CLEARED_FIELD,
                RECONCILED_FIELD,
                TOMBSTONE_FIELD,
                HIDDEN_FIELD,
                IS_INCOME_COLUMN,
                OFFBUDGET_FIELD,
                CLOSED_FIELD,
                CARRYOVER_FIELD,
                "starting_balance_flag",
            )
        val HIDDEN_COLUMNS = setOf(SORT_ORDER_COLUMN, PARENT_ID_COLUMN, IS_CHILD_FIELD, IS_PARENT_FIELD, "is_parent", IS_CHILD_COLUMN)
    }
}
