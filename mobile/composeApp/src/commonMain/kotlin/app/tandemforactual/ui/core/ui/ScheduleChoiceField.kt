@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.templates.FieldFrame
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.field_choose
import app.tandemforactual.ui.generated.resources.rules_find_field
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
    ChoicePickerSheet(
        expanded,
        ChoicePickerContent(
            stringResource(Res.string.field_choose, label),
            stringResource(Res.string.rules_find_field, label.lowercase()),
            stringResource(Res.string.rules_find_field, label.lowercase()),
            options.map { (id, name) -> SelectorItem(id, name) },
        ),
        options.firstOrNull { it.second == selectedLabel }?.first.orEmpty(),
        {
            onSelect(it.id)
            expanded = false
        },
        { expanded = false },
    )
}
