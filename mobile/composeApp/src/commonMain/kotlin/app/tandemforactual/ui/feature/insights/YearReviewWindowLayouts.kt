@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemSpacing
import kotlin.math.abs

internal const val YEAR_REVIEW_CLOSING_TAG = "year-review-closing"

/** The tandem at the end of a long page, so that it is still met there; [yearReviewGround] draws its road. */
@Composable
internal fun YearReviewClosingScene() {
    Box(Modifier.fillMaxWidth().height(YEAR_REVIEW_CLOSING_HEIGHT).testTag(YEAR_REVIEW_CLOSING_TAG)) {
        YearReviewBicycle(
            Modifier.align(Alignment.BottomCenter).padding(bottom = CLOSING_GROUND).size(BIKE_WIDTH, BIKE_HEIGHT),
        )
    }
}

/** A view ending on the road: where it [starts] in the scroll, and where its closing scene [ends] below that. */
internal data class YearReviewRoad(
    val starts: Int,
    val ends: Int,
)

/**
 * Hills, the [roads] and the ground under them, across the window and down to its foot. The ground below a road fades
 * while the page scrolls, so that it never lies behind the next view's words.
 */
@Composable
internal fun Modifier.yearReviewGround(
    roads: List<YearReviewRoad>,
    scroll: ScrollState,
    page: Int,
): Modifier {
    if (roads.isEmpty()) return this
    val scene = yearReviewScene
    val window = LocalWindowInfo.current.containerSize
    val drawn = LocalYearReviewDrawn.current
    return drawBehind {
        // The column stands in the middle of the window, so this much is beside it.
        val margin = ((window.width - size.width) / 2f).coerceAtLeast(TandemSpacing.extraLarge.toPx())
        roads.forEach { view ->
            val road = (view.starts - scroll.value + view.ends) - CLOSING_GROUND.toPx()
            if (road <= 0f || road >= window.height) return@forEach
            val from = Offset(-margin, road)
            val to = Offset(size.width + margin, road)
            val away = if (page > 0) abs(scroll.value - view.starts).toFloat() / (page * GROUND_FADE) else 0f
            drawClosingHills(scene.hill, from, to)
            drawRect(scene.hill, from, Size(to.x - from.x, CLOSING_GROUND.toPx()))
            val below = Offset(from.x, road + CLOSING_GROUND.toPx())
            drawRect(scene.hill, below, Size(to.x - from.x, window.height.toFloat()), alpha = (1f - away).coerceIn(0f, 1f))
            drawLine(scene.road, from, to, ROAD_WIDTH.toPx())
            val dash = DASH.toPx()
            val dashes = PathEffect.dashPathEffect(floatArrayOf(dash, dash))
            drawLine(scene.roadLine, from, to, ROAD_LINE.toPx(), pathEffect = dashes)
            drawn("road", Rect(from.x, road, to.x, road + below.y + window.height))
        }
    }
}

/** Two soft swells standing on the road, [from] and [to] its ends. */
private fun DrawScope.drawClosingHills(
    color: Color,
    from: Offset,
    to: Offset,
) {
    val across = to.x - from.x
    CLOSING_HILLS.forEach { (crest, rise) ->
        val middle = from.x + across * crest
        val half = across * HILL_HALF_WIDTH
        val top = from.y - rise.toPx()
        val hill =
            Path().apply {
                moveTo(middle - half, from.y)
                cubicTo(middle - half / 2, from.y, middle - half / 2, top, middle, top)
                cubicTo(middle + half / 2, top, middle + half / 2, from.y, middle + half, from.y)
                close()
            }
        clipRect(left = from.x, right = to.x) { drawPath(hill, color, alpha = HILL_ALPHA) }
    }
}

/** Whether a page puts its words and its details side by side. */
internal fun yearReviewColumnsFit(
    page: YearReviewPageContext?,
    width: Dp,
    height: Dp,
): Boolean = page?.hinge != null || (width >= YEAR_REVIEW_COLUMNS_FROM && (width > height || page?.compact == true))

