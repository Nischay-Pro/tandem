package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** The text size from which side-by-side figures move under their words. */
internal const val LARGE_TEXT_FONT_SCALE = 1.5f

@Composable
internal fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE
