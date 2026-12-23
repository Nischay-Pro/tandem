@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.ui.AccountPickerDialog
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.core.ui.ChoiceSearchDialog
import app.tandemforactual.ui.core.ui.DAY_STEPPERS_INLINE_WIDTH
import app.tandemforactual.ui.core.ui.DayStepButtons
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.RowProblem
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_account
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.field_choose
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.route_choose_payee
import app.tandemforactual.ui.generated.resources.rules_find_field
import app.tandemforactual.ui.generated.resources.schedules_no_category
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_payee
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

/** A schedule setting picked from a list, drawn as one of the transaction form's picker rows; it goes in a card. */
@Composable
internal fun ScheduleChoiceRow(
    label: String,
    selectedLabel: String,
    icon: ImageVector,
    options: List<Pair<String, String>>,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onSelect: (String) -> Unit,
) {
    var choosing by rememberSaveable(label) { mutableStateOf(false) }
    val title = stringResource(Res.string.field_choose, label)
    TransactionPickerRow(selectedLabel, title, icon, label = label, trailing = trailing) { choosing = true }
    ChoiceSearchDialog(
        choosing,
        title,
        stringResource(Res.string.rules_find_field, label.lowercase()),
        options,
        selectedLabel,
        onSelect,
    ) { choosing = false }
}

/** A schedule date as the transaction form's date row: day steppers beside it, or beneath it when the row is narrow. */
@Composable
internal fun ScheduleDateRow(
    label: String,
    onClickLabel: String,
    date: String,
    problem: RowProblem,
    onStep: (String) -> Unit,
    onClick: () -> Unit,
) {
    BoxWithConstraints {
        val inline = maxWidth >= DAY_STEPPERS_INLINE_WIDTH
        val steppers: @Composable RowScope.() -> Unit = { DayStepButtons(date, onDateChange = onStep) }
        Column {
            TransactionPickerRow(
                formatLiveDate(date),
                onClickLabel,
                Lucide.CalendarDays,
                label = label,
                problem = problem,
                trailing = if (inline) steppers else null,
                onClick = onClick,
            )
            if (!inline) {
                DayStepButtons(
                    date,
                    Modifier.align(Alignment.End).padding(end = TandemSpacing.large, bottom = TandemSpacing.small),
                    inRow = false,
                    onDateChange = onStep,
                )
            }
        }
    }
}

/** Payee, category and account in one card, in the transaction form's order and with its icons and pickers. */
@Composable
internal fun SchedulePartyFields(
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val noCategory = stringResource(Res.string.schedules_no_category)
    SectionCard(title = "") {
        TransactionPickerRow(
            options.payees
                .firstOrNull { it.first == draft.payeeIdDraft }
                ?.second
                .orEmpty(),
            stringResource(Res.string.route_choose_payee),
            ConceptIcons.payee,
            label = stringResource(Res.string.sync_field_payee),
            problem = draft.rowProblem(PAYEE_FIELD),
        ) { picking = PAYEE_FIELD }
        DividerLine()
        TransactionPickerRow(
            options.categories.firstOrNull { it.first == draft.categoryIdDraft }?.second ?: noCategory,
            stringResource(Res.string.route_choose_category),
            ConceptIcons.category,
            label = stringResource(Res.string.header_category),
        ) { picking = CATEGORY_FIELD }
        DividerLine()
        TransactionPickerRow(
            options.accounts
                .firstOrNull { it.first == draft.accountIdDraft }
                ?.second
                .orEmpty(),
            stringResource(Res.string.accounts_choose_account),
            ConceptIcons.account,
            label = stringResource(Res.string.sync_field_account),
            problem = draft.rowProblem(ACCOUNT_FIELD),
        ) { picking = ACCOUNT_FIELD }
    }
    SchedulePartyPickers(draft, options, picking, noCategory) { picking = null }
}

@Composable
private fun SchedulePartyPickers(
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    picking: String?,
    noCategory: String,
    onClose: () -> Unit,
) {
    val payee = stringResource(Res.string.sync_field_payee)
    ChoiceSearchDialog(
        picking == PAYEE_FIELD,
        stringResource(Res.string.route_choose_payee),
        stringResource(Res.string.rules_find_field, payee.lowercase()),
        options.payees,
        options.payees.firstOrNull { it.first == draft.payeeIdDraft }?.second,
        {
            draft.payeeIdDraft = it
            draft.clearEditError(PAYEE_FIELD)
        },
        onClose,
    )
    CategoryPickerDialog(
        visible = picking == CATEGORY_FIELD,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.route_choose_category),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = listOf(SelectorItem("", noCategory)) + options.categories.map { (id, name) -> SelectorItem(id, name) },
                groups = options.categoryGroups,
                balances = null,
            ),
        selectedId = draft.categoryIdDraft,
        onSelect = {
            draft.categoryIdDraft = it.id
            onClose()
        },
        onDismiss = onClose,
    )
    AccountPickerDialog(
        picking == ACCOUNT_FIELD,
        options.liveAccounts,
        draft.accountIdDraft,
        {
            draft.accountIdDraft = it.id
            draft.clearEditError(ACCOUNT_FIELD)
            onClose()
        },
        onClose,
    )
}
