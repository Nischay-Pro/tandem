@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.hasMoreToSearch
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.SelectorBalances
import app.tandemforactual.ui.core.ui.SelectorSearchField
import app.tandemforactual.ui.core.ui.accountPickerContent
import app.tandemforactual.ui.core.ui.selectorChoices
import app.tandemforactual.ui.core.ui.selectorSearchDone
import app.tandemforactual.ui.core.ui.selectorSections
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.TransactionTypeChip
import app.tandemforactual.ui.design.templates.transactionTypeColor
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.selector_more_payees
import app.tandemforactual.ui.generated.resources.transactions_find_item
import app.tandemforactual.ui.generated.resources.transactions_no_matches
import app.tandemforactual.ui.generated.resources.transactions_search_items
import app.tandemforactual.ui.generated.resources.transactions_type_income
import app.tandemforactual.ui.generated.resources.transactions_type_spending
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import org.jetbrains.compose.resources.stringResource

/** A full-page picker; long lists get a focused search whose Done picks the only match or adds what was typed. */
@Composable
internal fun SelectorScreen(
    values: List<SelectorItem>,
    selected: String,
    live: Boolean = false,
    topContent: (@Composable () -> Unit)? = null,
    noMatches: (@Composable (String) -> Unit)? = null,
    groups: List<SelectorGroup> = emptyList(),
    searchLabel: String = stringResource(Res.string.transactions_search_items),
    searchPlaceholder: String = stringResource(Res.string.transactions_find_item),
    balances: SelectorBalances? = null,
    search: ActualPickerSearch = ActualPickerSearch.PAYEES,
    onCreate: ((String) -> Unit)? = null,
    onSelect: (SelectorItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sections = remember(values, groups, query, search) { selectorSections(values, groups, query, search) }
    PageLazyColumn(verticalSpacing = TandemSpacing.xxSmall) {
        if (values.size > PICKER_SEARCH_THRESHOLD) {
            item(key = "selector-search") {
                Box(Modifier.padding(bottom = TandemSpacing.medium)) {
                    SelectorSearchField(searchLabel, searchPlaceholder, query, { query = it }, page = true) {
                        selectorSearchDone(sections.matches, query, onSelect, onCreate)
                    }
                }
            }
        }
        topContent?.let { content -> item(key = "selector-top") { Box(Modifier.padding(bottom = TandemSpacing.medium)) { content() } } }
        if (sections.matches.isEmpty()) {
            item(key = "selector-empty") {
                if (noMatches != null) {
                    noMatches(query)
                } else {
                    SurfaceCard {
                        EmptyState(stringResource(Res.string.transactions_no_matches), modifier = Modifier.padding(TandemSpacing.large))
                    }
                }
            }
        } else {
            selectorChoices(sections, { item -> selected == if (live) item.id else item.label }, balances, onSelect)
            if (search.hasMoreToSearch(sections.matches.size)) {
                item(key = "selector-more") { InlineMessage(stringResource(Res.string.selector_more_payees), InlineMessageKind.INFO) }
            }
        }
    }
}

@Composable
internal fun TransactionTypePicker(
    type: String,
    allowTransfer: Boolean = false,
    onBeforeOpen: () -> Unit = {},
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.Center) {
        TransactionTypeChip(type, transactionTypeLabel(type)) {
            onBeforeOpen()
            expanded = true
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (if (allowTransfer) listOf(SPENDING, INCOME, TRANSFER) else listOf(SPENDING, INCOME)).forEach { choice ->
                DropdownMenuItem(
                    onClick = {
                        expanded = false
                        onSelect(choice)
                    },
                ) {
                    Text(
                        transactionTypeLabel(choice),
                        color = transactionTypeColor(choice, tandemPalette),
                        fontSize = TandemTypography.compactBody,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** The transaction type in the device language; [type] stays the English value the form stores. */
@Composable
internal fun transactionTypeLabel(type: String): String =
    when (type) {
        INCOME -> stringResource(Res.string.transactions_type_income)
        TRANSFER -> stringResource(Res.string.transactions_type_transfer)
        SPENDING -> stringResource(Res.string.transactions_type_spending)
        else -> type
    }

@Composable
internal fun TransactionAccountPickerDialog(
    visible: Boolean,
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    selectedName: String,
    onSelect: (SelectorItem) -> Unit,
    onDismiss: () -> Unit,
) {
    ChoicePickerSheet(visible, accountPickerContent(accounts, selectedId), selectedId, onSelect, onDismiss)
}
