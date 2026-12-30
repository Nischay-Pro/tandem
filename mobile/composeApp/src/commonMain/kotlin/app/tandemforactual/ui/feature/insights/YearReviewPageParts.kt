@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemReduceMotion

@Composable
internal fun rememberYearReviewReveal(): State<Float> {
    val page = LocalYearReviewPage.current
    val reduceMotion = tandemReduceMotion
    val progress = remember { Animatable(if (page == null || page.revealed || reduceMotion) 1f else 0f) }
    val current = page?.isCurrent == true
    LaunchedEffect(current, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else if (current && progress.value < 1f) {
            progress.animateTo(1f, tween(REVEAL_TOTAL_MILLIS, easing = LinearEasing))
        }
        page?.takeIf { current }?.onRevealed?.invoke()
    }
    return progress.asState()
}

/** The eased share of the entrance that has passed between [start] and [end] of its whole length. */
internal fun yearReviewStagger(
    progress: Float,
    start: Float,
    end: Float,
): Float {
    val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    val rest = 1f - t
    return 1f - rest * rest * rest
}

@Composable
private fun Modifier.yearReviewEntrance(
    reveal: State<Float>,
    start: Float,
    end: Float,
): Modifier {
    val rise = with(LocalDensity.current) { ENTRANCE_RISE.toPx() }
    return graphicsLayer {
        val shown = yearReviewStagger(reveal.value, start, end)
        alpha = shown
        translationY = (1f - shown) * rise
    }
}

/**
 * A page's words and details as parts that views hold whole. In a window with two columns [lead] stands under the
 * words and [aside] after it; in one column the order is words, [lead], details, [aside].
 */
@Composable
internal fun YearReviewPageLayout(
    title: String,
    hero: @Composable ColumnScope.() -> Unit,
    lead: List<YearReviewAtom> = emptyList(),
    aside: List<YearReviewAtom> = emptyList(),
    /** What is said under [hero], which moves to the next view where no view holds both. */
    sentence: (@Composable ColumnScope.() -> Unit)? = null,
    /** How the two stand in one view, where not simply one after the other. */
    together: (@Composable ColumnScope.() -> Unit)? = null,
    /** The details, made for a column [width] wide. */
    detail: @Composable (width: Dp) -> List<YearReviewAtom> = { emptyList() },
) {
    val page = LocalYearReviewPage.current
    val reveal = rememberYearReviewReveal()
    val words = yearReviewHeading(title, reveal, hero, sentence, together)
    val rest: @Composable (Dp) -> List<YearReviewAtom> = { width -> detail(width).entering(reveal) }
    val head = listOf(words) + lead.entering(reveal).wideFirst()
    val tail = aside.entering(reveal)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        when {
            page?.fold != null && page.hinge == null -> {
                YearReviewTabletopPage(page, head.take(1), maxWidth) { width ->
                    head.drop(1) + rest(width) + tail
                }
            }

            page != null && yearReviewColumnsFit(page, maxWidth, maxHeight) -> {
                YearReviewColumnsPage(page, maxWidth, maxHeight, head + tail, rest)
            }

            else -> {
                val width = minOf(maxWidth, ONE_COLUMN_MAX_WIDTH) - TandemSpacing.extraLarge * 2
                YearReviewSinglePage(page, maxHeight, head + rest(width).wideFirst() + tail)
            }
        }
    }
}

/** A page's heading as one part, or as two where no view holds it: the title with its figure, then the sentence. */
private fun yearReviewHeading(
    title: String,
    reveal: State<Float>,
    figure: @Composable ColumnScope.() -> Unit,
    sentence: (@Composable ColumnScope.() -> Unit)?,
    together: (@Composable ColumnScope.() -> Unit)?,
): YearReviewAtom {
    val pieces =
        sentence?.let {
            listOf(
                YearReviewAtom { YearReviewHero(title, reveal, figure) },
                YearReviewAtom { YearReviewHero("", reveal, it) },
            )
        }
    val whole: @Composable ColumnScope.() -> Unit =
        together ?: {
            figure()
            sentence?.invoke(this)
        }
    return YearReviewAtom(pieces = pieces.orEmpty()) { YearReviewHero(title, reveal, whole) }
}

/** The one column of a narrow window. */
@Composable
private fun YearReviewSinglePage(
    page: YearReviewPageContext?,
    height: Dp,
    atoms: List<YearReviewAtom>,
) {
    val density = LocalDensity.current
    val top = page?.topReserve ?: 0.dp
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reserve = if (page?.ownRoad == true) foot else page?.bottomReserve ?: 0.dp
    val report: (Boolean, Int) -> Unit = { crowded, px ->
        val end = with(density) { minOf(height.toPx(), (top + TandemSpacing.small).toPx() + px) }
        page?.onMeasured(crowded, end)
    }
    Box(Modifier.fillMaxSize().padding(top = top), contentAlignment = Alignment.TopCenter) {
        YearReviewViews(
            atoms,
            Modifier
                .widthIn(max = ONE_COLUMN_MAX_WIDTH)
                .fillMaxWidth()
                .padding(horizontal = TandemSpacing.extraLarge)
                .padding(top = TandemSpacing.small),
            reserve,
            foot,
            if (page?.ownRoad == false) YearReviewClosing.AFTER_VIEWS else YearReviewClosing.NEVER,
            report,
        )
    }
}

/** Rows of parts that come in after the words do. */
private fun List<YearReviewAtom>.entering(reveal: State<Float>): List<YearReviewAtom> =
    map { atom ->
        YearReviewAtom(atom.card, atom.wide, atom.pieces.entering(reveal)) {
            Box(Modifier.fillMaxWidth().yearReviewEntrance(reveal, DETAIL_START, 1f)) { atom.content() }
        }
    }

private fun List<YearReviewAtom>.wideFirst(): List<YearReviewAtom> =
    mapIndexed { index, atom -> if (index == 0) YearReviewAtom(atom.card, wide = true, atom.pieces, atom.content) else atom }

@Composable
internal fun YearReviewHero(
    title: String,
    reveal: State<Float>,
    hero: @Composable ColumnScope.() -> Unit,
) {
    val gap = (if (LocalYearReviewPage.current?.compact == true) TandemSpacing.extraSmall else TandemSpacing.medium).yearReviewDrawnIn()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        if (title.isNotBlank()) {
            Text(
                title,
                modifier = Modifier.yearReviewEntrance(reveal, 0f, TITLE_END).semantics { heading() },
                color = yearReviewScene.content,
                fontSize = TandemTypography.sectionTitle,
                fontWeight = FontWeight.SemiBold,
                lineHeight = TandemTypography.textLineHeight,
            )
        }
        Column(
            Modifier.fillMaxWidth().yearReviewEntrance(reveal, HERO_START, HERO_END),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            content = hero,
        )
    }
}

@Composable
internal fun YearReviewCaption(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = TandemTypography.cardTitle,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    Text(
        text,
        modifier = modifier,
        textAlign = textAlign,
        color = yearReviewScene.secondary,
        fontSize = size,
        lineHeight = TandemTypography.textLineHeight,
    )
}

private const val REVEAL_TOTAL_MILLIS = 600
private const val TITLE_END = 0.5f
internal const val HERO_START = 0.15f
private const val HERO_END = 0.75f
private const val DETAIL_START = 0.4f
private val ENTRANCE_RISE = 20.dp
internal val YEAR_REVIEW_COLUMNS_FROM = 600.dp
private val ONE_COLUMN_MAX_WIDTH = 560.dp
