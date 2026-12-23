package app.tandemforactual.ui.design.sheets

/** The secondary action of a sheet: its [label], what it does, and whether it can be pressed right now. */
internal class SheetSecondary(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)
