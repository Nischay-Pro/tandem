@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.money.AvailableAmountPill
import app.tandemforactual.ui.design.rows.ListRowDivider
import app.tandemforactual.ui.design.rows.ListSectionHeader
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemReduceMotion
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
) {
    val rows: List<SelectorRow> = selectorRows(pinned, loose, grouped)
}

/** One lazy list item of a picker: a group's heading, the gap before ungrouped choices, or a choice. */
internal sealed class SelectorRow(
    val key: String,
    val contentType: String,
) {
    class Header(
        key: String,
        val title: String,
    ) : SelectorRow(key, "selector-header")

    class Gap(
        key: String,
    ) : SelectorRow(key, "selector-gap")

    class Choice(
        key: String,
        val item: SelectorItem,
    ) : SelectorRow(key, "selector-choice")
}

private fun selectorRows(
    pinned: List<Pair<SelectorGroup, List<SelectorItem>>>,
    loose: List<SelectorItem>,
    grouped: List<Pair<SelectorGroup, List<SelectorItem>>>,
): List<SelectorRow> {
    val keys = mutableSetOf<String>()
    val rows = mutableListOf<SelectorRow>()
    val addGroup = { group: SelectorGroup, items: List<SelectorItem> ->
        val prefix = "selector-group-${group.key}"
        if (group.title.isNotEmpty()) rows += SelectorRow.Header(uniqueKey(keys, prefix), group.title)
        items.mapTo(rows) { SelectorRow.Choice(uniqueKey(keys, "$prefix:${it.id}"), it) }
    }
    pinned.forEach { (group, items) -> addGroup(group, items) }
    if (pinned.isNotEmpty() && loose.isNotEmpty()) rows += SelectorRow.Gap("selector-loose-gap")
    loose.mapTo(rows) { SelectorRow.Choice(uniqueKey(keys, "selector-loose:${it.id}"), it) }
    grouped.forEach { (group, items) -> addGroup(group, items) }
    return rows
}

private fun uniqueKey(
    keys: MutableSet<String>,
    base: String,
): String = generateSequence(0) { it + 1 }.map { if (it == 0) base else "$base#$it" }.first(keys::add)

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
    items(sections.rows, key = SelectorRow::key, contentType = SelectorRow::contentType) { row ->
        Column(tandemListItemModifier(tandemReduceMotion)) {
            when (row) {
                is SelectorRow.Header -> {
                    ListSectionHeader(row.title)
                }

                is SelectorRow.Gap -> {
                    Spacer(Modifier.height(TandemSpacing.medium))
                }

                is SelectorRow.Choice -> {
                    SelectorChoice(row.item, isSelected(row.item), balances, onSelect)
                    ListRowDivider()
                }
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
