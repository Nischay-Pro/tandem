@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.hasMoreToSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalCloseButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.choice_sheet_clear
import app.tandemforactual.ui.generated.resources.choice_sheet_done
import app.tandemforactual.ui.generated.resources.choice_sheet_filter
import app.tandemforactual.ui.generated.resources.choice_sheet_none_picked
import app.tandemforactual.ui.generated.resources.choice_sheet_picked
import app.tandemforactual.ui.generated.resources.choice_sheet_search
import app.tandemforactual.ui.generated.resources.selector_more_payees
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Below this window height the picker merges its header with the search field and scrolls everything else. */
private const val COMPACT_CHOICE_HEIGHT_DP = 420f

/** At this text size, or in a window narrower than the width, the compact header puts the search field on its own line. */
private const val TIGHT_CHOICE_FONT_SCALE = 1.5f
private const val TIGHT_CHOICE_WIDTH_DP = 360f

/** The [options] whose label fits the search [query], in the order Actual's [search] picker lists them. */
internal fun choiceMatches(
    options: List<Pair<String, String>>,
    query: String,
    search: ActualPickerSearch,
): List<Pair<String, String>> = search.matches(options, query, { it.second })

/** Picks any number of items from a list; choosing none means all of them. Search matches as Actual's [search] picker does. */
@Composable
internal fun ChoiceSheet(
    title: String,
    options: List<Pair<String, String>>,
    initial: Set<String>,
    onDismiss: () -> Unit,
    search: ActualPickerSearch = ActualPickerSearch.NAMES,
    onDone: (Set<String>) -> Unit,
) {
    var chosen by remember(title) { mutableStateOf(initial) }
    var query by remember(title) { mutableStateOf("") }
    val window = currentWindowSizeInfo()
    val compact = window.heightDp < COMPACT_CHOICE_HEIGHT_DP
    val tight = LocalDensity.current.fontScale >= TIGHT_CHOICE_FONT_SCALE || window.widthDp < TIGHT_CHOICE_WIDTH_DP
    val field: @Composable () -> Unit = {
        ChoiceSearchField(query, { query = it })
    }
    val actions = ChoiceHeaderActions(chosen.isNotEmpty(), { chosen = emptySet() }, { onDone(chosen) }, onDismiss)
    val searchable = options.size > PICKER_SEARCH_THRESHOLD
    val sheetActions: @Composable ColumnScope.() -> Unit = {
        ChoiceSheetActions(canClear = actions.canClear, onClear = actions.onClear, onDone = actions.onDone)
    }
    // In a low window the buttons stand beside the search, or under it when tight, instead of at the sheet's foot.
    val lowField: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            field()
            if (compact && tight && !keyboardCrampsPage()) ChoiceButtonRow(actions)
        }
    }
    val lowHeader: @Composable ColumnScope.() -> Unit = {
        ChoiceCaption(title)
        if (!searchable) ChoiceButtonRow(actions)
    }
    TandemTaskSheet(visible = true, onDismissRequest = onDismiss, onDismissed = {}) {
        SearchSheetCard(
            title,
            onDismiss,
            field = lowField.takeIf { searchable },
            frame =
                SearchSheetFrame(
                    modifier = if (compact) Modifier.semantics { paneTitle = title } else Modifier,
                    header = lowHeader.takeIf { compact },
                    actions = sheetActions.takeUnless { compact },
                    spacing = TandemSpacing.medium,
                ),
            fieldEnd = { typing -> ChoiceFieldEnd(actions, typing, compact, tight) },
        ) {
            val matches = choiceMatches(options, query, search)
            val listHeight = if (compact) Dp.Unspecified else 360.dp
            Column(Modifier.weight(1f, fill = false).heightIn(max = listHeight).verticalScroll(rememberScrollState())) {
                ChoiceRows(matches, chosen, search.hasMoreToSearch(matches.size)) { chosen = it }
                if (compact) ChoicePickedCount(title, chosen.size)
            }
            if (!compact) ChoicePickedCount(title, chosen.size)
        }
    }
}

private class ChoiceHeaderActions(
    val canClear: Boolean,
    val onClear: () -> Unit,
    val onDone: () -> Unit,
    val onClose: () -> Unit,
)

@Composable
private fun ChoiceSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.choice_sheet_search),
        query,
        onQueryChange,
        TextFieldOptions(placeholder = stringResource(Res.string.choice_sheet_filter), searchField = true),
    )
}

/** The picker's name in a low window, where the full header would take the choices' room. */
@Composable
private fun ChoiceCaption(title: String) {
    Text(
        title,
        Modifier.semantics { heading() },
        color = tandemPalette.text,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.Bold,
    )
}

/** What stands beside the search field: Done while typing, and in a low window Clear, Done and close otherwise. */
@Composable
private fun ChoiceFieldEnd(
    actions: ChoiceHeaderActions,
    typing: Boolean,
    compact: Boolean,
    tight: Boolean,
) {
    val low = !typing && compact && !tight
    if (low) ChoiceClearButton(actions)
    if (typing || low) ChoiceDoneButton(actions)
    if (low) TandemModalCloseButton(onClick = actions.onClose)
}

/** Clear, Done and close on their own line, for a low window with no room beside the search. */
@Composable
private fun ChoiceButtonRow(actions: ChoiceHeaderActions) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoiceClearButton(actions)
        ChoiceDoneButton(actions)
        TandemModalCloseButton(onClick = actions.onClose)
    }
}

@Composable
private fun ChoiceClearButton(actions: ChoiceHeaderActions) {
    TandemActionButton(
        stringResource(Res.string.choice_sheet_clear),
        TandemActionButtonTone.NEUTRAL,
        enabled = actions.canClear,
        onClick = actions.onClear,
    )
}

@Composable
private fun ChoiceDoneButton(actions: ChoiceHeaderActions) {
    TandemActionButton(stringResource(Res.string.choice_sheet_done), TandemActionButtonTone.PRIMARY, onClick = actions.onDone)
}

@Composable
private fun ChoicePickedCount(
    title: String,
    count: Int,
) {
    Text(
        if (count == 0) {
            stringResource(Res.string.choice_sheet_none_picked, title.lowercase())
        } else {
            pluralStringResource(Res.plurals.choice_sheet_picked, count, count)
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
}

@Composable
private fun ColumnScope.ChoiceRows(
    matches: List<Pair<String, String>>,
    chosen: Set<String>,
    hasMore: Boolean,
    onChosen: (Set<String>) -> Unit,
) {
    val palette = tandemPalette
    matches.forEach { (id, label) ->
        val selected = id in chosen
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_TARGET)
                .toggleable(value = selected, role = Role.Checkbox) { onChosen(if (it) chosen + id else chosen - id) }
                .padding(vertical = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), color = palette.text, fontSize = TandemTypography.body)
            if (selected) Icon(Lucide.Check, null, Modifier.size(TandemIconSize.medium), tint = palette.accent)
        }
    }
    if (hasMore) InlineMessage(stringResource(Res.string.selector_more_payees), InlineMessageKind.INFO)
}

@Composable
private fun ChoiceSheetActions(
    canClear: Boolean,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    SheetActions(
        label = stringResource(Res.string.choice_sheet_done),
        onClick = onDone,
        secondary =
            SheetSecondary(stringResource(Res.string.choice_sheet_clear), onClear, canClear),
    )
}
