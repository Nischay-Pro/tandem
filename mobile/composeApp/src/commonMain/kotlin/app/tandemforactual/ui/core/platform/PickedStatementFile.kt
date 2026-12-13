package app.tandemforactual.ui.core.platform

import app.tandemforactual.ui.core.format.UiText

internal class PickedStatementFile(
    val name: String,
    val contents: String?,
    val errorMessage: UiText? = null,
    val bytes: ByteArray? = null,
)
