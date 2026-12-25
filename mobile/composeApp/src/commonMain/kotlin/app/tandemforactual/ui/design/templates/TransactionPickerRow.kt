@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.rows.RowProblem
import app.tandemforactual.ui.design.rows.RowProblemText
import app.tandemforactual.ui.design.rows.bleedHorizontally
import app.tandemforactual.ui.design.rows.rowBleed
import app.tandemforactual.ui.design.rows.tintWash
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.hidesDecorativeIcons
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_picker_description
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** What a screen reader says for a picker row: its name and choice, or just its prompt while empty, then any problem. */
@Composable
private fun pickerDescription(
    value: String,
    placeholder: String,
    label: String?,
    spokenName: String?,
    problem: String?,
): String {
    val named =
        if (value.isBlank() && label == null && spokenName == null) {
            placeholder
        } else {
            stringResource(Res.string.templates_picker_description, spokenName ?: label ?: placeholder, value.ifBlank { placeholder })
        }
    return listOfNotNull(named, problem).joinToString(". ")
}

/** A form's picker row; [spokenName] is what a screen reader calls it. With a [problem] its icon, label and message are in the error colour, in one tap area. */
@Composable
internal fun TransactionPickerRow(
    value: String,
    placeholder: String,
    icon: ImageVector,
    label: String? = null,
    spokenName: String? = null,
    problem: RowProblem? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val shown = value.ifBlank { placeholder }
    val wrong = problem?.message != null
    val description = pickerDescription(value, placeholder, label, spokenName, problem?.message)
    Row(
        modifier =
            Modifier
                .bleedHorizontally(rowBleed)
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .clickable(role = Role.Button, onClickLabel = placeholder, onClick = onClick)
                .semantics {
                    contentDescription = description
                    if (wrong) liveRegion = LiveRegionMode.Assertive
                }.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        if (!hidesDecorativeIcons() || wrong) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(TandemShapes.control))
                    .background(if (wrong) tintWash(palette.negative) else palette.raised),
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (wrong) palette.negative else palette.accent
                Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tint)
            }
        }
        Column(Modifier.weight(1f)) {
            if (label != null && value.isNotBlank()) {
                Text(label, color = palette.muted, fontSize = TandemTypography.caption)
            }
            Text(
                shown,
                color =
                    when {
                        wrong -> palette.negative
                        value.isBlank() -> palette.muted
                        else -> palette.text
                    },
                fontSize = TandemTypography.body,
                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
            )
            problem?.let { RowProblemText(it) }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}
