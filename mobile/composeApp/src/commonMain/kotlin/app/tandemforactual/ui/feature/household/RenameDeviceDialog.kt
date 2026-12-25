@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.household

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.MAX_DEVICE_NAME_LENGTH
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.state.rememberBudgetText
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_rename_name
import app.tandemforactual.ui.generated.resources.household_rename_placeholder
import app.tandemforactual.ui.generated.resources.household_rename_save
import app.tandemforactual.ui.generated.resources.household_rename_title
import org.jetbrains.compose.resources.stringResource

/** Renames this device as it appears in change history. */
@Composable
internal fun RenameDeviceDialog(
    visible: Boolean,
    budgetId: String,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by rememberBudgetText(budgetId, "device-name") { initialName }
    var wasVisible by rememberBudgetFlag(budgetId, "device-name-visible") { visible }
    LaunchedEffect(visible) {
        if (visible && !wasVisible) draft = initialName
        wasVisible = visible
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.household_rename_title), onClose = onDismiss)
            },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.household_rename_save),
                    onClick = {
                        onSave(draft)
                    },
                    enabled = draft.isNotBlank(),
                )
            },
        ) {
            TextFieldCard(
                stringResource(Res.string.household_rename_name),
                draft,
                { draft = it.take(MAX_DEVICE_NAME_LENGTH) },
                TextFieldOptions(placeholder = stringResource(Res.string.household_rename_placeholder)),
            )
        }
    }
}
