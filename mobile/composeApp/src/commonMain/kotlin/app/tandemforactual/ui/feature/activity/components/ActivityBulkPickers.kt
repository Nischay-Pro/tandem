@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.actual.hasMoreToSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.data.actual.scheduleFilterMatches
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.noteTagName
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_nothing_matches
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.activity_bulk_add_named_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_add_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_link_schedule
import app.tandemforactual.ui.generated.resources.activity_bulk_move_to_account
import app.tandemforactual.ui.generated.resources.activity_bulk_no_category
import app.tandemforactual.ui.generated.resources.activity_bulk_no_schedule
import app.tandemforactual.ui.generated.resources.activity_bulk_no_schedule_detail
import app.tandemforactual.ui.generated.resources.activity_bulk_remove_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_set_category
import app.tandemforactual.ui.generated.resources.activity_bulk_set_payee
import app.tandemforactual.ui.generated.resources.activity_bulk_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_type_to_filter
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.choice_sheet_search
import app.tandemforactual.ui.generated.resources.selector_more_payees
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Eraser
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/**
 * One value a bulk picker offers; a null id clears the field. Search also reads a category's [group] name, and for a
 * schedule its [keywords]: the name, payee, account and amount, as Actual's schedule search does.
 */
internal data class ActivityBulkOption(
    val id: String?,
    val title: String,
    val subtitle: String? = null,
    val group: String? = null,
    val keywords: List<String?> = emptyList(),
)

/** The words for the options that clear a field, read where the pickers are shown. */
internal data class ActivityBulkNoneLabels(
    val category: String,
    val payee: String,
    val schedule: String,
    val scheduleDetail: String,
    val offBudget: String,
)

@Composable
internal fun activityBulkNoneLabels() =
    ActivityBulkNoneLabels(
        stringResource(Res.string.activity_bulk_no_category),
        stringResource(Res.string.accounts_no_payee),
        stringResource(Res.string.activity_bulk_no_schedule),
        stringResource(Res.string.activity_bulk_no_schedule_detail),
        stringResource(Res.string.bank_off_budget),
    )

/** The budget lists the pickers choose from. */
internal class ActivityBulkSources(
    val categories: List<BudgetRecordEntity>,
    val categoryGroups: List<BudgetRecordEntity>,
    val payees: List<BudgetRecordEntity>,
    val accounts: List<BudgetRecordEntity>,
    val schedules: List<LiveScheduleSummary>,
    val knownTags: List<String>,
    val formatAmount: (Long) -> String,
)

/** The choices for [picker]: visible categories, payees other than transfers, open accounts, schedules or tags. */
internal fun activityBulkOptions(
    picker: ActivityBulkPicker,
    sources: ActivityBulkSources,
    items: List<ActivityBulkItem>,
    none: ActivityBulkNoneLabels,
): List<ActivityBulkOption> =
    when (picker) {
        ActivityBulkPicker.CATEGORY -> {
            val groupNames = sources.categoryGroups.associate { it.recordId to it.recordName() }
            listOf(ActivityBulkOption(null, none.category)) +
                sources.categories
                    .filterNot {
                        val body = it.recordBody()
                        body?.booleanValue(HIDDEN_FIELD) == true || body?.booleanValue(DELETED_FIELD) == true
                    }.mapNotNull { record ->
                        val group = record.recordBody()?.stringValue(CAT_GROUP_COLUMN)?.let(groupNames::get)
                        record.recordName()?.let { ActivityBulkOption(record.recordId, it, group = group) }
                    }
        }

        ActivityBulkPicker.PAYEE -> {
            listOf(ActivityBulkOption(null, none.payee)) +
                sources.payees
                    .filter { it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) == null }
                    .mapNotNull { record -> record.recordName()?.let { ActivityBulkOption(record.recordId, it) } }
                    .sortedBy { it.title.lowercase() }
        }

        ActivityBulkPicker.ACCOUNT -> {
            sources.accounts
                .filterNot { it.recordBody()?.booleanValue(CLOSED_FIELD) == true }
                .sortedBy { it.recordBody().isOffBudgetAccount() }
                .mapNotNull { record ->
                    val offBudget = none.offBudget.takeIf { record.recordBody().isOffBudgetAccount() }
                    record.recordName()?.let { ActivityBulkOption(record.recordId, it, offBudget) }
                }
        }

        ActivityBulkPicker.SCHEDULE -> {
            val payeeNames = sources.payees.associate { it.recordId to it.recordName() }
            listOf(ActivityBulkOption(null, none.schedule, none.scheduleDetail, keywords = listOf(none.schedule))) +
                sources.schedules.map {
                    val keywords =
                        listOf(it.name, it.payeeId?.let(payeeNames::get), it.accountName, it.linkSearchAmount(sources.formatAmount))
                    ActivityBulkOption(it.id, it.name, it.accountName, keywords = keywords)
                }
        }

        ActivityBulkPicker.ADD_TAG -> {
            (items.flatMap { extractTagsFromText(it.notes) } + sources.knownTags).tagOptions()
        }

        ActivityBulkPicker.REMOVE_TAG -> {
            items.flatMap { extractTagsFromText(it.notes) }.tagOptions()
        }
    }

