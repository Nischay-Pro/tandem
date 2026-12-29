package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.graphics.drawscope.DrawScope
import app.tandemforactual.ui.design.theme.TandemIllustrationColors as Art

/** One plain pile of coins: no arrow, as nothing went down. */
internal fun DrawScope.coinStack() {
    repeat(PILE) { index ->
        val y = BOTTOM - index * STEP
        drawOval(Art.goldShade, at(x = 0.24f, y = y + 0.035f), area(width = 0.52f, height = 0.15f))
        drawOval(Art.gold, at(x = 0.24f, y), area(width = 0.52f, height = 0.15f))
        ring(color = Art.goldShine, topLeft = at(x = 0.34f, y = y + 0.03f), area = area(width = 0.32f, height = 0.09f), width = 0.012f)
    }
}

private const val PILE = 6
private const val BOTTOM = 0.76f
private const val STEP = 0.1f
