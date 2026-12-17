@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.ListSectionHeader
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_no_accounts_found
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import app.tandemforactual.ui.generated.resources.menu_closed_accounts
import app.tandemforactual.ui.generated.resources.transactions_choose_account
import app.tandemforactual.ui.generated.resources.transactions_find_account
import app.tandemforactual.ui.generated.resources.transactions_search_accounts
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The account picker's headings, in Actual's order: on budget, off budget, then closed accounts. */
internal enum class AccountPickerSection(
    val title: StringResource,
) {
    ON_BUDGET(Res.string.bank_on_budget),
    OFF_BUDGET(Res.string.bank_off_budget),
    CLOSED(Res.string.menu_closed_accounts),
}

/**
 * The accounts the picker lists under each heading, each in its saved order, matching [query]: open accounts, plus a
 * closed one only when it's [selectedId].
 */
internal fun accountPickerSections(
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    query: String,
): List<Pair<AccountPickerSection, List<LiveAccountSummary>>> {
    val needle = query.trim()
    val grouped =
        accounts
            .filter { (!it.closed || it.id == selectedId) && it.name.contains(needle, ignoreCase = true) }
            .groupBy {
                when {
                    it.closed -> AccountPickerSection.CLOSED
                    it.offBudget -> AccountPickerSection.OFF_BUDGET
                    else -> AccountPickerSection.ON_BUDGET
                }
            }
    return AccountPickerSection.entries.mapNotNull { section ->
        grouped[section]?.let { section to it.sortedWith(compareBy(nullsLast()) { account -> account.sortOrder }) }
    }
}

/** The searchable account picker, under Actual's On budget, Off budget and Closed accounts headings. */
@Composable
internal fun AccountPickerDialog(
    visible: Boolean,
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    onSelect: (LiveAccountSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sections = remember(accounts, selectedId, query) { accountPickerSections(accounts, selectedId, query) }
    val dismiss = {
        query = ""
        onDismiss()
    }
    TandemChoiceDialog(visible, dismiss) {
        SheetCard(
            scrollBody = false,
            modifier = Modifier.heightIn(max = PICKER_DIALOG_MAX_HEIGHT),
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.transactions_choose_account),
                    titleSize = TandemTypography.cardTitle,
                    onClose = dismiss,
                )
            },
        ) {
            if (accounts.count { !it.closed || it.id == selectedId } > ACCOUNT_SEARCH_THRESHOLD) {
                TextFieldCard(
                    stringResource(Res.string.transactions_search_accounts),
                    query,
                    { query = it },
                    TextFieldOptions(placeholder = stringResource(Res.string.transactions_find_account)),
                )
            }
            if (sections.isEmpty()) {
                EmptyState(stringResource(Res.string.bank_no_accounts_found), modifier = Modifier.padding(TandemSpacing.large))
            } else {
                AccountPickerList(
                    sections,
                    selectedId,
                    Modifier.weight(1f, fill = false),
                ) { account ->
                    query = ""
                    onSelect(account)
                }
            }
        }
    }
}

@Composable
private fun AccountPickerList(
    sections: List<Pair<AccountPickerSection, List<LiveAccountSummary>>>,
    selectedId: String,
    modifier: Modifier,
    onSelect: (LiveAccountSummary) -> Unit,
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        sections.forEach { (section, members) ->
            item(key = "account-section-${section.name}", contentType = "account-section") {
                ListSectionHeader(stringResource(section.title))
            }
            items(members, key = { "account-choice-${it.id}" }, contentType = { "account-choice" }) { account ->
                ListRow(
                    account.name,
                    leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name, account.kind)),
                    options = ListRowOptions(selected = selectedId == account.id, showChevron = false),
                    onClick = { onSelect(account) },
                )
            }
        }
    }
}

private const val ACCOUNT_SEARCH_THRESHOLD = 6
