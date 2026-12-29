package app.tandemforactual.ui.design.theme

import androidx.compose.ui.graphics.Color

internal data class TandemPalette(
    val background: Color,
    val surface: Color,
    val raised: Color,
    /** Low contrast separators and decorative card edges. */
    val border: Color,
    /** Higher contrast boundaries for controls where the edge carries meaning. */
    val outline: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentContent: Color,
    val accentSurface: Color,
    val positive: Color,
    val syncing: Color,
    val warning: Color,
    /** A dot for something waiting. Not for text: it only has to stand out against what's behind it. */
    val attention: Color,
    val negative: Color,
    val negativeContent: Color,
    /** Accepting a choice, such as swiping a transaction in review to categorize it. */
    val approve: Color,
    val approveContent: Color,
    /** Turning one down, such as swiping a transaction in review to skip it. */
    val decline: Color,
    val declineContent: Color,
    /** The dimmed backdrop behind sheets and dialogs, drawn at its own alpha. */
    val scrim: Color,
    val categories: List<Color>,
    val highContrast: Boolean = false,
)