/** The amount as Actual's schedule search reads it: `±` for a range's middle, `~` when approximate, `+` for money in. */
private fun LiveScheduleSummary.linkSearchAmount(format: (Long) -> String): String {
    val amount = amountMinor ?: amountRangeMinor?.let { (low, high) -> (low + high + 1).floorDiv(2L) } ?: 0L
    val mark =
        when (amountOp) {
            IS_BETWEEN_OPERATOR -> "±"
            ISAPPROX_OPERATOR -> "~"
            else -> ""
        }
    return mark + (if (amount > 0) "+" else "") + format(abs(amount))
}

private fun List<String>.tagOptions() = distinct().sortedWith(String.CASE_INSENSITIVE_ORDER).map { ActivityBulkOption(it, "#$it") }

/** The edit a picked value makes. */
internal fun activityBulkPickedEdit(
    picker: ActivityBulkPicker,
    option: ActivityBulkOption,
): BulkTransactionEdit? =
    when (picker) {
        ActivityBulkPicker.CATEGORY -> BulkTransactionEdit.SetCategory(option.id)
        ActivityBulkPicker.PAYEE -> BulkTransactionEdit.SetPayee(option.id)
        ActivityBulkPicker.ACCOUNT -> option.id?.let { BulkTransactionEdit.MoveToAccount(it) }
        ActivityBulkPicker.SCHEDULE -> BulkTransactionEdit.LinkSchedule(option.id)
        ActivityBulkPicker.ADD_TAG -> option.id?.let { BulkTransactionEdit.AddTag(it) }
        ActivityBulkPicker.REMOVE_TAG -> option.id?.let { BulkTransactionEdit.RemoveTag(it) }
    }

private val ActivityBulkPicker.search
    get() =
        when (this) {
            ActivityBulkPicker.CATEGORY -> ActualPickerSearch.CATEGORIES
            ActivityBulkPicker.PAYEE -> ActualPickerSearch.PAYEES
            ActivityBulkPicker.ACCOUNT, ActivityBulkPicker.SCHEDULE -> ActualPickerSearch.NAMES
            ActivityBulkPicker.ADD_TAG, ActivityBulkPicker.REMOVE_TAG -> ActualPickerSearch.TAGS
        }

private fun ActivityBulkPicker.bulkMatches(
    options: List<ActivityBulkOption>,
    query: String,
) = if (this == ActivityBulkPicker.SCHEDULE) {
    scheduleFilterMatches(options, query, ActivityBulkOption::keywords)
} else {
    search.matches(options, query, ActivityBulkOption::title, ActivityBulkOption::group)
}

