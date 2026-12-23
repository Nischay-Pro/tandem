package app.tandemforactual.ui.design.sheets

import androidx.compose.ui.graphics.Color

/** One figure of a [FigureConfirmationDialog]: what it is, the amount as text, and the color the amount takes if not the usual one. */
internal class ConfirmationFigure(
    val label: String,
    val amount: String,
    val color: Color = Color.Unspecified,
)
