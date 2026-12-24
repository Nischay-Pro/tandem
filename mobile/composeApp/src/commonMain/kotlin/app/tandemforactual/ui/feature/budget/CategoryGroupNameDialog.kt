@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_delete_group
import app.tandemforactual.ui.generated.resources.budget_group_name_placeholder
import app.tandemforactual.ui.generated.resources.budget_hide_group
import app.tandemforactual.ui.generated.resources.budget_income_group
import app.tandemforactual.ui.generated.resources.budget_income_group_detail
import app.tandemforactual.ui.generated.resources.budget_name
import app.tandemforactual.ui.generated.resources.budget_save
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CategoryGroupNameDialog(
    visible: Boolean,
    title: String,
    name: String,
    onNameChange: (String) -> Unit,
    busy: Boolean,
    message: String?,
    messageKind: InlineMessageKind = InlineMessageKind.ERROR,
    messageActionLabel: String? = null,
    onMessageAction: (() -> Unit)? = null,
    placeholder: String = stringResource(Res.string.budget_group_name_placeholder),
    nameLabel: String = stringResource(Res.string.budget_name),
    description: String? = null,
    isIncome: Boolean? = null,
    onIncomeChange: ((Boolean) -> Unit)? = null,
    saveLabel: String = stringResource(Res.string.budget_save),
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onHide: (() -> Unit)? = null,
    extraContent: (@Composable () -> Unit)? = null,
    nameError: String? = null,
    changed: Boolean = true,
) {
    val canSave = changed && name.isNotBlank() && nameError == null
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!busy) onDismiss() },
        onDismissed = {},
    ) {
        SheetCard(
            header = {
                TandemModalHeader(
                    title = title,
                    enabled = !busy,
                    onClose = { if (!busy) onDismiss() },
                )
            },
            actions = { CategoryGroupNameActions(saveLabel, canSave, busy, onDismiss, onSave, onHide, onDelete) },
        ) {
            description?.let {
                Text(
                    it,
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.body,
                    lineHeight = TandemTypography.bodyLineHeight,
                )
            }
            NameField(nameLabel, name, onNameChange, placeholder, nameError)
            extraContent?.invoke()
            if (isIncome != null && onIncomeChange != null) {
                ToggleRow(
                    stringResource(Res.string.budget_income_group),
                    stringResource(Res.string.budget_income_group_detail),
                    isIncome,
                    !busy,
                    onIncomeChange,
                )
            }
            message?.let { InlineMessage(it, messageKind, actionLabel = messageActionLabel, onAction = onMessageAction) }
        }
    }
}

@Composable
private fun NameField(
    label: String,
    name: String,
    onNameChange: (String) -> Unit,
    placeholder: String,
    error: String?,
) {
    TextFieldCard(label, name, onNameChange, TextFieldOptions(placeholder = placeholder))
    error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
}

@Composable
private fun CategoryGroupNameActions(
    saveLabel: String,
    enabled: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onHide: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        SheetActions(
            label = saveLabel,
            onClick = onSave,
            enabled = enabled && !busy,
            loading = busy,
            icon = Lucide.Check,
            secondary = SheetSecondary(stringResource(Res.string.budget_cancel), onDismiss, !busy),
        )
        onHide?.let { hide ->
            TandemActionButton(
                stringResource(Res.string.budget_hide_group),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.EyeOff,
                enabled = !busy,
                onClick = hide,
            )
        }
        onDelete?.let { delete ->
            TandemActionButton(
                stringResource(Res.string.budget_delete_group),
                TandemActionButtonTone.DESTRUCTIVE,
                Modifier.fillMaxWidth(),
                icon = Lucide.Trash2,
                enabled = !busy,
                onClick = delete,
            )
        }
    }
}
