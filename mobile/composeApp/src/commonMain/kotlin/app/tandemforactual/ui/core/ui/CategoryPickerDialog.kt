@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography

/** What a category picker dialog lists and how it reads. */
internal class CategoryPickerContent(
    val title: String,
    val searchLabel: String,
    val searchPlaceholder: String,
    val noMatches: String,
    val values: List<SelectorItem>,
    val groups: List<SelectorGroup>,
    val balances: SelectorBalances?,
)

/** The transaction category picker's grouped, searchable list with each category's balance, as a dialog. */
@Composable
internal fun CategoryPickerDialog(
    visible: Boolean,
    content: CategoryPickerContent,
    selectedId: String,
    onSelect: (SelectorItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(visible) { mutableStateOf("") }
    val sections = remember(content.values, content.groups, query) { selectorSections(content.values, content.groups, query) }
    val choose = { item: SelectorItem ->
        query = ""
        onSelect(item)
    }
    TandemChoiceDialog(visible, onDismiss) {
        SheetCard(
            scrollBody = false,
            modifier = Modifier.heightIn(max = 640.dp),
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title = content.title, titleSize = TandemTypography.cardTitle, onClose = onDismiss) },
        ) {
            if (content.values.size > 8) {
                SelectorSearchField(content.searchLabel, content.searchPlaceholder, query, { query = it }) {
                    selectorSearchDone(sections.matches, query, choose, null)
                }
            }
            if (sections.matches.isEmpty()) {
                EmptyState(content.noMatches, modifier = Modifier.padding(TandemSpacing.large))
            } else {
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    selectorChoices(sections, { it.id == selectedId }, content.balances, choose)
                }
            }
        }
    }
}
