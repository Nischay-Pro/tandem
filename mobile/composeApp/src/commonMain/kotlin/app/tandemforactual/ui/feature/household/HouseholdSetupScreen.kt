@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.household

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.budgetPeople
import app.tandemforactual.data.planning.Household
import app.tandemforactual.ui.core.MAX_PEOPLE
import app.tandemforactual.ui.core.MAX_PERSON_NAME_LENGTH
import app.tandemforactual.ui.core.format.platformDeviceSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.ui.UnsavedChangesGuard
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.CheckBoxRow
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.wholePercentSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_setup_accounts
import app.tandemforactual.ui.generated.resources.household_setup_accounts_detail
import app.tandemforactual.ui.generated.resources.household_setup_add_person
import app.tandemforactual.ui.generated.resources.household_setup_cancel
import app.tandemforactual.ui.generated.resources.household_setup_joint
import app.tandemforactual.ui.generated.resources.household_setup_name
import app.tandemforactual.ui.generated.resources.household_setup_people
import app.tandemforactual.ui.generated.resources.household_setup_people_detail
import app.tandemforactual.ui.generated.resources.household_setup_remove_person
import app.tandemforactual.ui.generated.resources.household_setup_save
import app.tandemforactual.ui.generated.resources.household_setup_share
import app.tandemforactual.ui.generated.resources.household_setup_share_placeholder
import app.tandemforactual.ui.generated.resources.household_setup_shared
import app.tandemforactual.ui.generated.resources.household_setup_shared_detail
import app.tandemforactual.ui.generated.resources.household_setup_shares_invalid
import app.tandemforactual.ui.generated.resources.household_setup_stop
import app.tandemforactual.ui.generated.resources.household_setup_stop_message
import app.tandemforactual.ui.generated.resources.household_setup_stop_title
import app.tandemforactual.ui.generated.resources.household_unnamed_person
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserPlus
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Names the people sharing the budget, whose accounts are whose, and which categories are shared costs. */
@Composable
internal fun HouseholdSetupScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    accounts: List<LiveAccountSummary>,
    groups: List<LiveCategoryGroupSummary>,
) {
    val existing = mobileSession.planning.household
    val opened = remember(state.selectedBudgetId) { existing }
    val draft = remember(state.selectedBudgetId) { HouseholdDraft.from(opened) }
    val baseline = remember(state.selectedBudgetId) { draft.build() }
    UnsavedChangesGuard(state, AppRoute.HOUSEHOLD_SETUP, draft.build() != baseline)
    LaunchedEffect(state.selectedBudgetId) {
        if (opened != null) return@LaunchedEffect
        val names = runCatching { mobileSession.apiClient.budgetPeople(state.selectedBudgetId) }.getOrNull().orEmpty().map { it.name }
        draft.suggestNames(names)
    }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var confirmingStop by remember { mutableStateOf(false) }

    fun finish(household: Household?) {
        saving = true
        scope.launch {
            try {
                if (mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.saveHousehold(budget, household) }) {
                    state.unsavedChangesRoute = null
                    navigation.back()
                }
            } finally {
                saving = false
            }
        }
    }
    NumberKeypadPage(platformDeviceSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            PeopleCard(draft)
            AccountsCard(draft, accounts.filter { !it.offBudget && !it.closed })
            SharedCostsCard(draft, groups.filter { !it.isIncome })
            TandemActionButton(
                stringResource(Res.string.household_setup_save),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = draft.valid && !state.readOnlyMode,
                loading = saving,
            ) { if (!saving && keypad.commit()) finish(draft.build()) }
            if (existing != null) {
                TandemActionButton(
                    stringResource(Res.string.household_setup_stop),
                    TandemActionButtonTone.DESTRUCTIVE,
                    Modifier.fillMaxWidth(),
                    enabled = !state.readOnlyMode && !saving,
                    icon = Lucide.Trash2,
                ) { confirmingStop = true }
            }
        }
    }
    if (confirmingStop) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.household_setup_stop_title),
            message = stringResource(Res.string.household_setup_stop_message),
            confirmLabel = stringResource(Res.string.household_setup_stop),
            dismissLabel = stringResource(Res.string.household_setup_cancel),
            onDismissRequest = { confirmingStop = false },
        ) {
            confirmingStop = false
            finish(null)
        }
    }
}

@Composable
private fun PeopleCard(draft: HouseholdDraft) {
    val people = draft.people
    SectionCard(stringResource(Res.string.household_setup_people), stringResource(Res.string.household_setup_people_detail)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            val keypad = currentNumberKeypad()
            people.forEachIndexed { index, person ->
                key(person.id) {
                    if (index > 0) DividerLine()
                    TextFieldCard(
                        stringResource(Res.string.household_setup_name),
                        person.name,
                        { person.name = it.take(MAX_PERSON_NAME_LENGTH) },
                        TextFieldOptions(placeholder = stringResource(Res.string.household_unnamed_person, index + 1)),
                    )
                    FormNumberField(
                        "share.${person.id}",
                        stringResource(Res.string.household_setup_share),
                        wholePercentSpec(),
                        person.share.ifEmpty { null },
                        { person.share = it.orEmpty() },
                        placeholder = stringResource(Res.string.household_setup_share_placeholder),
                    )
                    if (people.size > 2) {
                        TandemActionButton(
                            stringResource(Res.string.household_setup_remove_person),
                            TandemActionButtonTone.NEUTRAL,
                            Modifier.fillMaxWidth(),
                            icon = Lucide.Trash2,
                        ) {
                            keypad.close()
                            draft.remove(person)
                        }
                    }
                }
            }
            if (!draft.sharesValid) {
                Text(
                    stringResource(Res.string.household_setup_shares_invalid),
                    color = tandemPalette.negative,
                    fontSize = TandemTypography.label,
                )
            }
            if (people.size < MAX_PEOPLE) {
                TandemActionButton(
                    stringResource(Res.string.household_setup_add_person),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    icon = Lucide.UserPlus,
                ) { draft.add() }
            }
        }
    }
}

@Composable
private fun AccountsCard(
    draft: HouseholdDraft,
    accounts: List<LiveAccountSummary>,
) {
    if (accounts.isEmpty()) return
    val options =
        listOf("" to stringResource(Res.string.household_setup_joint)) +
            draft.people.mapIndexed { index, person ->
                person.id to person.name.trim().ifBlank { stringResource(Res.string.household_unnamed_person, index + 1) }
            }
    SectionCard(stringResource(Res.string.household_setup_accounts), stringResource(Res.string.household_setup_accounts_detail)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            accounts.forEach { account ->
                Text(account.name, color = tandemPalette.text, fontSize = TandemTypography.label)
                WrappingFilterPills(options, draft.owners[account.id].orEmpty(), { owner -> draft.setOwner(account.id, owner) })
            }
        }
    }
}

@Composable
private fun SharedCostsCard(
    draft: HouseholdDraft,
    groups: List<LiveCategoryGroupSummary>,
) {
    val categories = groups.flatMap { group -> group.categories.map { it to group.name } }
    if (categories.isEmpty()) return
    SectionCard(stringResource(Res.string.household_setup_shared), stringResource(Res.string.household_setup_shared_detail)) {
        categories.forEachIndexed { index, (category, groupName) ->
            if (index > 0) DividerLine()
            CheckBoxRow(category.name, groupName, category.id in draft.shared, enabled = true) { checked ->
                if (checked) draft.shared.add(category.id) else draft.shared.remove(category.id)
            }
        }
    }
}
