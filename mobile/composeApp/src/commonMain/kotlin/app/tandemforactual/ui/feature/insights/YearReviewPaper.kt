package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.tandemforactual.ui.design.theme.TandemPalette

internal data class YearReviewPaper(
    val paper: Color,
    val ink: Color,
    val faded: Color,
)

/** Paper stays light in every theme, dimmed a little over dark scenes so it doesn't glare. */
internal fun yearReviewPaper(palette: TandemPalette): YearReviewPaper {
    val dark = palette.text.luminance() > palette.background.luminance()
    val light = if (palette.surface.luminance() > palette.text.luminance()) palette.surface else palette.text
    val ink = if (dark) palette.background else palette.text
    val paper = if (dark && !palette.highContrast) lerp(light, ink, NIGHT_DIM) else light
    return YearReviewPaper(paper, ink, lerp(ink, paper, if (palette.highContrast) 0f else FADED_INK))
}

private const val FADED_INK = 0.22f
private const val NIGHT_DIM = 0.12f
