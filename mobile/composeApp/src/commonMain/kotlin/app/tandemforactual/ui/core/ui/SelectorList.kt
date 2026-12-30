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
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.matches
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

/**
 * Picker choices matching [query] as Actual's [search] picker matches them, best first. Pinned payees such as Recent
 * lead the list, as Actual's suggested payees do, and a searchable group's title counts as the category group name.
 */
internal fun filterSelectorItems(
    values: List<SelectorItem>,
    query: String,
    groups: List<SelectorGroup> = emptyList(),
    search: ActualPickerSearch = ActualPickerSearch.PAYEES,
): List<SelectorItem> {
    val titles = groups.filter(SelectorGroup::searchByTitle).flatMap { group -> group.items.map { it.id to group.title } }.toMap()
    val pinnedIds = groups.filter(SelectorGroup::pinned).flatMapTo(mutableSetOf()) { group -> group.items.map(SelectorItem::id) }
    val ordered = if (search == ActualPickerSearch.PAYEES) values.sortedBy { it.id !in pinnedIds } else values
    return search.matches(ordered, query, SelectorItem::label) { titles[it.id] }
}

/** The matches laid out under their groups; while searching, each list keeps the match order and a group heading repeats when the run breaks, as in Actual. */
internal fun selectorSections(
    values: List<SelectorItem>,
    groups: List<SelectorGroup>,
    query: String,
    search: ActualPickerSearch = ActualPickerSearch.PAYEES,
): SelectorSections {
    val matches = filterSelectorItems(values, query, groups, search)
    val matchIds = matches.mapTo(mutableSetOf(), SelectorItem::id)
    val pinned = groups.filter(SelectorGroup::pinned)
    val others = groups.filterNot(SelectorGroup::pinned)
    val groupedIds = groups.flatMapTo(mutableSetOf()) { group -> group.items.map(SelectorItem::id) }
    val searching = query.isNotEmpty()
    return SelectorSections(
        matches = matches,
        pinned = pinned.mapNotNull { group -> groupMatches(group, matches, matchIds, searching) },
        loose = matches.filterNot { it.id in groupedIds },
        grouped = if (searching) matchRuns(matches, others) else others.mapNotNull { groupMatches(it, matches, matchIds, false) },
    )
}

private fun groupMatches(
    group: SelectorGroup,
    matches: List<SelectorItem>,
    matchIds: Set<String>,
    searching: Boolean,
): Pair<SelectorGroup, List<SelectorItem>>? {
    val ids = group.items.mapTo(mutableSetOf(), SelectorItem::id)
    val items = if (searching) matches.filter { it.id in ids } else group.items.filter { it.id in matchIds }
    return items.takeIf { it.isNotEmpty() }?.let { group to it }
}

private fun matchRuns(
    matches: List<SelectorItem>,
    groups: List<SelectorGroup>,
): List<Pair<SelectorGroup, List<SelectorItem>>> {
    val groupOf = groups.reversed().flatMap { group -> group.items.map { it.id to group } }.toMap()
    val runs = mutableListOf<Pair<SelectorGroup, MutableList<SelectorItem>>>()
    matches.forEach { item ->
        val group = groupOf[item.id] ?: return@forEach
        if (runs.lastOrNull()?.first === group) runs.last().second += item else runs += group to mutableListOf(item)
    }
    return runs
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
    val options =
        TextFieldOptions(
            placeholder = placeholder,
            searchField = true,
            autoFocus = !focusedOnce,
            onSubmit = onDone,
            onFocusedChange = { focused -> if (focused) focusedOnce = true },
        )
    TextFieldCard(label, query, onQueryChange, options)
}

internal fun LazyListScope.selectorChoices(
    sections: SelectorSections,
    isSelected: (SelectorItem) -> Boolean,
    balances: SelectorBalances?,
    onSelect: (SelectorItem) -> Unit,
    bare: Boolean = false,
) {
    // While typing in a low window nothing stands between the search field and the first choice.
    val rows = if (bare) sections.rows.dropWhile { it !is SelectorRow.Choice } else sections.rows
    items(rows, key = SelectorRow::key, contentType = SelectorRow::contentType) { row ->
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
        onClick = { onSelect(item) },
    )
}
