@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.hingeSplit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.LocalTabletopFold
import app.tandemforactual.ui.design.theme.LocalTandemPalette
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemScenery
import app.tandemforactual.ui.design.theme.tandemSystemBarsDarkOverride
import kotlin.math.abs
import kotlinx.coroutines.launch

/** What the stage tells the page it is showing. */
internal data class YearReviewPageContext(
    val isCurrent: Boolean,
    val revealed: Boolean,
    val onRevealed: () -> Unit,
    val topReserve: Dp,
    val bottomReserve: Dp,
    /** The width before a splitting hinge and the hinge's own width, in dp. */
    val hinge: Pair<Float, Float>?,
    val compact: Boolean,
    /** How far swiping has turned the tandem's wheels, in radians. */
    val turned: () -> Float = { 0f },
    /** How much of this page is on screen, 0 to 1. */
    val shown: () -> Float = { 1f },
    /** Turns the page by one, forward or back. */
    val turn: (Int) -> Unit = {},
    /** The room above a horizontal fold half open and the fold's own height, in dp. */
    val fold: Pair<Float, Float>? = null,
    /** Whether the page draws a road and a tandem of its own. */
    val ownRoad: Boolean = false,
    /** Reports whether the page needs more than its room, and where its content ends in px. */
    val onMeasured: (overflows: Boolean, bottom: Float) -> Unit = { _, _ -> },
    /** Reports the right and bottom edges, in px, of words that stand beside the scene. */
    val onBeside: (Offset) -> Unit = {},
)

internal val LocalYearReviewPage = compositionLocalOf<YearReviewPageContext?> { null }

/** Whether a sheet lies over the story, so that nothing behind it has to move. */
internal val LocalYearReviewCovered = compositionLocalOf { false }

/** One page of the story as the stage sees it. */
internal data class YearReviewStagePage(
    val kind: YearReviewPageKind,
    val tone: YearReviewTone,
    val season: TandemSeason,
    val title: String,
)

/** A page's colours, and the palette shared parts see on it. */
private class YearReviewPageColors(
    val scenery: TandemScenery,
    val scene: YearReviewSceneColors,
    val palette: TandemPalette,
)

@Composable
private fun rememberYearReviewPageColors(
    state: AppState,
    pages: List<YearReviewStagePage>,
): List<YearReviewPageColors> {
    val themed = tandemPalette
    val night =
        remember(state.accent, state.colorVision, state.highContrast) {
            tandemPaletteFor(ThemeMode.DARK, true, state.accent, state.colorVision, state.highContrast)
        }
    return remember(pages, themed, night) {
        pages.map { page ->
            val themedScenery = tandemScenery(page.season, themed)
            val palette = if (themedScenery.dark && themed.background.luminance() >= 0.5f) night else themed
            val scene = yearReviewSceneColors(palette, page.tone, themedScenery)
            YearReviewPageColors(themedScenery, scene, yearReviewPagePalette(palette, scene, themedScenery))
        }
    }
}

/**
 * The full-screen story: one landscape behind a pager of pages, under the progress header. [initialPage] is read once;
 * [onPage] reports where the reader is so it survives a rotation or a fold.
 */
@Composable
internal fun YearReviewStage(
    state: AppState,
    pages: List<YearReviewStagePage>,
    hills: List<Float>,
    yearLabel: String,
    initialPage: Int,
    onPage: (Int) -> Unit,
    onClose: () -> Unit,
    page: @Composable (YearReviewPageKind) -> Unit,
) {
    val colors = rememberYearReviewPageColors(state, pages)
    val pageCount = rememberUpdatedState(pages.size)
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, pages.lastIndex)) { pageCount.value }
    val current = pager.currentPage.coerceIn(0, pages.lastIndex)
    val reduceMotion = tandemReduceMotion
    YearReviewStageEffects(pager, onPage, colors[current].scenery.dark)
    val move = rememberYearReviewTurn(pager, pages.lastIndex)
    val stage = remember { YearReviewStageState() }
    var headerPx by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().yearReviewKeys(move)) {
        val density = LocalDensity.current
        var leftPx by remember { mutableFloatStateOf(0f) }
        var widthPx by remember { mutableFloatStateOf(0f) }
        val split = hingeSplit(LocalWindowHinge.current, leftPx, widthPx, density.density)
        stage.compact = maxHeight < COMPACT_HEIGHT
        val height = constraints.maxHeight.toFloat()

        fun position(): Float = if (reduceMotion) pager.currentPage.toFloat() else pager.currentPage + pager.currentPageOffsetFraction
        val context =
            yearReviewPageContext(headerPx, split, stage.compact)
                .copy(turned = { yearReviewWheelAngle(position()) }, turn = move)
        val ride =
            YearReviewRide(
                sceneries = colors.map { it.scenery },
                months = hills,
                position = ::position,
                settled = { !pager.isScrollInProgress },
                recede = { stage.between(pages, position()) { stage.recede(it) } },
                skyRecede = { stage.between(pages, position()) { stage.skyRecede(it) } },
                bare = { stage.between(pages, position()) { stage.bare(it) } },
                pageTop = { stage.pageTop(pages[it].kind, height) },
                clearTop = { stage.clearTop(pages, position(), height) },
                contentBottom = { stage.contentBottom(pages, position()) },
                foot = WindowInsets.navigationBars.getBottom(density).toFloat(),
                riderlessPages = pages.indices.filter { stage.riderless(pages[it].kind) }.toSet(),
                bikeAside = stage.compact,
                hinge = split?.shareOf(maxWidth),
                accent = tandemPalette.accent,
                moving = !reduceMotion,
                pageFloor = { stage.floor(pages[it].kind, height) },
                beside = { stage.beside[pages[it].kind] ?: Offset.Zero },
                drawn = LocalYearReviewDrawn.current,
            )
        YearReviewScenery(ride, santa = pages.last().kind == YearReviewPageKind.FINISH)
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .onGloballyPositioned {
                    leftPx = it.positionInWindow().x
                    widthPx = it.size.width.toFloat()
                }.yearReviewEdgeTaps(move),
        ) {
            YearReviewPages(pager, pages, colors, context, stage, page)
        }
        Box(Modifier.onSizeChanged { headerPx = it.height }) {
            val titles = pages.map { it.title }
            YearReviewPageTheme(colors[current]) { YearReviewProgressHeader(pager, titles, yearLabel, move, stage.compact, onClose) }
        }
    }
}

