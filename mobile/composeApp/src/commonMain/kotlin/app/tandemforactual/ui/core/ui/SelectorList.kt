@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.AvailableAmountPill
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.amount_pill_available
import app.tandemforactual.ui.generated.resources.amount_pill_overspent
import org.jetbrains.compose.resources.stringResource

/** A picker's choices in the order they're drawn: pinned groups such as Recent, loose choices, then the other groups. */
internal data class SelectorSections(
    val matches: List<SelectorItem>,
    val pinned: List<Pair<SelectorGroup, List<SelectorItem>>>,
    val loose: List<SelectorItem>,
    val grouped: List<Pair<SelectorGroup, List<SelectorItem>>>,
)

/** How a picker shows each choice's available amount. */
internal class SelectorBalances(
    val format: (Long) -> String,
    val privacyModeEnabled: Boolean,
    val fractionDigits: Int,
    val statusColors: Boolean,
)

/** Category balances the way the budget shows them, honouring privacy mode and status colours. */
internal fun AppState.categoryBalances(): SelectorBalances =
    SelectorBalances(
        format = { formatCurrency(it) },
        privacyModeEnabled = privacyModeEnabled,
        fractionDigits = currencyFractionDigitsForDisplay,
        statusColors = budgetStatusColors,
    )

/** Filters picker choices by name, or by a searchable group's title, ignoring accidental outer spaces. */
internal fun filterSelectorItems(
    values: List<SelectorItem>,
    query: String,
    groups: List<SelectorGroup> = emptyList(),
): List<SelectorItem> {
    val needle = query.trim()
    if (needle.isEmpty()) return values
    val inMatchingGroups =
        groups
            .filter { it.searchByTitle && it.title.contains(needle, ignoreCase = true) }
            .flatMapTo(mutableSetOf()) { group -> group.items.map(SelectorItem::id) }
    return values.filter { it.label.contains(needle, ignoreCase = true) || it.id in inMatchingGroups }
}

internal fun selectorSections(
    values: List<SelectorItem>,
    groups: List<SelectorGroup>,
    query: String,
): SelectorSections {
    val matches = filterSelectorItems(values, query, groups)
    val matchIds = matches.mapTo(mutableSetOf(), SelectorItem::id)
    val withItems =
        groups.mapNotNull { group ->
            group.items
                .filter { it.id in matchIds }
                .takeIf { it.isNotEmpty() }
                ?.let { group to it }
        }
    val groupedIds = withItems.flatMapTo(mutableSetOf()) { (_, items) -> items.map(SelectorItem::id) }
    return SelectorSections(
        matches = matches,
        pinned = withItems.filter { it.first.pinned },
        loose = matches.filterNot { it.id in groupedIds },
        grouped = withItems.filterNot { it.first.pinned },
    )
}

/** Done in a picker's search picks the only match, or adds what was typed when nothing matches. */
internal fun selectorSearchDone(
    matches: List<SelectorItem>,
    query: String,
    onSelect: (SelectorItem) -> Unit,
    onCreate: ((String) -> Unit)?,
): Boolean {
    val single = matches.distinctBy(SelectorItem::id).singleOrNull()
    when {
        single != null -> onSelect(single)
        matches.isEmpty() && query.isNotBlank() && onCreate != null -> onCreate(query.trim())
        else -> return false
    }
    return true
}

/** A picker's search, focused when it first shows; once focused it doesn't take focus again when scrolled back into view. */
@Composable
internal fun SelectorSearchField(
    label: String,
    placeholder: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    TextFieldCard(
        label,
        query,
        onQueryChange,
        TextFieldOptions(
            placeholder = placeholder,
            autoFocus = !focusedOnce,
            onSubmit = onDone,
            onFocusedChange = { focused -> if (focused) focusedOnce = true },
        ),
    )
}

internal fun LazyListScope.selectorChoices(
    sections: SelectorSections,
    isSelected: (SelectorItem) -> Boolean,
    balances: SelectorBalances?,
    onSelect: (SelectorItem) -> Unit,
) {
    sections.pinned.forEach { (group, items) -> selectorGroup(group, items, isSelected, balances, onSelect) }
    if (sections.loose.isNotEmpty()) {
        item(key = "selector-loose") {
            SurfaceCard {
                sections.loose.forEachIndexed { index, item ->
                    if (index > 0) DividerLine()
                    SelectorChoice(item, isSelected(item), balances, onSelect)
                }
            }
        }
    }
    sections.grouped.forEach { (group, items) -> selectorGroup(group, items, isSelected, balances, onSelect) }
}

private fun LazyListScope.selectorGroup(
    group: SelectorGroup,
    groupItems: List<SelectorItem>,
    isSelected: (SelectorItem) -> Boolean,
    balances: SelectorBalances?,
    onSelect: (SelectorItem) -> Unit,
) {
    item(key = "selector-group-${group.key}") {
        SectionCard(group.title) {
            groupItems.forEachIndexed { index, item ->
                if (index > 0) DividerLine()
                SelectorChoice(item, isSelected(item), balances, onSelect)
            }
        }
    }
}

@Composable
private fun SelectorChoice(
    item: SelectorItem,
    selected: Boolean,
    balances: SelectorBalances?,
    onSelect: (SelectorItem) -> Unit,
) {
    val balance = item.balanceMinor
    val spokenBalance =
        if (balance != null && balances != null && !balances.privacyModeEnabled) {
            val label = if (balance < 0) Res.string.amount_pill_overspent else Res.string.amount_pill_available
            stringResource(label, balances.format(balance))
        } else {
            null
        }
    ChoiceRow(
        item.label,
        selected = selected,
        trailing =
            if (balance != null && balances != null) {
                {
                    AvailableAmountPill(
                        balances.format(balance),
                        isOverspent = balance < 0,
                        privacyModeEnabled = balances.privacyModeEnabled,
                        fractionDigits = balances.fractionDigits,
                        statusColors = balances.statusColors,
                    )
                }
            } else {
                null
            },
        contentDescription = listOfNotNull(item.label, spokenBalance).joinToString(", "),
        embedded = true,
        onClick = { onSelect(item) },
    )
}
