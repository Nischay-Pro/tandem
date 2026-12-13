package app.tandemforactual.ui.core.session.budget

/** What a formula card save did: the card's id, and for an edit the settings it replaced, so it can be undone. */
internal data class FormulaCardSave(
    val cardId: String,
    val added: Boolean,
    val previousMeta: String?,
)
