@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.sheets.FigureConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_hide
import app.tandemforactual.ui.generated.resources.budget_hide_category_note
import app.tandemforactual.ui.generated.resources.budget_hide_group_note
import app.tandemforactual.ui.generated.resources.budget_hide_title
import org.jetbrains.compose.resources.stringResource

/** Asks before a category, or a category group when [group], leaves the budget; showing it again needs no question. */
@Composable
internal fun HideConfirmationDialog(
    visible: Boolean,
    name: String,
    group: Boolean,
    hint: @Composable () -> String? = { null },
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    FigureConfirmationDialog(
        visible = visible,
        title = stringResource(Res.string.budget_hide_title, maskedName(name)),
        figures = emptyList(),
        result = null,
        note =
            listOfNotNull(
                stringResource(if (group) Res.string.budget_hide_group_note else Res.string.budget_hide_category_note),
                if (LocalMaskNames.current && visible) hint() else null,
            ).joinToString("\n"),
        confirmLabel = stringResource(Res.string.budget_hide),
        dismissLabel = stringResource(Res.string.budget_cancel),
        privacyMode = false,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}
