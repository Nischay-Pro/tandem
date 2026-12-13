package app.tandemforactual.data.store

/** A tag saved on Actual's Tags page; [color] is the stored `#RRGGBB`, or null for the theme's color. */
data class BudgetTag(
    val id: String,
    val name: String,
    val color: String?,
    val description: String?,
    val hidden: Boolean,
)
