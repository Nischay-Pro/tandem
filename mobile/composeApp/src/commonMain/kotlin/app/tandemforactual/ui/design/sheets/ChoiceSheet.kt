@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.movableContentOf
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
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.hasMoreToSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalCloseButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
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
    val searchable = options.size > PICKER_SEARCH_THRESHOLD
    val searchField =
        remember(title) {
            movableContentOf<Modifier> { modifier ->
                Box(modifier) {
                    TextFieldCard(
                        stringResource(Res.string.choice_sheet_search),
                        query,
                        { query = it },
                        TextFieldOptions(placeholder = stringResource(Res.string.choice_sheet_filter), searchField = true),
                    )
                }
            }
        }
    val actions: @Composable ColumnScope.() -> Unit = {
        ChoiceSheetActions(canClear = chosen.isNotEmpty(), onClear = { chosen = emptySet() }, onDone = { onDone(chosen) })
    }
    TandemTaskSheet(visible = true, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            modifier = if (compact) Modifier.semantics { paneTitle = title } else Modifier,
            scrollBody = compact,
            header = {
                if (compact) {
                    CompactChoiceHeader(
                        title,
                        if (searchable) searchField else null,
                        tight,
                        ChoiceHeaderActions(chosen.isNotEmpty(), { chosen = emptySet() }, { onDone(chosen) }, onDismiss),
                    )
                } else {
                    TandemModalHeader(title, onClose = onDismiss)
                }
            },
            actions = if (compact) null else actions,
        ) {
            if (searchable && !compact) searchField(Modifier)
            val matches = choiceMatches(options, query, search)
            val rows: @Composable ColumnScope.() -> Unit = {
                ChoiceRows(matches, chosen, search.hasMoreToSearch(matches.size)) { chosen = it }
            }
            if (compact) {
                Column(content = rows)
            } else {
                Column(Modifier.weight(1f, fill = false).heightIn(max = 360.dp).verticalScroll(rememberScrollState()), content = rows)
            }
            ChoicePickedCount(title, chosen.size)
        }
    }
}

private class ChoiceHeaderActions(
    val canClear: Boolean,
    val onClear: () -> Unit,
    val onDone: () -> Unit,
    val onClose: () -> Unit,
)

/** The picker's header in a low window: its name, then search, Clear, Done and close in one row, or search above them when tight. */
@Composable
private fun CompactChoiceHeader(
    title: String,
    search: (@Composable (Modifier) -> Unit)?,
    tight: Boolean,
    actions: ChoiceHeaderActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
        Text(
            title,
            Modifier.semantics { heading() },
            color = tandemPalette.text,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.Bold,
        )
        if (tight && search != null) search(Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            if (!tight && search != null) search(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            TandemActionButton(
                stringResource(Res.string.choice_sheet_clear),
                TandemActionButtonTone.NEUTRAL,
                enabled = actions.canClear,
                onClick = actions.onClear,
            )
            TandemActionButton(stringResource(Res.string.choice_sheet_done), TandemActionButtonTone.PRIMARY, onClick = actions.onDone)
            TandemModalCloseButton(onClick = actions.onClose)
        }
    }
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
