package app.tandemforactual.ui.feature.export

/** A backup made by hand, and what it doesn't hold. */
internal class MadeBackup(
    val bytes: ByteArray,
    val photosLeftOut: Int = 0,
    val unsent: Int = 0,
)
