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
import app.tandemforactual.data.actual.tagQueryIgnoresCase
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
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
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether [label] fits the search [query]: ignoring case, or with [smartCase] only while the query has no capitals, as Actual's tag pickers do. */
internal fun choiceMatches(
    label: String,
    query: String,
    smartCase: Boolean,
): Boolean {
    val text = query.trim()
    return text.isEmpty() || label.contains(text, ignoreCase = !smartCase || tagQueryIgnoresCase(text))
}

/** Picks any number of items from a list; choosing none means all of them. Tag lists search with [smartCase]. */
@Composable
internal fun ChoiceSheet(
    title: String,
    options: List<Pair<String, String>>,
    initial: Set<String>,
    onDismiss: () -> Unit,
    smartCase: Boolean = false,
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
                options.filter { choiceMatches(it.second, query, smartCase) }.forEach { (id, label) ->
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
