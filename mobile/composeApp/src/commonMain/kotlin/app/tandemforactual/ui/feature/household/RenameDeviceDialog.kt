@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.household

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.MAX_DEVICE_NAME_LENGTH
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_rename_name
import app.tandemforactual.ui.generated.resources.household_rename_placeholder
import app.tandemforactual.ui.generated.resources.household_rename_save
import app.tandemforactual.ui.generated.resources.household_rename_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import org.jetbrains.compose.resources.stringResource

/** Renames this device as it appears in change history. */
@Composable
internal fun RenameDeviceDialog(
    visible: Boolean,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(visible) { mutableStateOf(initialName) }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.household_rename_title), onClose = onDismiss, leadingIcon = Lucide.Smartphone)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.household_rename_save),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = draft.isNotBlank(),
                ) {
                    onSave(draft)
                }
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
