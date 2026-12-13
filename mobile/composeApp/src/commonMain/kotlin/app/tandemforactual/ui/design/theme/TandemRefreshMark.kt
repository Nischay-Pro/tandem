@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val REFRESH_UNITS = 32f
private const val SOURCE_SCALE = REFRESH_UNITS / 1_248f
private const val REFRESH_STROKE = 2.56f
private const val SEGMENTS = 4
private const val POINTS_PER_CUBIC = 3

private val logoStrokes =
    listOf(
        straightStroke(Offset(180f, 365f) * SOURCE_SCALE, Offset(880f, 165f) * SOURCE_SCALE),
        straightStroke(Offset(360f, 469.57378f) * SOURCE_SCALE, Offset(1_060f, 269.57378f) * SOURCE_SCALE),
        straightStroke(Offset(620f, 239.28572f) * SOURCE_SCALE, Offset(620f, 1_112.8989f) * SOURCE_SCALE),
    )
private val sweepStrokes =
    listOf(
        arcStroke(radius = 10.2f, startDegrees = 205f, endDegrees = 345f),
        straightStroke(Offset(21.3f, 7f), Offset(26.1f, 13.35f)),
        arcStroke(radius = 10.2f, startDegrees = 20f, endDegrees = 180f),
    )

/** The Tandem mark bending into a double refresh sweep as [morph] goes from `0f` to `1f`, turned by [rotation] degrees. */
@Composable
internal fun TandemRefreshMark(
    morph: Float,
    rotation: Float,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.semantics { this.contentDescription = contentDescription }) {
        val scale = size.minDimension / REFRESH_UNITS
        val stroke = Stroke(width = REFRESH_STROKE * scale, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        rotate(rotation) {
            refreshMarkStrokes(morph).forEach { points ->
                val path = Path()
                path.moveTo(points[0].x * scale, points[0].y * scale)
                for (index in 1 until points.size step POINTS_PER_CUBIC) {
                    val (first, second, end) = points.subList(index, index + POINTS_PER_CUBIC).map { it * scale }
                    path.cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
                }
                drawPath(path, color, style = stroke)
            }
        }
    }
}

/** Bezier control points, in a 32-unit box, for each stroke of the mark [morph] of the way to the sweep. */
internal fun refreshMarkStrokes(morph: Float): List<List<Offset>> =
    logoStrokes.zip(sweepStrokes) { from, to -> from.zip(to) { start, end -> lerp(start, end, morph.coerceIn(0f, 1f)) } }

private fun straightStroke(
    start: Offset,
    end: Offset,
): List<Offset> = List(POINTS_PER_CUBIC * SEGMENTS + 1) { lerp(start, end, it / (POINTS_PER_CUBIC * SEGMENTS).toFloat()) }

private fun arcStroke(
    radius: Float,
    startDegrees: Float,
    endDegrees: Float,
): List<Offset> {
    val start = startDegrees * PI.toFloat() / 180f
    val step = (endDegrees - startDegrees) / SEGMENTS * PI.toFloat() / 180f
    val handle = 4f / 3f * tan(step / 4f) * radius

    fun point(angle: Float) = Offset(REFRESH_UNITS / 2 + radius * cos(angle), REFRESH_UNITS / 2 + radius * sin(angle))

    return buildList {
        add(point(start))
        repeat(SEGMENTS) { index ->
            val from = start + index * step
            val to = from + step
            add(point(from) + Offset(-sin(from), cos(from)) * handle)
            add(point(to) - Offset(-sin(to), cos(to)) * handle)
            add(point(to))
        }
    }
}
