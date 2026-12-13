package app.tandemforactual.ui.core.session.budget

/** What the tag editor saves: [name] without its `#`, and [color] as Actual stores it. */
internal data class TagDraft(
    val name: String,
    val color: String?,
    val description: String,
    val hidden: Boolean = false,
)
