@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.note_show_more
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** A card that rows share. Rows of one card that stand in one view have one background with rounded ends. */
internal class YearReviewCard(
    val ruled: Boolean = false,
    val surface: @Composable (rows: @Composable () -> Unit) -> Unit,
)

/** A part of a page that one view holds whole: a drawing with what stands on it, a chart, a row of a card. */
internal class YearReviewAtom(
    val card: YearReviewCard? = null,
    /** Stands further from what comes before it. */
    val wide: Boolean = false,
    /** Whole pieces to show in its place where no view is tall enough for it. */
    val pieces: List<YearReviewAtom> = emptyList(),
    val content: @Composable () -> Unit,
)

/** Where the closing scene goes: nowhere, at the foot of every one of several views with room, or wherever there's room. */
internal enum class YearReviewClosing { NEVER, AFTER_VIEWS, WHERE_ROOM }

/** A test's handle on a card that must be whole, its shadow included. */
internal const val YEAR_REVIEW_CARD_TAG = "year-review-card"

/** Whether a row is the first of its card in a view, where nothing needs ruling off. */
internal val LocalYearReviewFirstRow = compositionLocalOf { false }

/** How far gaps and drawings are drawn in to make a page fit. Text is never touched. */
internal val LocalYearReviewSqueeze = compositionLocalOf { 1f }

/** How far a page may be drawn in. */
internal val LocalYearReviewCompactShare = compositionLocalOf { COMPACT_SHARE }

/** Told of every time a page is laid out: a test's way to stop a layout that doesn't come to rest. */
internal val LocalYearReviewSettled = compositionLocalOf { {} }

/** This length as the page is drawn in. */
@Composable
@ReadOnlyComposable
internal fun Dp.yearReviewDrawnIn(): Dp = this * LocalYearReviewSqueeze.current

private class YearReviewGaps(
    val gap: Int,
    val wide: Int,
    val rule: Int,
) {
    fun before(
        atoms: List<YearReviewAtom>,
        index: Int,
    ): Int {
        val atom = atoms[index]
        val card = atom.card
        return when {
            index > 0 && card != null && atoms[index - 1].card === card -> if (card.ruled) rule else 0
            atom.wide -> wide
            else -> gap
        }
    }
}

/** The room each of several views has in a [window], the cue under it and its edges taken off. */
internal fun yearReviewViewHeight(window: Dp): Dp = (window - CUE - YEAR_REVIEW_VIEW_EDGE * 2).coerceAtLeast(0.dp)

/**
 * [atoms] in as few views as hold them, see [yearReviewPack]. [reserve] is what the road behind takes at the foot, kept
 * clear while the page fits above it, and [foot] what is never drawn on.
 */
