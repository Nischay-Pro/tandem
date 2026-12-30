@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalCloseButton
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SearchSheetCard
import app.tandemforactual.ui.design.sheets.SearchSheetFrame
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_choose_field
import app.tandemforactual.ui.generated.resources.rules_done
import app.tandemforactual.ui.generated.resources.rules_find_field
import app.tandemforactual.ui.generated.resources.rules_selected
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RuleChoiceField(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    selectedIds: Set<String>,
    multiple: Boolean = false,
    onSelect: (List<String>) -> Unit,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    var query by rememberSaveable(label) { mutableStateOf("") }
    var picked by remember(expanded, selectedIds) { mutableStateOf(selectedIds) }
    val chooseTitle = stringResource(Res.string.rules_choose_field, label.lowercase())
    val findHint = stringResource(Res.string.rules_find_field, label.lowercase())
    val doneLabel = stringResource(Res.string.rules_done)
    ListRow(
        label,
        leading = RowLeading.None,
        options = ListRowOptions(dense = true),
        onClick = { expanded = true },
        trailingContent = { RuleChoiceValue(selectedLabel) },
    )
    val close = {
        expanded = false
        query = ""
    }
    TandemChoiceDialog(visible = expanded, onDismissRequest = close) {
        val field: @Composable () -> Unit = {
            ActivitySearchInput(query, onValueChange = { query = it }, placeholder = findHint)
        }
        val apply = {
            onSelect(options.map { it.first }.filter { it in picked })
            close()
        }
        val done: @Composable ColumnScope.() -> Unit = {
            TandemActionButton(
                doneLabel,
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = picked.isNotEmpty(),
                onClick = apply,
            )
        }
        SearchSheetCard(
            chooseTitle,
            close,
            field = field.takeIf { options.size > PICKER_SEARCH_THRESHOLD },
            frame = SearchSheetFrame(maxWidth = 420.dp, actions = done.takeIf { multiple }),
            fieldEnd = { typing -> if (typing) RuleChoiceFieldEnd(doneLabel.takeIf { multiple && picked.isNotEmpty() }, apply, close) },
        ) {
            val shown =
                remember(options, query) {
                    val needle = normalisedText(query.trim())
                    if (needle.isEmpty()) options else options.filter { it.second.containsText(needle) }
                }
            RuleChoiceList(Modifier.weight(1f, fill = false), shown, picked) { id, selected ->
                if (multiple) {
                    picked = if (selected) picked - id else picked + id
                } else {
                    onSelect(listOf(id))
                    close()
                }
            }
        }
    }
}

/** Beside the search while typing: [done] applies the picks; with nothing to apply, a close button. */
@Composable
private fun RuleChoiceFieldEnd(
    done: String?,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    if (done != null) {
        TandemActionButton(done, TandemActionButtonTone.PRIMARY, onClick = onDone)
    } else {
        TandemModalCloseButton(onClick = onClose)
    }
}

/** The chosen value and a chevron, so the row reads as one that opens a list. */
@Composable
private fun RuleChoiceValue(selectedLabel: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall), verticalAlignment = Alignment.CenterVertically) {
        Text(
            selectedLabel,
            Modifier.weight(1f, fill = false),
            color = tandemPalette.text,
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
        Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.muted)
    }
}

@Composable
private fun RuleChoiceList(
    modifier: Modifier,
    shown: List<Pair<String, String>>,
    picked: Set<String>,
    onPick: (String, Boolean) -> Unit,
) {
    val selectedDescription = stringResource(Res.string.rules_selected)
    LazyColumn(modifier.heightIn(max = 360.dp)) {
        items(shown, key = { it.first }) { (id, name) ->
            val selected = id in picked
            ListRow(
                name,
                leading = RowLeading.None,
                options = ListRowOptions(dense = true, showChevron = false),
                trailingContent =
                    if (selected) {
                        { Icon(Lucide.Check, contentDescription = selectedDescription, tint = tandemPalette.accent) }
                    } else {
                        null
                    },
                onClick = { onPick(id, selected) },
            )
        }
    }
}
