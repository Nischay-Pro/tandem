@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.selection_cancel
import app.tandemforactual.ui.generated.resources.selection_count
import app.tandemforactual.ui.generated.resources.selection_delete
import app.tandemforactual.ui.generated.resources.selection_deselect_all
import app.tandemforactual.ui.generated.resources.selection_edit
import app.tandemforactual.ui.generated.resources.selection_select_all
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * How many transactions are selected with a button to stop selecting, then select all, edit and delete for them, as a
 * floating card over the list.
 */
@Composable
internal fun TransactionSelectionFloatingBar(
    selectedCount: Int,
    allSelected: Boolean,
    canDelete: Boolean,
    isWorking: Boolean = false,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
) {
    SurfaceCard(modifier) {
        Column(Modifier.padding(TandemSpacing.small), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                TandemIconButton(Lucide.X, stringResource(Res.string.selection_cancel), onClick = onClose)
                Text(
                    pluralStringResource(Res.plurals.selection_count, selectedCount, formatInteger(selectedCount)),
                    modifier = Modifier.weight(1f),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                SelectAllToggle(allSelected, isWorking, onToggleAll)
                if (onEdit != null) {
                    TandemIconButton(
                        Lucide.Pencil,
                        stringResource(Res.string.selection_edit),
                        enabled = canDelete && !isWorking,
                        tint = tandemPalette.accent,
                        containerColor = tandemPalette.accentSurface,
                        onClick = onEdit,
                    )
                }
                TandemIconButton(
                    Lucide.Trash2,
                    stringResource(Res.string.selection_delete),
                    enabled = canDelete && !isWorking,
                    tint = tandemPalette.negative,
                    containerColor = tandemPalette.negative.copy(alpha = 0.12f),
                    onClick = onDelete,
                )
            }
        }
    }
}

/** Select all, or Deselect all once everything is picked, with a spinner while it works. */
@Composable
private fun SelectAllToggle(
    allSelected: Boolean,
    isWorking: Boolean,
    onToggleAll: () -> Unit,
) {
    val label = stringResource(if (allSelected) Res.string.selection_deselect_all else Res.string.selection_select_all)
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .background(tandemPalette.accentSurface)
            .clickable(enabled = !isWorking, role = Role.Button, onClickLabel = label, onClick = onToggleAll)
            .padding(horizontal = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (isWorking) {
            TandemLoadingIndicator(Modifier.size(18.dp), tandemPalette.accent, 2.dp)
        } else {
            Icon(
                if (allSelected) Lucide.Check else Lucide.Square,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = tandemPalette.accent,
            )
        }
        Text(
            label,
            modifier = Modifier.padding(start = TandemSpacing.small),
            color = tandemPalette.accent,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
