package app.tandemforactual.ui.core.session

/** How many changes only the device's copy may hold; unless [exact], Actual can have some or all of them. */
internal data class CopyOnlyChanges(
    val count: Int,
    val exact: Boolean,
)
