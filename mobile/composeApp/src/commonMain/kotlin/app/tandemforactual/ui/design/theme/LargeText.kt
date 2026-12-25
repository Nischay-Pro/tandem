package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** The text size from which side-by-side figures move under their words. */
internal const val LARGE_TEXT_FONT_SCALE = 1.5f

@Composable
internal fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE

/** The window width, in dp, below which a phone is at its largest display size and rows give their words the room. */
internal const val NARROW_WINDOW_WIDTH_DP = 300f

@Composable
internal fun isNarrowWindow(): Boolean = currentWindowSizeInfo().widthDp < NARROW_WINDOW_WIDTH_DP

/** Whether the width left for words is short, from large text or a narrow window. */
@Composable
internal fun isTightWidth(): Boolean = isLargeText() || isNarrowWindow()

/** At the largest text sizes a row drops its decorative icon so the words keep the room. */
internal const val LEADING_HIDDEN_FONT_SCALE = 1.8f

/** Whether a row's decorative icon gives way to its words, at the largest text sizes and in a narrow window. */
@Composable
internal fun hidesDecorativeIcons(): Boolean = LocalDensity.current.fontScale >= LEADING_HIDDEN_FONT_SCALE || isNarrowWindow()
