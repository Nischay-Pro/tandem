@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.SelectorBalances
import app.tandemforactual.ui.core.ui.SelectorSearchField
import app.tandemforactual.ui.core.ui.selectorChoices
import app.tandemforactual.ui.core.ui.selectorSearchDone
import app.tandemforactual.ui.core.ui.selectorSections
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.NoMatchesMessage
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus

/** What a picker lists: its title and search wording, the choices, their groups such as Recent, and how a search matches. */
internal class ChoicePickerContent(
    val title: String,
    val searchLabel: String,
    val searchPlaceholder: String,
    val values: List<SelectorItem>,
    val groups: List<SelectorGroup> = emptyList(),
    val search: ActualPickerSearch = ActualPickerSearch.PAYEES,
    val balances: SelectorBalances? = null,
)

/** Lets a picker offer to add what was typed, as long as no choice already has that name, as the search reads names; [error] shows when adding failed. */
internal class ChoiceCreate(
    val label: (String) -> String,
    val error: String? = null,
    val onCreate: (String) -> Unit,
)

/**
 * The one picker for a payee, category or account: a tall sheet over the form, or a centred window on wide screens,
 * with search on top, recent choices, the grouped list, a Create row for a new name and one "no matches" text.
 */
@Composable
internal fun ChoicePickerSheet(
    visible: Boolean,
    content: ChoicePickerContent,
    selectedId: String,
    onSelect: (SelectorItem) -> Unit,
    onDismiss: () -> Unit,
    create: ChoiceCreate? = null,
) {
    var query by rememberSaveable(visible) { mutableStateOf("") }
    val sections =
        remember(content.values, content.groups, query) { selectorSections(content.values, content.groups, query, content.search) }
    val typed = query.trim()
    val offered = create.takeIf { typed.isNotEmpty() && content.values.none { normalisedText(it.label) == normalisedText(typed) } }
    val choose = { item: SelectorItem ->
        query = ""
        onSelect(item)
    }
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            modifier = Modifier.fillMaxHeight(PICKER_SHEET_HEIGHT),
            scrollBody = false,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title = content.title, onClose = onDismiss) },
        ) {
            SelectorSearchField(content.searchLabel, content.searchPlaceholder, query, { query = it }) {
                selectorSearchDone(sections.matches, query, choose, offered?.let { { name: String -> it.onCreate(name) } })
            }
            offered?.error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                if (offered != null) {
                    item(key = "choice-create") {
                        ListRow(offered.label(typed), leading = RowLeading.Icon(Lucide.Plus), onClick = { offered.onCreate(typed) })
                    }
                }
                if (sections.matches.isEmpty() && offered == null) item(key = "choice-no-matches") { NoMatchesMessage() }
                selectorChoices(sections, { it.id == selectedId }, content.balances, choose)
            }
        }
    }
}

private const val PICKER_SHEET_HEIGHT = 0.9f
