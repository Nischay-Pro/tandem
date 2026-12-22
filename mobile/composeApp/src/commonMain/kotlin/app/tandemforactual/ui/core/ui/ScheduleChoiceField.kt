@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FieldFrame
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.field_choose
import app.tandemforactual.ui.generated.resources.field_selected
import app.tandemforactual.ui.generated.resources.rules_find_field
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ScheduleChoiceField(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    FieldFrame(label, onClickLabel = stringResource(Res.string.field_choose, label), onClick = { expanded = true }) {
        Text(
            selectedLabel,
            Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.action,
        )
        Icon(Lucide.ChevronDown, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.muted)
    }
    ChoiceSearchDialog(
        expanded,
        stringResource(Res.string.field_choose, label),
        stringResource(Res.string.rules_find_field, label.lowercase()),
        options,
        selectedLabel,
        onSelect,
    ) { expanded = false }
}

/** A dialog of choices to pick one from, lazily listed and searchable once there are more than eight. */
@Composable
internal fun ChoiceSearchDialog(
    visible: Boolean,
    title: String,
    searchPlaceholder: String,
    options: List<Pair<String, String>>,
    selectedLabel: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    val close = {
        query = ""
        onDismiss()
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = close) {
        SheetCard(
            scrollBody = false,
            maxWidth = 420.dp,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(title = title, titleSize = TandemTypography.cardTitle, onClose = close)
            },
        ) {
            if (options.size > PICKER_SEARCH_THRESHOLD) {
                ActivitySearchInput(query, onValueChange = { query = it }, placeholder = searchPlaceholder)
            }
            val shown = remember(options, query) { filterChoices(options, query) }
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp)) {
                items(shown) { (id, name) ->
                    ListRow(
                        name,
                        leading = RowLeading.None,
                        options = ListRowOptions(dense = true),
                        trailingContent =
                            if (name == selectedLabel) {
                                {
                                    Icon(
                                        Lucide.Check,
                                        contentDescription = stringResource(Res.string.field_selected),
                                        tint = tandemPalette.accent,
                                    )
                                }
                            } else {
                                null
                            },
                        onClick = {
                            onSelect(id)
                            close()
                        },
                    )
                }
            }
        }
    }
}

/** The choices whose name holds [query], ignoring case and accents; all of them while it's blank. */
internal fun filterChoices(
    options: List<Pair<String, String>>,
    query: String,
): List<Pair<String, String>> {
    val needle = normalisedText(query.trim())
    return if (needle.isEmpty()) options else options.filter { it.second.containsText(needle) }
}
