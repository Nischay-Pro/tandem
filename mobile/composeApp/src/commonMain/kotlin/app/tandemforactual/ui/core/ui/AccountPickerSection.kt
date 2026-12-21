package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import app.tandemforactual.ui.generated.resources.menu_closed_accounts
import org.jetbrains.compose.resources.StringResource

/** The account picker's headings, in Actual's order: on budget, off budget, then closed accounts. */
internal enum class AccountPickerSection(
    val title: StringResource,
) {
    ON_BUDGET(Res.string.bank_on_budget),
    OFF_BUDGET(Res.string.bank_off_budget),
    CLOSED(Res.string.menu_closed_accounts),
}

/**
 * The accounts the picker lists under each heading, each in its saved order, holding [query] with accents ignored as in
 * Actual's account picker: open accounts, plus a closed one only when it's [selectedId].
 */
internal fun accountPickerSections(
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    query: String,
): List<Pair<AccountPickerSection, List<LiveAccountSummary>>> {
    val grouped =
        ActualPickerSearch.NAMES
            .matches(accounts.filter { !it.closed || it.id == selectedId }, query.trim(), LiveAccountSummary::name)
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