private fun ActivityBulkPicker.title() =
    when (this) {
        ActivityBulkPicker.CATEGORY -> Res.string.activity_bulk_set_category
        ActivityBulkPicker.PAYEE -> Res.string.activity_bulk_set_payee
        ActivityBulkPicker.ACCOUNT -> Res.string.activity_bulk_move_to_account
        ActivityBulkPicker.SCHEDULE -> Res.string.activity_bulk_link_schedule
        ActivityBulkPicker.ADD_TAG -> Res.string.activity_bulk_add_tag
        ActivityBulkPicker.REMOVE_TAG -> Res.string.activity_bulk_remove_tag
    }

private fun ActivityBulkPicker.icon() =
    when (this) {
        ActivityBulkPicker.CATEGORY -> ConceptIcons.category
        ActivityBulkPicker.PAYEE -> ConceptIcons.payee
        ActivityBulkPicker.ACCOUNT -> ConceptIcons.account
        ActivityBulkPicker.SCHEDULE -> Lucide.CalendarClock
        ActivityBulkPicker.ADD_TAG -> Lucide.Hash
        ActivityBulkPicker.REMOVE_TAG -> Lucide.Eraser
    }

/** A searchable list of [options] for [picker]; adding a tag also offers the typed one when it is new. */
@Composable
internal fun ActivityBulkPickerSheet(
    picker: ActivityBulkPicker?,
    options: List<ActivityBulkOption>,
    onDismiss: () -> Unit,
    onPick: (ActivityBulkPicker, ActivityBulkOption) -> Unit,
) {
    val last = remember { arrayOfNulls<ActivityBulkPicker>(1) }
    if (picker != null) last[0] = picker
    val current = picker ?: last[0] ?: return
    var query by remember(picker) { mutableStateOf("") }
    val typedTag = noteTagName(query).takeIf { current == ActivityBulkPicker.ADD_TAG }
    val newTag = typedTag?.takeIf { tag -> options.none { it.id == tag } }
    val matches = current.bulkMatches(options, query)
    TandemChoiceDialog(visible = picker != null, onDismissRequest = onDismiss) {
        SheetCard(
            scrollBody = false,
            maxWidth = 480.dp,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(stringResource(current.title()), onClose = onDismiss, leadingIcon = current.icon()) },
        ) {
            if (current != ActivityBulkPicker.REMOVE_TAG) {
                TextFieldCard(
                    stringResource(
                        if (current == ActivityBulkPicker.ADD_TAG) Res.string.activity_bulk_tag else Res.string.choice_sheet_search,
                    ),
                    query,
                    { query = it },
                    TextFieldOptions(
                        placeholder =
                            if (current == ActivityBulkPicker.ADD_TAG) "work" else stringResource(Res.string.activity_bulk_type_to_filter),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { typedTag?.let { onPick(current, ActivityBulkOption(it, "#$it")) } }),
                    ),
                )
            }
            Column(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                newTag?.let { tag ->
                    ListRow(
                        stringResource(Res.string.activity_bulk_add_named_tag, tag),
                        leading = RowLeading.Icon(Lucide.Plus),
                        options = ListRowOptions(showChevron = false),
                        onClick = { onPick(current, ActivityBulkOption(tag, "#$tag")) },
                    )
                }
                matches.forEachIndexed { index, option ->
                    if (index > 0 || newTag != null) DividerLine()
                    ListRow(
                        option.title,
                        subtitle = option.subtitle,
                        leading = RowLeading.None,
                        options = ListRowOptions(showChevron = false),
                        onClick = { onPick(current, option) },
                    )
                }
                if (matches.isEmpty() && newTag == null) {
                    ListRow(stringResource(Res.string.about_nothing_matches), leading = RowLeading.None)
                }
                if (current.search.hasMoreToSearch(matches.size)) {
                    InlineMessage(stringResource(Res.string.selector_more_payees), InlineMessageKind.INFO)
                }
            }
        }
    }
}