/** The landscape, and on a story that reaches Christmas, Santa over it. */
@Composable
private fun YearReviewScenery(
    ride: YearReviewRide,
    santa: Boolean,
) {
    YearReviewLandscape(ride)
    if (santa) YearReviewSleigh(ride)
}

/** What the pages report back to the landscape behind them. */
private class YearReviewStageState {
    private val overflowing = mutableStateMapOf<YearReviewPageKind, Boolean>()
    private val bottoms = mutableStateMapOf<YearReviewPageKind, Float>()
    var compact by mutableStateOf(false)
    val beside = mutableStateMapOf<YearReviewPageKind, Offset>()

    fun measured(
        kind: YearReviewPageKind,
        overflows: Boolean,
        bottom: Float,
    ) {
        overflowing[kind] = overflows
        bottoms[kind] = bottom
    }

    /** A dense page keeps only the ground below it, and so does every page of a low window but its cover. */
    fun recede(kind: YearReviewPageKind): Float {
        val low = compact && kind != YearReviewPageKind.COVER
        return if (low || kind == YearReviewPageKind.RIDE || overflowing[kind] == true) 1f else 0f
    }

    /** A page with a road of its own has no tandem behind it, nor has one too long for the window. */
    fun riderless(kind: YearReviewPageKind): Boolean = kind in OWN_ROAD_PAGES || overflowing[kind] == true

    /** 1 where a long page scrolls over plain sky and soft far hills: its road comes at the end of what scrolls. */
    fun bare(kind: YearReviewPageKind): Float = if (overflowing[kind] == true) 1f else 0f

    fun between(
        pages: List<YearReviewStagePage>,
        position: Float,
        value: (YearReviewPageKind) -> Float,
    ): Float {
        val from = position.toInt().coerceIn(0, pages.lastIndex)
        val to = (from + 1).coerceAtMost(pages.lastIndex)
        return lerp(value(pages[from].kind), value(pages[to].kind), (position - from).coerceIn(0f, 1f))
    }

    /** The month page's sky is open above its mountain. */
    fun skyRecede(kind: YearReviewPageKind): Float = if (!compact && kind == YearReviewPageKind.RIDE) 0f else recede(kind)

    fun pageTop(
        kind: YearReviewPageKind,
        height: Float,
    ): Float = (bottoms[kind] ?: height).coerceAtMost(height)

    /** A page's last line, or 0 where it takes the whole window. */
    fun floor(
        kind: YearReviewPageKind,
        height: Float,
    ): Float = (bottoms[kind] ?: 0f).takeIf { it < height - 1f } ?: 0f

    fun contentBottom(
        pages: List<YearReviewStagePage>,
        position: Float,
    ): Float = between(pages, position) { bottoms[it] ?: 0f }

    /** Below the text, moving from one page's end to the next one's as the pages do. */
    fun clearTop(
        pages: List<YearReviewStagePage>,
        position: Float,
        height: Float,
    ): Float = between(pages, position) { pageTop(it, height) }
}

