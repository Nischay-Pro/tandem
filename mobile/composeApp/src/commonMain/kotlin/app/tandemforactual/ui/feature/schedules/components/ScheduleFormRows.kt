@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.ui.app.recentPayeeGroup
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.recentPayeeIds
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.listedPayeeId
import app.tandemforactual.ui.core.ui.DAY_STEPPERS_INLINE_WIDTH
import app.tandemforactual.ui.core.ui.DayStepButtons
import app.tandemforactual.ui.core.ui.accountPickerContent
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.RowProblem
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ChoiceCreate
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.schedules.NAME_SLOT
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_account
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.field_choose
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.menu_payees
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.route_choose_payee
import app.tandemforactual.ui.generated.resources.rules_find_field
import app.tandemforactual.ui.generated.resources.schedules_no_category
import app.tandemforactual.ui.generated.resources.schedules_starts
import app.tandemforactual.ui.generated.resources.selector_recent
import app.tandemforactual.ui.generated.resources.selector_search_payees
import app.tandemforactual.ui.generated.resources.session_payee_add_failed
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_schedule_title_create
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** A schedule setting picked from a short list, drawn as one of the transaction form's picker rows; it goes in a card. */
@Composable
internal fun ScheduleChoiceRow(
    label: String,
    selectedLabel: String,
    icon: ImageVector,
    options: List<Pair<String, String>>,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onOpen: () -> Unit = {},
    onSelect: (String) -> Unit,
) {
    var choosing by rememberSaveable(label) { mutableStateOf(false) }
    val title = stringResource(Res.string.field_choose, label)
    TransactionPickerRow(selectedLabel, title, icon, label = label, trailing = trailing) {
        onOpen()
        choosing = true
    }
    ChoicePickerSheet(
        choosing,
        ChoicePickerContent(
            title,
            stringResource(Res.string.rules_find_field, label.lowercase()),
            stringResource(Res.string.rules_find_field, label.lowercase()),
            options.map { (id, name) -> SelectorItem(id, name) },
        ),
        options.firstOrNull { it.second == selectedLabel }?.first.orEmpty(),
        {
            onSelect(it.id)
            choosing = false
        },
        { choosing = false },
    )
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

/** Payee, category, account and date in one card, in the transaction form's order and with its icons and pickers. */
@Composable
internal fun SchedulePartyFields(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    keypad: NumberKeypadState,
) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val noCategory = stringResource(Res.string.schedules_no_category)
    val open = { field: String ->
        keypad.close()
        picking = field
    }
    SectionCard(title = "") {
        TransactionPickerRow(
            options.payees
                .firstOrNull { it.first == draft.listedPayee(options) }
                ?.second
                .orEmpty(),
            stringResource(Res.string.route_choose_payee),
            ConceptIcons.payee,
            label = stringResource(Res.string.sync_field_payee),
            problem = draft.rowProblem(PAYEE_FIELD),
        ) { open(PAYEE_FIELD) }
        DividerLine()
        TransactionPickerRow(
            options.categories.firstOrNull { it.first == draft.categoryIdDraft }?.second ?: noCategory,
            stringResource(Res.string.route_choose_category),
            ConceptIcons.category,
            label = stringResource(Res.string.header_category),
        ) { open(CATEGORY_FIELD) }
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
        ) { open(ACCOUNT_FIELD) }
        DividerLine()
        ScheduleDateRow(
            stringResource(if (draft.frequencyDraft == "once") Res.string.sync_field_date else Res.string.schedules_starts),
            stringResource(Res.string.date_picker_choose_date),
            draft.dateDraft,
            draft.rowProblem("startDate"),
            onStep = {
                draft.dateDraft = it
                draft.clearEditError("startDate")
            },
        ) {
            keypad.close()
            draft.datePickerTarget = START_FIELD
        }
    }
    SchedulePartyPickers(state, mobileSession, draft, options, picking, noCategory) { picking = null }
}

@Composable
private fun SchedulePartyPickers(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    picking: String?,
    noCategory: String,
    onClose: () -> Unit,
) {
    SchedulePayeePicker(state, mobileSession, draft, options, picking == PAYEE_FIELD, onClose)
    ChoicePickerSheet(
        picking == CATEGORY_FIELD,
        ChoicePickerContent(
            stringResource(Res.string.route_choose_category),
            stringResource(Res.string.budget_move_search_categories),
            stringResource(Res.string.budget_move_find_category),
            listOf(SelectorItem("", noCategory)) + options.categories.map { (id, name) -> SelectorItem(id, name) },
            options.categoryGroups,
            ActualPickerSearch.CATEGORIES,
        ),
        draft.categoryIdDraft,
        {
            draft.categoryIdDraft = it.id
            onClose()
        },
        onClose,
    )
    ChoicePickerSheet(
        picking == ACCOUNT_FIELD,
        accountPickerContent(options.liveAccounts, draft.accountIdDraft),
        draft.accountIdDraft,
        {
            draft.accountIdDraft = it.id
            draft.clearEditError(ACCOUNT_FIELD)
            onClose()
        },
        onClose,
    )
}

@Composable
private fun SchedulePayeePicker(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: ScheduleEditDraft,
    options: ScheduleFormOptions,
    visible: Boolean,
    onClose: () -> Unit,
) {
    val payee = stringResource(Res.string.sync_field_payee)
    val scope = rememberCoroutineScope()
    val addTemplate = stringResource(Res.string.sync_schedule_title_create, NAME_SLOT)
    val recentTitle = stringResource(Res.string.selector_recent)
    val payeesTitle = stringResource(Res.string.menu_payees)
    var createFailed by remember { mutableStateOf(false) }
    var recentIds by remember(state.selectedBudgetId) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(state.selectedBudgetId) { recentIds = mobileSession.recentPayeeIds(state.selectedBudgetId) }
    val payeeItems = remember(options.payees) { options.payees.map { (id, name) -> SelectorItem(id, name) } }
    ChoicePickerSheet(
        visible,
        ChoicePickerContent(
            stringResource(Res.string.route_choose_payee),
            stringResource(Res.string.selector_search_payees),
            stringResource(Res.string.rules_find_field, payee.lowercase()),
            payeeItems,
            recentPayeeGroup(payeeItems, recentIds, recentTitle, payeesTitle),
        ),
        draft.listedPayee(options),
        {
            draft.payeeIdDraft = it.id
            draft.pickedPayeeName = it.label
            draft.clearEditError(PAYEE_FIELD)
            onClose()
        },
        onClose,
        create =
            ChoiceCreate({
                addTemplate.replace(NAME_SLOT, it)
            }, if (createFailed) stringResource(Res.string.session_payee_add_failed) else null) { name ->
                createFailed = false
                scope.launch {
                    val id =
                        mobileSession.budgetEdits.createBudgetPayee(
                            state.selectedBudgetId,
                            name,
                            state.encryptedPassword.takeIf { it.isNotBlank() },
                        )
                    if (id != null) {
                        draft.payeeIdDraft = id
                        draft.pickedPayeeName = name
                        draft.clearEditError(PAYEE_FIELD)
                        onClose()
                    } else {
                        createFailed = true
                    }
                }
            },
    )
}

private fun ScheduleEditDraft.listedPayee(options: ScheduleFormOptions) = options.payees.listedPayeeId(payeeIdDraft, pickedPayeeName)
