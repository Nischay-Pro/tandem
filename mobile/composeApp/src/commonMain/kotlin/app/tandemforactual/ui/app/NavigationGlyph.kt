@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide

private val glyphCardCorner = 3.dp

private object BudgetGlyph {
    const val DIVIDER_Y = 0.45f
    const val COIN_X = 0.72f
    const val COIN_Y = 0.67f
}

private object ActivityGlyph {
    const val LOW_BAR_X = 0.28f
    const val LOW_BAR_TOP = 0.48f
    const val TALL_BAR_X = 0.52f
    const val MID_BAR_X = 0.76f
    const val MID_BAR_TOP = 0.32f
}

private object HomeGlyph {
    const val EAVES_Y = 0.48f
    const val WALL_INSET_FACTOR = 2.2f
    const val WALL_TOP = 0.42f
    const val WALL_HEIGHT = 0.58f
}

private object SettingsGlyph {
    val sliderRows = listOf(0.32f, 0.52f, 0.72f)
    val knobPositions = listOf(0.36f, 0.68f, 0.45f)
    const val KNOB_BACKING_SCALE = 1.5f
}

@Composable
internal fun NavigationGlyph(
    route: AppRoute,
    color: Color,
    scale: Float,
) {
    val surface = tandemPalette.surface
    val modifier =
        Modifier
            .size(24.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.clearAndSetSemantics {}
    val icon = lucideGlyph(route)
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = modifier, tint = color)
        return
    }
    Canvas(modifier) {
        val stroke = 1.8.dp.toPx()
        val inset = 2.dp.toPx()
        when (route) {
            AppRoute.BUDGET -> drawBudgetGlyph(color, stroke, inset)
            AppRoute.ACTIVITY -> drawActivityGlyph(color, stroke, inset)
            AppRoute.HOME -> drawHomeGlyph(color, stroke, inset)
            AppRoute.SETTINGS -> drawSettingsGlyph(color, stroke, inset, surface)
            else -> Unit
        }
    }
}

/** Tabs drawn with the app's own icon set: a bank for Accounts and a pie chart for Reports. */
internal fun lucideGlyph(route: AppRoute): ImageVector? =
    when (route) {
        AppRoute.ACCOUNTS -> ConceptIcons.account
        AppRoute.REPORTS -> Lucide.ChartPie
        else -> null
    }

private fun DrawScope.drawBudgetGlyph(
    color: Color,
    stroke: Float,
    inset: Float,
) {
    val cardInset = inset * 2
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, cardInset),
        size = Size(size.width - cardInset, size.height - cardInset * 2),
        cornerRadius = CornerRadius(glyphCardCorner.toPx()),
        style = Stroke(stroke),
    )
    drawLine(
        color,
        Offset(inset, size.height * BudgetGlyph.DIVIDER_Y),
        Offset(size.width - inset, size.height * BudgetGlyph.DIVIDER_Y),
        stroke,
    )
    drawCircle(color, stroke, Offset(size.width * BudgetGlyph.COIN_X, size.height * BudgetGlyph.COIN_Y))
}

private fun DrawScope.drawActivityGlyph(
    color: Color,
    stroke: Float,
    inset: Float,
) {
    drawLine(color, Offset(inset * 2, size.height - inset), Offset(size.width - inset, size.height - inset), stroke)
    drawLine(
        color,
        Offset(size.width * ActivityGlyph.LOW_BAR_X, size.height - inset),
        Offset(size.width * ActivityGlyph.LOW_BAR_X, size.height * ActivityGlyph.LOW_BAR_TOP),
        stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * ActivityGlyph.TALL_BAR_X, size.height - inset),
        Offset(size.width * ActivityGlyph.TALL_BAR_X, inset * 2),
        stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * ActivityGlyph.MID_BAR_X, size.height - inset),
        Offset(size.width * ActivityGlyph.MID_BAR_X, size.height * ActivityGlyph.MID_BAR_TOP),
        stroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawHomeGlyph(
    color: Color,
    stroke: Float,
    inset: Float,
) {
    val roof =
        Path().apply {
            moveTo(inset, size.height * HomeGlyph.EAVES_Y)
            lineTo(size.width / 2f, inset)
            lineTo(size.width - inset, size.height * HomeGlyph.EAVES_Y)
        }
    drawPath(roof, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawRoundRect(
        color,
        topLeft = Offset(inset * HomeGlyph.WALL_INSET_FACTOR, size.height * HomeGlyph.WALL_TOP),
        size = Size(size.width - inset * HomeGlyph.WALL_INSET_FACTOR * 2, size.height * HomeGlyph.WALL_HEIGHT - inset),
        cornerRadius = CornerRadius(stroke),
        style = Stroke(stroke),
    )
}

private fun DrawScope.drawSettingsGlyph(
    color: Color,
    stroke: Float,
    inset: Float,
    surface: Color,
) {
    SettingsGlyph.sliderRows.forEachIndexed { index, fraction ->
        val y = size.height * fraction
        drawLine(
            color,
            Offset(inset, y),
            Offset(size.width - inset, y),
            stroke,
            cap = StrokeCap.Round,
        )
        val x = size.width * SettingsGlyph.knobPositions[index]
        drawCircle(surface, stroke * SettingsGlyph.KNOB_BACKING_SCALE, Offset(x, y))
        drawCircle(color, stroke, Offset(x, y), style = Stroke(stroke))
    }
}