/** What every page shares; the pager fills in the rest for each one. */
@Composable
private fun yearReviewPageContext(
    headerPx: Int,
    split: Pair<Float, Float>?,
    compact: Boolean,
): YearReviewPageContext {
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scale = LocalDensity.current.density
    val fold = LocalTabletopFold.current?.let { it.top / scale to (it.bottom - it.top) / scale }
    return YearReviewPageContext(
        isCurrent = false,
        revealed = false,
        onRevealed = {},
        topReserve = with(LocalDensity.current) { headerPx.toDp() },
        bottomReserve = navigation + STRIP_RESERVE,
        hinge = split,
        compact = compact,
        fold = fold,
    )
}

@Composable
private fun YearReviewPageTheme(
    colors: YearReviewPageColors,
    content: @Composable () -> Unit,
) {
    val appPalette = LocalYearReviewAppPalette.current ?: tandemPalette
    CompositionLocalProvider(
        LocalYearReviewAppPalette provides appPalette,
        LocalTandemPalette provides colors.palette,
        LocalYearReviewScene provides colors.scene,
        content = content,
    )
}

/** Tells of the page come to rest; the status and navigation bar icons follow the sky behind them. */
@Composable
private fun YearReviewStageEffects(
    pager: PagerState,
    onPage: (Int) -> Unit,
    dark: Boolean,
) {
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { onPage(it) } }
    DisposableEffect(dark) {
        tandemSystemBarsDarkOverride = dark
        onDispose { tandemSystemBarsDarkOverride = null }
    }
}

@Composable
private fun rememberYearReviewTurn(
    pager: PagerState,
    lastPage: Int,
): (Int) -> Unit {
    val scope = rememberCoroutineScope()
    val reduceMotion = tandemReduceMotion
    return { step ->
        val target = (pager.targetPage + step).coerceIn(0, lastPage)
        scope.launch { if (reduceMotion) pager.scrollToPage(target) else pager.animateScrollToPage(target) }
    }
}

/** The hinge as shares of a stage [width] wide. */
private fun Pair<Float, Float>.shareOf(width: Dp): ClosedFloatingPointRange<Float> = first / width.value..(first + second) / width.value

@Composable
private fun YearReviewPages(
    pager: PagerState,
    pages: List<YearReviewStagePage>,
    colors: List<YearReviewPageColors>,
    context: YearReviewPageContext,
    stage: YearReviewStageState,
    page: @Composable (YearReviewPageKind) -> Unit,
) {
    var revealed by rememberSaveable { mutableIntStateOf(0) }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        key = { pages.getOrNull(it)?.kind?.ordinal ?: -1 - it },
    ) { index ->
        val kind = pages.getOrNull(index)?.kind ?: return@HorizontalPager
        val bit = 1 shl kind.ordinal
        YearReviewPageTheme(colors[index]) {
            CompositionLocalProvider(
                LocalYearReviewPage provides
                    context.copy(
                        isCurrent = pager.currentPage == index,
                        shown = { 1f - abs(pager.currentPage + pager.currentPageOffsetFraction - index) },
                        revealed = revealed and bit != 0,
                        onRevealed = { revealed = revealed or bit },
                        onMeasured = { overflows, bottom -> stage.measured(kind, overflows, bottom) },
                        onBeside = { stage.beside[kind] = it },
                        ownRoad = kind in OWN_ROAD_PAGES,
                    ),
            ) {
                page(kind)
            }
        }
    }
}

/** A tap near either edge turns the page, unless something on the page took it. */
@Composable
private fun Modifier.yearReviewEdgeTaps(move: (Int) -> Unit): Modifier {
    val turn = rememberUpdatedState(move)
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return pointerInput(forward) {
        detectTapGestures { at ->
            val share = at.x / size.width
            if (share < EDGE_SHARE) turn.value(-forward)
            if (share > 1f - EDGE_SHARE) turn.value(forward)
        }
    }
}

/**
 * Page keys turn the pages, and so do the arrows while nothing inside the story has the focus; with something focused
 * the arrows are its own, to move between the year chips or the months.
 */
@Composable
private fun Modifier.yearReviewKeys(move: (Int) -> Unit): Modifier {
    val focus = remember { FocusRequester() }
    var own by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    // What had the focus may have left with its page.
    LaunchedEffect(focus, held) { if (!held) runCatching { focus.requestFocus() } }
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return onKeyEvent { event ->
        val step =
            when (event.key) {
                Key.DirectionRight -> if (own) forward else 0
                Key.DirectionLeft -> if (own) -forward else 0
                Key.PageDown -> 1
                Key.PageUp -> -1
                else -> 0
            }
        if (step != 0 && event.type == KeyEventType.KeyDown) move(step)
        step != 0
    }.onFocusChanged {
        own = it.isFocused
        held = it.hasFocus
    }.focusRequester(focus)
        .focusable()
}

private val OWN_ROAD_PAGES = setOf(YearReviewPageKind.MONEY, YearReviewPageKind.RIDE)
private const val EDGE_SHARE = 0.18f
private val STRIP_RESERVE = 76.dp
private val COMPACT_HEIGHT = 480.dp