/** Words and details side by side, each in its own views. */
@Composable
internal fun YearReviewColumnsPage(
    page: YearReviewPageContext,
    width: Dp,
    height: Dp,
    words: List<YearReviewAtom>,
    details: @Composable (width: Dp) -> List<YearReviewAtom>,
) {
    var left by remember { mutableStateOf(false to 0) }
    var right by remember { mutableStateOf(false to 0) }
    val density = LocalDensity.current
    val crowded = left.first || right.first
    val bottom =
        with(density) {
            if (crowded) height.toPx() else (page.topReserve + TandemSpacing.small).toPx() + maxOf(left.second, right.second)
        }
    LaunchedEffect(crowded, bottom) { if (left.second > 0) page.onMeasured(crowded, bottom) }
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reserve = if (page.ownRoad) foot else page.bottomReserve
    val hinge = page.hinge
    val across = if (hinge == null) minOf(width, TWO_COLUMN_MAX_WIDTH) else width
    val rest = hinge?.let { width - (it.first + it.second).dp } ?: (across / 2)
    val rows = details(rest - TandemSpacing.large - TandemSpacing.extraLarge)
    Box(Modifier.fillMaxSize().padding(top = page.topReserve), contentAlignment = Alignment.TopCenter) {
        Row(Modifier.width(across).fillMaxHeight()) {
            val start =
                if (hinge == null) {
                    Modifier.weight(1f).padding(start = TandemSpacing.extraLarge, end = TandemSpacing.large)
                } else {
                    Modifier.width(hinge.first.dp).padding(horizontal = TandemSpacing.extraLarge)
                }
            YearReviewViews(
                words,
                start.fillMaxHeight().padding(top = TandemSpacing.small),
                // A low window keeps its road for the details' side.
                if (page.compact) foot else reserve,
                foot,
                YearReviewClosing.NEVER,
            ) { more, px -> left = more to px }
            if (hinge != null) Spacer(Modifier.width(hinge.second.dp))
            YearReviewViews(
                rows,
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = TandemSpacing.large, end = TandemSpacing.extraLarge)
                    .padding(top = TandemSpacing.small),
                reserve,
                foot,
                YearReviewClosing.NEVER,
            ) { more, px -> right = more to px }
        }
    }
}

/**
 * A page on a window folded half open like a laptop: the title and its figure stand above the fold, the details below
 * it, so that nothing lies on the fold.
 */
@Composable
internal fun YearReviewTabletopPage(
    page: YearReviewPageContext,
    words: List<YearReviewAtom>,
    width: Dp,
    details: @Composable (width: Dp) -> List<YearReviewAtom>,
) {
    val fold = page.fold ?: return
    var lower by remember { mutableIntStateOf(0) }
    val bottom = with(LocalDensity.current) { (fold.first + fold.second).dp.toPx() + TandemSpacing.small.toPx() + lower }
    LaunchedEffect(bottom) { page.onMeasured(true, bottom) }
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val half =
        Modifier
            .widthIn(max = HALF_MAX_WIDTH)
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.extraLarge)
            .padding(top = TandemSpacing.small)
    val rows = details(minOf(width, HALF_MAX_WIDTH) - TandemSpacing.extraLarge * 2)
    Column(Modifier.fillMaxSize().padding(top = page.topReserve), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(yearReviewAboveFold(fold, page.topReserve))) {
            YearReviewViews(words, half, 0.dp, 0.dp, YearReviewClosing.NEVER)
        }
        Spacer(Modifier.height(fold.second.dp))
        YearReviewViews(rows, half.weight(1f), foot, foot, YearReviewClosing.WHERE_ROOM) { _, px -> lower = px }
    }
}

/** The room between the header, [top] high, and the [fold]. */
internal fun yearReviewAboveFold(
    fold: Pair<Float, Float>,
    top: Dp,
): Dp = (fold.first.dp - top).coerceAtLeast(0.dp)

private val HALF_MAX_WIDTH = 560.dp
private val TWO_COLUMN_MAX_WIDTH = 1_040.dp

/** The road, the tandem and a tandem's height of sky above it. */
internal val YEAR_REVIEW_CLOSING_HEIGHT = 168.dp
private val CLOSING_GROUND = 16.dp
private val ROAD_WIDTH = 10.dp
private val ROAD_LINE = 1.5.dp
private val DASH = 10.dp
private val BIKE_WIDTH = 96.dp
private val BIKE_HEIGHT = 76.dp
private val CLOSING_HILLS = listOf(0.22f to 64.dp, 0.8f to 92.dp)
private const val HILL_HALF_WIDTH = 0.42f
private const val HILL_ALPHA = 0.45f
private const val GROUND_FADE = 0.2f
