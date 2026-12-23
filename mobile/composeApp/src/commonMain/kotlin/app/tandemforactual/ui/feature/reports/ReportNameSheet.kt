@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_name
import app.tandemforactual.ui.generated.resources.reports_name_placeholder
import app.tandemforactual.ui.generated.resources.reports_save
import app.tandemforactual.ui.generated.resources.reports_save_report
import org.jetbrains.compose.resources.stringResource

private const val MAX_REPORT_NAME_LENGTH = 60

@Composable
internal fun ReportNameSheet(
    visible: Boolean,
    suggestion: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember(visible) { mutableStateOf(suggestion) }
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.reports_save_report), onClose = onDismiss)
            },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.reports_save),
                    onClick = {
                        onSave(name.trim())
                    },
                    enabled = name.isNotBlank(),
                )
            },
        ) {
            TextFieldCard(
                stringResource(Res.string.reports_name),
                name,
                { name = it.take(MAX_REPORT_NAME_LENGTH) },
                TextFieldOptions(placeholder = stringResource(Res.string.reports_name_placeholder)),
            )
        }
    }
}
