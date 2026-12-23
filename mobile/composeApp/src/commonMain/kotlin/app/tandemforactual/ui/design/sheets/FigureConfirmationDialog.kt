@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * Asks before something that moves money, with the figures as rows instead of a paragraph: each [figures] row has its
 * label on the left and its amount on the right (under the label when they don't fit), then a line and the [result]
 * row in its own color, and at most one short [note]. Amounts stay out of the note. Hidden amounts follow
 * [privacyMode], and each row reads as "label, amount" to a screen reader.
 */
@Composable
internal fun FigureConfirmationDialog(
    title: String,
    figures: List<ConfirmationFigure>,
    result: ConfirmationFigure?,
    note: String?,
    confirmLabel: String,
    dismissLabel: String,
    privacyMode: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible = true, onDismissRequest = onDismissRequest) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title = title, onClose = onDismissRequest) },
            actions = { SheetActions(confirmLabel, onConfirm, secondary = SheetSecondary(dismissLabel, onDismissRequest)) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                figures.forEach { FigureRow(it, privacyMode, bold = false) }
                result?.let {
                    DividerLine()
                    FigureRow(it, privacyMode, bold = true)
                }
            }
            note?.let { BodyText(it) }
        }
    }
}

@Composable
private fun FigureRow(
    figure: ConfirmationFigure,
    privacyMode: Boolean,
    bold: Boolean,
) {
    val weight = if (bold) FontWeight.SemiBold else null
    LabelAndValue(
        Modifier.semantics(mergeDescendants = true) {},
        value = {
            PrivacyAmountText(figure.amount, privacyMode, color = figure.color, fontWeight = weight)
        },
        label = { Text(figure.label, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = weight) },
    )
}