@Composable
internal fun YearReviewViews(
    parts: List<YearReviewAtom>,
    modifier: Modifier,
    reserve: Dp,
    foot: Dp,
    closing: YearReviewClosing,
    onMeasured: (crowded: Boolean, height: Int) -> Unit = { _, _ -> },
) {
    val share = LocalYearReviewCompactShare.current
    val settled = LocalYearReviewSettled.current
    SubcomposeLayout(modifier) { constraints ->
        settled()
        val full = constraints.maxHeight
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val window = full - foot.roundToPx()
        val edge = YEAR_REVIEW_VIEW_EDGE.roundToPx()
        val view = yearReviewViewHeight(window.toDp()).roundToPx().coerceAtLeast(1)
        val atoms =
            parts.flatMapIndexed { index, atom ->
                val tall =
                    atom.pieces.isNotEmpty() && subcompose("t$index") { YearReviewUnseen(atom, share) }
                        .first()
                        .measure(loose)
                        .height > view + 2 * edge
                if (tall) atom.pieces else listOf(atom)
            }

        fun measured(
            drawnIn: Float,
            gaps: YearReviewGaps,
            slot: String,
        ) = atoms.mapIndexed { index, atom ->
            val copy = subcompose("$slot$index") { YearReviewUnseen(atom, drawnIn) }.first()
            YearReviewMeasure(copy.measure(loose).height, gaps.before(atoms, index))
        }
        val rule = 1.dp.roundToPx()
        val normal = YearReviewGaps(TandemSpacing.medium.roundToPx(), TandemSpacing.extraLarge.roundToPx(), rule)
        val closer = YearReviewGaps(TandemSpacing.small.roundToPx(), TandemSpacing.medium.roundToPx(), rule)
        val packing =
            yearReviewPack(
                measured(1f, normal, "n"),
                measured(share, closer, "c"),
                listOf(full - reserve.roundToPx(), window - edge),
                view,
                2 * edge,
            )
        val gaps = if (packing.compact) closer else normal
        val drawnIn = if (packing.compact) share else 1f
        val body =
            subcompose("views") {
                val height = packing.views.sumOf { it.height }
                val crowded = packing.scrolls || height > full - reserve.roundToPx()
                // A column shorter than its room stands in the middle of it.
                val reported = if (packing.scrolls) full else height + (constraints.minHeight - height).coerceAtLeast(0) / 2
                // The report itself changes with the header's height, which is measured after the first pass.
                LaunchedEffect(crowded, reported, onMeasured) { onMeasured(crowded, reported) }
                CompositionLocalProvider(LocalYearReviewSqueeze provides drawnIn) {
                    YearReviewPacked(atoms, packing, closing, view + 2 * edge, window) { index -> gaps.before(atoms, index) }
                }
            }.first().measure(constraints.copy(minHeight = 0))
        layout(body.width, body.height) { body.place(0, 0) }
    }
}

/** A copy that is only measured. */
@Composable
private fun YearReviewUnseen(
    atom: YearReviewAtom,
    drawnIn: Float,
) {
    CompositionLocalProvider(LocalYearReviewSqueeze provides drawnIn) {
        Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            val card = atom.card
            if (card == null) atom.content() else card.surface { atom.content() }
        }
    }
}

@Composable
private fun YearReviewPacked(
    atoms: List<YearReviewAtom>,
    packing: YearReviewPacking,
    closing: YearReviewClosing,
    view: Int,
    window: Int,
    gapBefore: (Int) -> Int,
) {
    val scroll = rememberScrollState()
    val page = if (packing.scrolls) view else 0
    val fling = rememberYearReviewFling(scroll, page)
    val density = LocalDensity.current
    val roads = with(density) { yearReviewRoads(packing, closing, page, window) }
    Column(Modifier.fillMaxWidth().yearReviewGround(roads, scroll, page)) {
        val height = if (page > 0) Modifier.height(with(density) { page.toDp() }) else Modifier
        Column(Modifier.fillMaxWidth().then(height).verticalScroll(scroll, flingBehavior = fling)) {
            packing.views.forEachIndexed { number, held ->
                val last = number == packing.views.lastIndex
                val wanted = closing.ends(last, page > 0)
                val room = if (page > 0) held.slots * page else window
                YearReviewView(atoms, held, room, page > 0, wanted, gapBefore)
            }
        }
        if (page > 0) YearReviewMore(scroll, page, grounded = roads.isNotEmpty())
    }
}

/** The cue under the views, over the road's ground where the page has one. */
@Composable
private fun YearReviewMore(
    scroll: ScrollState,
    page: Int,
    grounded: Boolean,
) {
    val still = tandemReduceMotion
    Box(Modifier.fillMaxWidth().height(CUE), contentAlignment = Alignment.Center) {
        if (scroll.canScrollForward) {
            val tint = if (grounded) yearReviewScene.content else yearReviewScene.secondary
            YearReviewMoreCue(tint) {
                val next = (scroll.value / page + 1) * page
                if (still) scroll.scrollTo(next) else scroll.animateScrollTo(next)
            }
        }
    }
}

