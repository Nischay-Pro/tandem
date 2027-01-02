package app.tandemforactual.ui.core.platform

import app.tandemforactual.ui.core.format.UiText

internal class PickedStatementFile(
    val name: String,
    val contents: String?,
    val errorMessage: UiText? = null,
    /** Whether [contents] is a spreadsheet's sheet turned into comma separated text. */
    val spreadsheet: Boolean = false,
)
