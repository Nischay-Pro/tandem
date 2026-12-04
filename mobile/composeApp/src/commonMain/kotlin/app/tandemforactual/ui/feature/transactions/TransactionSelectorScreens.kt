@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.AccountIconTile
import app.tandemforactual.ui.core.ui.SelectorBalances
import app.tandemforactual.ui.core.ui.SelectorSearchField
import app.tandemforactual.ui.core.ui.filterSelectorItems
import app.tandemforactual.ui.core.ui.selectorChoices
import app.tandemforactual.ui.core.ui.selectorSearchDone
import app.tandemforactual.ui.core.ui.selectorSections
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.TransactionTypeChip
import app.tandemforactual.ui.design.templates.transactionTypeColor
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_no_accounts_found
import app.tandemforactual.ui.generated.resources.transactions_choose_account
import app.tandemforactual.ui.generated.resources.transactions_find_account
import app.tandemforactual.ui.generated.resources.transactions_find_item
import app.tandemforactual.ui.generated.resources.transactions_no_matches
import app.tandemforactual.ui.generated.resources.transactions_search_accounts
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
    onCreate: ((String) -> Unit)? = null,
    onSelect: (SelectorItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sections = remember(values, groups, query) { selectorSections(values, groups, query) }
    PageLazyColumn {
        if (values.size > 8) {
            item {
                SelectorSearchField(searchLabel, searchPlaceholder, query, { query = it }) {
                    selectorSearchDone(sections.matches, query, onSelect, onCreate)
                }
            }
        }
        topContent?.let { content -> item { content() } }
        if (sections.matches.isEmpty()) {
            item {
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
            (if (allowTransfer) listOf("Spending", "Income", "Transfer") else listOf("Spending", "Income")).forEach { choice ->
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
        "Income" -> stringResource(Res.string.transactions_type_income)
        "Transfer" -> stringResource(Res.string.transactions_type_transfer)
        "Spending" -> stringResource(Res.string.transactions_type_spending)
        else -> type
    }

@Composable
internal fun TransactionAccountPickerDialog(
    visible: Boolean,
    accounts: List<LiveAccountSummary>,
    selectedId: String,
    selectedName: String,
    live: Boolean,
    onSelect: (SelectorItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val values =
        if (live) {
            accounts.filter { !it.closed || it.id == selectedId }.map { SelectorItem(it.id, it.name) }
        } else {
            listOf("Checking", "Savings", "Credit card", "Cash").map { SelectorItem(it, it) }
        }
    val filtered = filterSelectorItems(values, query)
    val dismiss = {
        query = ""
        onDismiss()
    }
    TandemChoiceDialog(visible, dismiss) {
        SheetCard(
            scrollBody = false,
            modifier = Modifier.heightIn(max = 640.dp),
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.transactions_choose_account),
                    titleSize = TandemTypography.cardTitle,
                    onClose = dismiss,
                )
            },
        ) {
            if (values.size > 6) {
                TextFieldCard(
                    stringResource(Res.string.transactions_search_accounts),
                    query,
                    { query = it },
                    TextFieldOptions(placeholder = stringResource(Res.string.transactions_find_account)),
                )
            }
            if (filtered.isEmpty()) {
                EmptyState(stringResource(Res.string.bank_no_accounts_found), modifier = Modifier.padding(TandemSpacing.large))
            } else {
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    items(filtered, key = { "account-choice-${it.id}" }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                        ) {
                            if (live) {
                                val account = accounts.firstOrNull { it.id == item.id }
                                AccountIconTile(item.label, account?.kind, network = account?.cardNetwork)
                            }
                            Box(Modifier.weight(1f)) {
                                ChoiceRow(
                                    item.label,
                                    selected = if (live) selectedId == item.id else selectedName == item.label,
                                    onClick = {
                                        query = ""
                                        onSelect(item)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