private fun YearReviewClosing.ends(
    last: Boolean,
    paged: Boolean,
): Boolean = (this == YearReviewClosing.WHERE_ROOM && last) || (this == YearReviewClosing.AFTER_VIEWS && paged)

/** Each view that ends on the road: where it starts in the scroll and where its closing scene ends below that. */
private fun Density.yearReviewRoads(
    packing: YearReviewPacking,
    closing: YearReviewClosing,
    page: Int,
    window: Int,
): List<YearReviewRoad> {
    var top = 0
    return packing.views.mapIndexedNotNull { number, view ->
        val room = if (page > 0) view.slots * page else window
        val edge = if (page > 0) ((room - view.height) / 2).coerceIn(0, YEAR_REVIEW_VIEW_EDGE.roundToPx()) else 0
        val spare = room - view.height - 2 * edge
        val wanted = closing.ends(number == packing.views.lastIndex, page > 0)
        val road = YearReviewRoad(top, room - edge)
        top += room
        road.takeIf { wanted && spare >= YEAR_REVIEW_CLOSING_HEIGHT.roundToPx() }
    }
}

/** One view [room] tall, as tall as that while there are others, the closing scene at its foot where it fits. */
@Composable
private fun YearReviewView(
    atoms: List<YearReviewAtom>,
    view: YearReviewView,
    room: Int,
    paged: Boolean,
    closing: Boolean,
    gapBefore: (Int) -> Int,
) {
    val density = LocalDensity.current
    // Room at both edges of a view, so that no shadow is cut off or shows from the next one.
    val free = with(density) { ((room - view.height) / 2).coerceAtLeast(0).toDp() }
    val edge = if (paged) minOf(YEAR_REVIEW_VIEW_EDGE, free) else 0.dp
    val spare = with(density) { (room - view.height).toDp() } - edge * 2
    val least = if (paged) Modifier.heightIn(min = with(density) { room.toDp() }) else Modifier
    Column(Modifier.fillMaxWidth().then(least).padding(vertical = edge)) {
        YearReviewRuns(atoms, view.atoms, gapBefore)
        if (closing && spare >= YEAR_REVIEW_CLOSING_HEIGHT) {
            Spacer(Modifier.height(spare - YEAR_REVIEW_CLOSING_HEIGHT))
            YearReviewClosingScene()
        }
    }
}

/** One view's parts, rows of one card together on it. */
@Composable
private fun YearReviewRuns(
    atoms: List<YearReviewAtom>,
    held: List<Int>,
    gapBefore: (Int) -> Int,
) {
    val runs = mutableListOf<MutableList<Int>>()
    held.forEach { index ->
        val last = runs.lastOrNull()
        val card = atoms[index].card
        if (last != null && card != null && atoms[last.last()].card === card) last += index else runs += mutableListOf(index)
    }
    val density = LocalDensity.current
    runs.forEachIndexed { number, run ->
        if (number > 0) Spacer(Modifier.height(with(density) { gapBefore(run.first()).toDp() }))
        val card = atoms[run.first()].card
        if (card == null) {
            Box(Modifier.fillMaxWidth()) { atoms[run.first()].content() }
        } else {
            card.surface {
                run.forEachIndexed { row, index ->
                    if (row > 0 && card.ruled) DividerLine()
                    CompositionLocalProvider(LocalYearReviewFirstRow provides (row == 0)) { atoms[index].content() }
                }
            }
        }
    }
}

/** The mark that there is more below, which brings it up. */
@Composable
private fun YearReviewMoreCue(
    tint: Color,
    onClick: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val label = stringResource(Res.string.note_show_more)
    TandemIconButton(Lucide.ChevronDown, label, sizeDp = CUE.value.toInt(), tint = tint) {
        scope.launch { onClick() }
    }
}

private const val COMPACT_SHARE = 0.76f
private val CUE = 48.dp
internal val YEAR_REVIEW_VIEW_EDGE = 6.dp
