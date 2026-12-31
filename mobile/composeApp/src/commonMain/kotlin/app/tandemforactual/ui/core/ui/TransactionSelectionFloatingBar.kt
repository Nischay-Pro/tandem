@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.DISABLED_ACTION_ALPHA
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.selection_cancel
import app.tandemforactual.ui.generated.resources.selection_count
import app.tandemforactual.ui.generated.resources.selection_delete
import app.tandemforactual.ui.generated.resources.selection_delete_label
import app.tandemforactual.ui.generated.resources.selection_deselect_all
import app.tandemforactual.ui.generated.resources.selection_edit
import app.tandemforactual.ui.generated.resources.selection_edit_label
import app.tandemforactual.ui.generated.resources.selection_select_all
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom selection tray showing how many transactions are selected, a close button, select/deselect all, and
 * side-by-side Edit and Delete actions.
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
    val palette = tandemPalette
    val window = currentWindowSizeInfo()
    // A short, wide window keeps everything on one line, with icons for the actions, so the list still shows above.
    val oneLine = window.compactHeight && window.widthDp > window.heightDp
    val shape = RoundedCornerShape(topStart = TandemShapes.capsule, topEnd = TandemShapes.capsule)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TandemSpacing.large, vertical = if (oneLine) TandemSpacing.small else TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            SelectionHeaderRow(selectedCount, allSelected, isWorking, onToggleAll, onClose) {
                if (oneLine) SelectionActionsRow(canDelete, isWorking, onEdit, onDelete, labelled = false)
            }
            if (!oneLine) SelectionActionsRow(canDelete, isWorking, onEdit, onDelete, labelled = true)
        }
    }
}

@Composable
private fun SelectionHeaderRow(
    selectedCount: Int,
    allSelected: Boolean,
    isWorking: Boolean,
    onToggleAll: () -> Unit,
    onClose: () -> Unit,
    actions: @Composable () -> Unit,
) {
    val palette = tandemPalette
    // At large text sizes the toggle takes a line of its own, so the count is never cut.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            TandemIconButton(
                icon = Lucide.X,
                contentDescription = stringResource(Res.string.selection_cancel),
                containerColor = palette.raised,
                onClick = onClose,
            )
            Text(
                pluralStringResource(Res.plurals.selection_count, selectedCount, formatInteger(selectedCount)),
                modifier = Modifier.padding(end = TandemSpacing.medium),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
        }
        SelectAllToggle(allSelected, isWorking, onToggleAll)
        actions()
    }
}

@Composable
private fun SelectionActionsRow(
    canDelete: Boolean,
    isWorking: Boolean,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit,
    labelled: Boolean,
) {
    val palette = tandemPalette
    Row(
        modifier = if (labelled) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        if (onEdit != null) {
            SelectionActionButton(
                icon = Lucide.Pencil,
                label = stringResource(Res.string.selection_edit_label),
                actionDescription = stringResource(Res.string.selection_edit),
                enabled = canDelete && !isWorking,
                tint = palette.accent,
                containerColor = palette.accentSurface,
                borderColor = palette.accent.copy(alpha = 0.25f),
                onClick = onEdit,
                labelled = labelled,
                modifier = if (labelled) Modifier.weight(1f) else Modifier,
            )
        }
        SelectionActionButton(
            icon = Lucide.Trash2,
            label = stringResource(Res.string.selection_delete_label),
            actionDescription = stringResource(Res.string.selection_delete),
            enabled = canDelete && !isWorking,
            tint = palette.negative,
            containerColor = palette.negative.copy(alpha = 0.14f),
            borderColor = palette.negative.copy(alpha = 0.28f),
            onClick = onDelete,
            labelled = labelled,
            modifier = if (labelled) Modifier.weight(1f) else Modifier,
        )
    }
}

/** Select all, or Deselect all once everything is picked, with a spinner while it works. */
@Composable
private fun SelectAllToggle(
    allSelected: Boolean,
    isWorking: Boolean,
    onToggleAll: () -> Unit,
) {
    val palette = tandemPalette
    val label = stringResource(if (allSelected) Res.string.selection_deselect_all else Res.string.selection_select_all)
    val background = if (allSelected) Color.Transparent else palette.raised.copy(alpha = 0.75f)
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(TandemShapes.control))
            .background(background)
            .clickable(enabled = !isWorking, role = Role.Button, onClickLabel = label, onClick = onToggleAll)
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The spinner takes the label's place, so the toggle keeps its width and its line.
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                modifier = Modifier.alpha(if (isWorking) 0f else 1f),
                color = palette.accent,
                fontSize = TandemTypography.label,
                fontWeight = FontWeight.SemiBold,
            )
            if (isWorking) {
                TandemLoadingIndicator(Modifier.size(16.dp), palette.accent, 2.dp)
            }
        }
    }
}

@Composable
private fun SelectionActionButton(
    icon: ImageVector,
    label: String,
    actionDescription: String,
    enabled: Boolean,
    tint: Color,
    containerColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    labelled: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(TandemShapes.medium)
    val effectiveTint = if (enabled) tint else tint.dimmed()
    val effectiveContainer = if (enabled) containerColor else containerColor.dimmed()
    val effectiveBorder = if (enabled) borderColor else borderColor.dimmed()
    Surface(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(shape)
                .semantics { contentDescription = actionDescription }
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = actionDescription, onClick = onClick),
        shape = shape,
        color = effectiveContainer,
        border = BorderStroke(1.dp, effectiveBorder),
    ) {
        Row(
            modifier =
                (if (labelled) Modifier.fillMaxWidth() else Modifier)
                    .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.small),
                tint = effectiveTint,
            )
            if (labelled) {
                Text(
                    label,
                    color = effectiveTint,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Fainter than it was, whatever its own transparency. */
private fun Color.dimmed(): Color = copy(alpha = alpha * DISABLED_ACTION_ALPHA)
