package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.compositionLocalOf

/** The ids of the open budget's transactions that have a receipt photo, for marking them in lists and searches. */
internal val LocalReceiptPhotoKeys = compositionLocalOf<Set<String>> { emptySet() }
