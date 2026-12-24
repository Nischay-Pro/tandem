@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_choose_account
import app.tandemforactual.ui.generated.resources.transactions_find_account
import app.tandemforactual.ui.generated.resources.transactions_search_accounts
import org.jetbrains.compose.resources.stringResource

/** What the shared picker lists for accounts: on budget, off budget and closed ones under their headings. */
@Composable
internal fun accountPickerContent(
    accounts: List<LiveAccountSummary>,
    selectedId: String,
): ChoicePickerContent {
    val sections = remember(accounts, selectedId) { accountPickerSections(accounts, selectedId, "") }
    val titles = sections.map { (section, _) -> stringResource(section.title) }
    val title = stringResource(Res.string.transactions_choose_account)
    val label = stringResource(Res.string.transactions_search_accounts)
    val placeholder = stringResource(Res.string.transactions_find_account)
    return remember(sections, titles, title, label, placeholder) {
        val groups =
            sections.mapIndexed { index, (_, members) ->
                SelectorGroup(titles[index], members.map { SelectorItem(it.id, it.name) })
            }
        ChoicePickerContent(title, label, placeholder, groups.flatMap { it.items }, groups, ActualPickerSearch.NAMES)
    }
}
