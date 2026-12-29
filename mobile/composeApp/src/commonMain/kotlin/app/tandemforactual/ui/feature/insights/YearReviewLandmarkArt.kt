package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/** A flat one-colour landmark standing on [base], [tall] high. */
internal fun DrawScope.landmark(
    silhouette: YearReviewSilhouette,
    base: Offset,
    tall: Float,
    color: Color,
) {
    when (silhouette) {
        YearReviewSilhouette.EIFFEL_TOWER -> eiffelTower(base, tall, color)
        YearReviewSilhouette.CN_TOWER -> stacked(base, tall, color, CN_TOWER)
        YearReviewSilhouette.EMPIRE_STATE -> stacked(base, tall, color, EMPIRE_STATE)
        YearReviewSilhouette.BERLIN_TV_TOWER -> berlinTvTower(base, tall, color)
        else -> Unit
    }
}

/** A part of a silhouette, in hundredths of its height: centred [x] off the middle, from [bottom] up to [top]. */
private class Part(
    val x: Float,
    val bottom: Float,
    val top: Float,
    val bottomWide: Float,
    val topWide: Float = bottomWide,
)

private fun DrawScope.stacked(
    base: Offset,
    tall: Float,
    color: Color,
    parts: List<Part>,
) {
    val unit = tall / HUNDRED
    parts.forEach { part ->
        val middle = base.x + part.x * unit
        val low = base.y - part.bottom * unit
        val high = base.y - part.top * unit
        val path =
            Path().apply {
                moveTo(middle - part.bottomWide * unit / 2, low)
                lineTo(middle + part.bottomWide * unit / 2, low)
                lineTo(middle + part.topWide * unit / 2, high)
                lineTo(middle - part.topWide * unit / 2, high)
                close()
            }
        drawPath(path, color)
    }
}

/** Four legs curving in over an arch, two decks and the mast. */
private fun DrawScope.eiffelTower(
    base: Offset,
    tall: Float,
    color: Color,
) {
    val unit = tall / HUNDRED

    fun x(value: Float) = base.x + value * unit

    fun y(value: Float) = base.y - value * unit
    val legs =
        Path().apply {
            moveTo(x(value = -22f), y(value = 0f))
            quadraticTo(x(value = -7f), y(value = 24f), x(value = -2f), y(value = 90f))
            lineTo(x(value = 2f), y(value = 90f))
            quadraticTo(x(value = 7f), y(value = 24f), x(value = 22f), y(value = 0f))
            lineTo(x(value = 13f), y(value = 0f))
            cubicTo(x(value = 9f), y(value = 17f), x(value = -9f), y(value = 17f), x(value = -13f), y(value = 0f))
            close()
        }
    drawPath(legs, color)
    DECKS.forEach { (height, wide) ->
        drawRect(color, Offset(x(-wide / 2), y(height)), Size(wide * unit, DECK_TALL * unit))
    }
    drawRect(color, Offset(x(value = -0.6f), y(value = 100f)), Size(MAST_WIDE * unit, MAST_TALL * unit))
}

/** A slim shaft through its sphere, then the striped antenna. */
private fun DrawScope.berlinTvTower(
    base: Offset,
    tall: Float,
    color: Color,
) {
    stacked(base, tall, color, BERLIN_SHAFT)
    drawCircle(color, SPHERE_RADIUS * tall / HUNDRED, Offset(base.x, base.y - SPHERE_AT * tall / HUNDRED))
}

private const val SPHERE_RADIUS = 5.5f
private const val SPHERE_AT = 57f
private const val HUNDRED = 100f
private const val DECK_TALL = 3f
private const val MAST_WIDE = 1.2f
private const val MAST_TALL = 11f
private val DECKS = listOf(20f to 26f, 37f to 15f, 90f to 7f)

private val CN_TOWER =
    listOf(
        Part(x = 0f, bottom = 0f, top = 60f, bottomWide = 11f, topWide = 4f),
        Part(x = 0f, bottom = 60f, top = 62f, bottomWide = 5f, topWide = 13f),
        Part(x = 0f, bottom = 62f, top = 66f, bottomWide = 13f),
        Part(x = 0f, bottom = 66f, top = 68f, bottomWide = 13f, topWide = 4f),
        Part(x = 0f, bottom = 68f, top = 80f, bottomWide = 3f),
        Part(x = 0f, bottom = 80f, top = 82f, bottomWide = 6f),
        Part(x = 0f, bottom = 82f, top = 100f, bottomWide = 2f, topWide = 0.6f),
    )

private val EMPIRE_STATE =
    listOf(
        Part(x = 0f, bottom = 0f, top = 14f, bottomWide = 30f),
        Part(x = 0f, bottom = 14f, top = 62f, bottomWide = 19f),
        Part(x = 0f, bottom = 62f, top = 72f, bottomWide = 15f),
        Part(x = 0f, bottom = 72f, top = 80f, bottomWide = 10f),
        Part(x = 0f, bottom = 80f, top = 86f, bottomWide = 5f, topWide = 3f),
        Part(x = 0f, bottom = 86f, top = 100f, bottomWide = 1.6f, topWide = 0.8f),
    )

private val BERLIN_SHAFT =
    listOf(
        Part(x = 0f, bottom = 0f, top = 55f, bottomWide = 8f, topWide = 3.6f),
        Part(x = 0f, bottom = 61f, top = 68f, bottomWide = 4f, topWide = 3f),
        Part(x = 0f, bottom = 68f, top = 100f, bottomWide = 1.8f, topWide = 0.6f),
    )
