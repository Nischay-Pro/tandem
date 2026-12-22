@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.hasMoreToSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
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
    val palette = tandemPalette
    var chosen by remember(title) { mutableStateOf(initial) }
    var query by remember(title) { mutableStateOf("") }
    TandemTaskSheet(visible = true, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            scrollBody = false,
            header = {
                TandemModalHeader(title, onClose = onDismiss)
            },
            actions = {
                ChoiceSheetActions(canClear = chosen.isNotEmpty(), onClear = { chosen = emptySet() }, onDone = { onDone(chosen) })
            },
        ) {
            if (options.size > PICKER_SEARCH_THRESHOLD) {
                TextFieldCard(
                    stringResource(Res.string.choice_sheet_search),
                    query,
                    { query = it },
                    TextFieldOptions(placeholder = stringResource(Res.string.choice_sheet_filter)),
                )
            }
            Column(Modifier.weight(1f, fill = false).heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                val matches = choiceMatches(options, query, search)
                matches.forEach { (id, label) ->
                    val selected = id in chosen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_TARGET)
                            .toggleable(value = selected, role = Role.Checkbox) { chosen = if (it) chosen + id else chosen - id }
                            .padding(vertical = TandemSpacing.medium),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, Modifier.weight(1f), color = palette.text, fontSize = TandemTypography.body)
                        if (selected) Icon(Lucide.Check, null, Modifier.size(TandemIconSize.medium), tint = palette.accent)
                    }
                }
                if (search.hasMoreToSearch(matches.size)) {
                    InlineMessage(stringResource(Res.string.selector_more_payees), InlineMessageKind.INFO)
                }
            }
            Text(
                if (chosen.isEmpty()) {
                    stringResource(Res.string.choice_sheet_none_picked, title.lowercase())
                } else {
                    pluralStringResource(Res.plurals.choice_sheet_picked, chosen.size, chosen.size)
                },
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}

@Composable
private fun ChoiceSheetActions(
    canClear: Boolean,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemActionButton(
            stringResource(Res.string.choice_sheet_clear),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            enabled = canClear,
        ) {
            onClear()
        }
        TandemActionButton(
            stringResource(Res.string.choice_sheet_done),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
        ) { onDone() }
    }
}
