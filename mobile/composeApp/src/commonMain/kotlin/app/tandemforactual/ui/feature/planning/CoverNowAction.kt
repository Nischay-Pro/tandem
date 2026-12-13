package app.tandemforactual.ui.feature.planning

/** What the cover-now card offers: how far To budget falls short, and the amount one tap would assign. */
internal data class CoverNowAction(
    val shortMinor: Long?,
    val assignMinor: Long?,
    val working: Boolean,
)
