package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute

private const val LARGE_FONT_SCALE = 1.5f

/** The Budget header holds its month figures, so it is taller, and grows with the font size. */
@Composable
internal fun appHeaderMinHeight(
    route: AppRoute,
    compactHeight: Boolean,
): Dp {
    val fontScale = LocalDensity.current.fontScale
    return when {
        route != AppRoute.BUDGET && route != AppRoute.BUDGET_CHOOSER -> 64.dp
        compactHeight && fontScale < LARGE_FONT_SCALE -> 64.dp
        else -> maxOf(88.dp, 88.dp * fontScale)
    }
}
