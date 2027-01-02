@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.BASE_NEXT_DATE_COLUMN
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.COMPACT_DATE_LENGTH
import app.tandemforactual.ui.core.COMPACT_MONTH_END
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DESCRIPTION_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.LOCAL_NEXT_DATE_COLUMN
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SCHEDULES_NEXT_DATE_TABLE
import app.tandemforactual.ui.core.SCHEDULE_ID_COLUMN
import app.tandemforactual.ui.core.TAGS_TABLE
import app.tandemforactual.ui.core.TAG_COLUMN
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_added
import app.tandemforactual.ui.generated.resources.sync_history_changed_items
import app.tandemforactual.ui.generated.resources.sync_history_deleted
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
import app.tandemforactual.ui.generated.resources.sync_history_noun_tag
import app.tandemforactual.ui.generated.resources.sync_history_noun_transaction
import app.tandemforactual.ui.generated.resources.sync_history_restored
import app.tandemforactual.ui.generated.resources.sync_history_title_many
import app.tandemforactual.ui.generated.resources.sync_history_verb_added
import app.tandemforactual.ui.generated.resources.sync_history_verb_changed
import app.tandemforactual.ui.generated.resources.sync_history_verb_deleted
import app.tandemforactual.ui.generated.resources.sync_history_verb_restored
import app.tandemforactual.ui.generated.resources.sync_history_yes
import app.tandemforactual.ui.generated.resources.sync_value_none
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Turns raw cell changes into plain sentences using the budget's names and money format. */
internal class ChangeDescriber(
    private val names: Map<String, String>,
    private val state: AppState,
) {
    private val sentence = EditedRowSentence(names) { state.maskedCurrency(it) }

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

            row.restored -> {
                stringResource(Res.string.sync_history_restored, listOfNotNull(noun(row.dataset), subject).joinToString(" "))
            }

            else -> {
                sentence.title(row, subject, noun(row.dataset))
            }
        }
    }

    /**
     * Each field that means something to people, with its value before and after; internal ids and order stay hidden, as
     * does a field written with the value it had.
     * Among [severalRows], as Copy last month changes, each budget is named by its category and month.
     */
    @Composable
    fun details(
        row: RowChange,
        severalRows: Boolean = false,
    ): List<Pair<String, String>> =
        row.fields.mapNotNull { field ->
            val label = if (severalRows) sentence.labelInSet(field.column, row) else sentence.label(field.column, row.dataset)
            label?.let { name ->
                val after = format(row.dataset, field.column, field.after)
                val before = field.before?.let { format(row.dataset, field.column, it) }
                (name to (before?.let { "$it → $after" } ?: after)).takeUnless { field.before == field.after }
            }
        }

    /** Which entry a row's details belong to, among several. A budget amount's own labels already say. */
    @Composable
    fun rowName(row: RowChange): String? =
        if (row.dataset in BUDGET_TABLES) null else listOfNotNull(noun(row.dataset), subject(row)).joinToString(" ")

    @Composable
    private fun verb(rows: List<RowChange>): String =
        stringResource(
            when {
                rows.all { it.created } -> Res.string.sync_history_verb_added
                rows.all { it.deleted } -> Res.string.sync_history_verb_deleted
                rows.all { it.restored } -> Res.string.sync_history_verb_restored
                else -> Res.string.sync_history_verb_changed
            },
        )

    private fun subject(row: RowChange): String? =
        when (row.dataset) {
            TRANSACTIONS_FIELD -> transactionSubject(row)
            TAGS_TABLE -> (row.written(TAG_COLUMN) ?: row.current[TAG_COLUMN])?.let { "#${state.conflictPrivacy.name(it)}" }
            SCHEDULES_NEXT_DATE_TABLE -> row.current[SCHEDULE_ID_COLUMN]?.let(names::get)
            else -> (row.written(NAME_FIELD) ?: row.current[NAME_FIELD])?.let(state.conflictPrivacy::name) ?: names[row.row]
        }

    private fun transactionSubject(row: RowChange): String? {
        val payee = row.current[DESCRIPTION_FIELD]?.let { names[it] }
        val amount =
            row.current[AMOUNT_FIELD]
                ?.toDoubleOrNull()
                ?.toLong()
                ?.let(state::maskedCurrency)
        return listOfNotNull(payee, amount).joinToString(" · ").ifBlank { null }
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
                "schedules", SCHEDULES_NEXT_DATE_TABLE -> Res.plurals.sync_history_noun_schedule
                "dashboard" -> Res.plurals.sync_history_noun_dashboard_card
                "zero_budgets", "reflect_budgets" -> Res.plurals.sync_history_noun_budget_amount
                NOTES_FIELD -> Res.plurals.sync_history_noun_note
                TAGS_TABLE -> Res.plurals.sync_history_noun_tag
                else -> Res.plurals.sync_history_noun_item
            }
        return pluralStringResource(word, count)
    }

    @Composable
    private fun format(
        dataset: String,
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

            column in DATE_COLUMNS -> {
                compactDateText(value) ?: value.display()
            }

            column in FLAG_COLUMNS -> {
                stringResource(if ((value as? CrdtValue.Number)?.value == 1.0) Res.string.sync_history_yes else Res.string.sync_history_no)
            }

            else -> {
                sentence.ruleValue(column, value)
                    ?: value.text()?.let { names[it] ?: state.conflictPrivacy.value(dataset, column, it) }
                    ?: value.display()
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
        val BUDGET_TABLES = setOf("zero_budgets", "reflect_budgets")
        val MONEY_COLUMNS = setOf(AMOUNT_FIELD, BUDGETED_FIELD, "goal", "long_goal")
        val DATE_COLUMNS = setOf(DATE_FIELD, LOCAL_NEXT_DATE_COLUMN, BASE_NEXT_DATE_COLUMN)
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
    }
}

/** The text this change wrote to [column], when it wrote one. */
private fun RowChange.written(column: String): String? = (fields.firstOrNull { it.column == column }?.after as? CrdtValue.Text)?.value

internal fun compactDateText(value: CrdtValue): String? =
    (value as? CrdtValue.Number)?.value?.toLong()?.toString()?.let {
        if (it.length == COMPACT_DATE_LENGTH) {
            formatLiveDate("${it.take(YEAR_LENGTH)}-${it.substring(YEAR_LENGTH, COMPACT_MONTH_END)}-${it.takeLast(2)}")
        } else {
            it
        }
    }
