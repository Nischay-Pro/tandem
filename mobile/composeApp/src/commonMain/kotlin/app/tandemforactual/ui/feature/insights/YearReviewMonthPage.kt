@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.withTabularFigures
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_row
import org.jetbrains.compose.resources.stringResource

/**
 * The range stands on the bottom of the window across its whole width, as tall as the room allows. In a wide window, or
 * one split by a hinge, the words stand in the sky on its leading side and the range rises beside them; on a window
 * folded like a laptop the words stay above the fold and the range below it. A window too low for the words and the
 * range under them holds one and then the other, in views of their own.
 */
@Composable
internal fun YearReviewFullChart(
    state: AppState,
    months: List<YearReviewMonth>,
    selected: Int,
    title: String,
    figure: @Composable ColumnScope.() -> Unit,
    sentence: @Composable ColumnScope.() -> Unit,
    tallest: @Composable ColumnScope.() -> Unit,
    onSelected: (Int) -> Unit,
) {
    val page = LocalYearReviewPage.current ?: return
    val reveal = rememberYearReviewReveal()
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hero: @Composable ColumnScope.() -> Unit = {
        figure()
        sentence()
    }
    val least = yearReviewLeastMonthChart()
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = page.topReserve)) {
        val beside = yearReviewRangeBeside(page, maxWidth, maxHeight)
        val wordsWidth = page.hinge?.first?.dp ?: (maxWidth * WORDS_SHARE)
        var heroPx by remember { mutableIntStateOf(0) }
        YearReviewUnplaced(if (beside) Modifier.width(wordsWidth) else Modifier, { heroPx = it }) {
            YearReviewRideWords { YearReviewHero(title, reveal, tallest) }
        }
        val wordsHeight = with(LocalDensity.current) { heroPx.toDp() }
        val inViews = !beside && page.fold == null && wordsHeight > maxHeight - foot - least
        // The sky is free from under the figure, so clouds drift there behind the mountain; views have it plain.
        val top = with(LocalDensity.current) { page.topReserve.toPx() }
        val bottom = if (inViews) top + constraints.maxHeight else top + heroPx
        LaunchedEffect(inViews, bottom) { if (heroPx > 0) page.onMeasured(inViews, bottom) }
        val words: @Composable (Modifier) -> Unit = { modifier ->
            // It scrolls only where the words alone are taller than the window.
            Box(modifier.verticalScroll(rememberScrollState())) {
                YearReviewRideWords { YearReviewHero(title, reveal, hero) }
            }
        }
        if (beside) {
            val clear = page.hinge?.let { (it.first + it.second).dp } ?: wordsWidth
            YearReviewMonthChart(state, months, selected, Modifier.fillMaxSize(), foot, clear, heroPx, onSelected)
            words(Modifier.width(wordsWidth).height(maxHeight - foot))
        } else if (inViews) {
            val view = yearReviewViewHeight(maxHeight - foot)
            val heading = yearReviewRideHeading(title, reveal, figure, sentence, view.takeIf { wordsHeight > view })
            YearReviewRideViews(state, months, selected, heading, view, foot, onSelected)
        } else {
            YearReviewRideStacked(page, words) { modifier ->
                YearReviewMonthChart(state, months, selected, modifier, foot, onSelected = onSelected)
            }
        }
    }
}

/** Whether the words stand beside the range rather than over it. */
private fun yearReviewRangeBeside(
    page: YearReviewPageContext,
    width: Dp,
    height: Dp,
): Boolean {
    val wide = width > height && width >= YEAR_REVIEW_COLUMNS_FROM
    return page.hinge != null || (page.fold == null && wide)
}

/** The words first, in views of their own, then the range at a view's full height. */
@Composable
private fun YearReviewRideViews(
    state: AppState,
    months: List<YearReviewMonth>,
    selected: Int,
    heading: List<YearReviewAtom>,
    view: Dp,
    foot: Dp,
    onSelected: (Int) -> Unit,
) {
    val least = yearReviewLeastMonthChart()
    val chart =
        YearReviewAtom {
            YearReviewChosenMonth(state, months[selected], view, least) { modifier ->
                YearReviewMonthChart(state, months, selected, modifier, 0.dp, onSelected = onSelected)
            }
        }
    YearReviewViews(heading + chart, Modifier.fillMaxSize(), foot, foot, YearReviewClosing.NEVER)
}

/** Measures [content] without ever placing it, so that it is neither drawn nor read out. */
@Composable
private fun YearReviewUnplaced(
    modifier: Modifier,
    onHeight: (Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val measured =
        Modifier.clearAndSetSemantics {}.layout { measurable, constraints ->
            onHeight(measurable.measure(Constraints(maxWidth = constraints.maxWidth)).height)
            layout(0, 0) {}
        }
    Box(modifier.then(measured)) { content() }
}

/**
 * The words ahead of the range: together, or in two parts of at least a view each where no view holds them, [parted]
 * being that height. Either way their number stays whichever month is chosen.
 */
private fun yearReviewRideHeading(
    title: String,
    reveal: State<Float>,
    figure: @Composable ColumnScope.() -> Unit,
    sentence: @Composable ColumnScope.() -> Unit,
    parted: Dp?,
): List<YearReviewAtom> {
    if (parted == null) {
        val whole: @Composable ColumnScope.() -> Unit = {
            figure()
            sentence()
        }
        return listOf(YearReviewAtom { YearReviewRideWords { YearReviewHero(title, reveal, whole) } })
    }
    return listOf(title to figure, "" to sentence).map { (heading, content) ->
        YearReviewAtom {
            YearReviewRideWords(Modifier.heightIn(min = parted)) { YearReviewHero(heading, reveal, content) }
        }
    }
}

/** The range in a view of its own, the chosen month and its amount named above it where both have room. */
@Composable
private fun YearReviewChosenMonth(
    state: AppState,
    month: YearReviewMonth,
    view: Dp,
    least: Dp,
    chart: @Composable (Modifier) -> Unit,
) {
    val name = formatShortMonthName(month.month)
    val shown =
        stringResource(Res.string.insights_year_review_row, name, state.maskedCurrency(month.spendingMinor))
    val spoken =
        stringResource(Res.string.insights_year_review_row, name, yearReviewSpokenAmount(state, month.spendingMinor))
    val style =
        LocalTextStyle.current.merge(
            TextStyle(fontSize = TandemTypography.cardTitle, lineHeight = TandemTypography.textLineHeight),
        )
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().height(view)) {
        val width = Constraints(maxWidth = constraints.maxWidth)
        val line =
            with(LocalDensity.current) {
                measurer
                    .measure(shown, style.withTabularFigures(), constraints = width)
                    .size.height
                    .toDp()
            }
        val named = maxHeight - line >= least
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (named) {
                Text(
                    shown,
                    Modifier.semantics { contentDescription = spoken },
                    color = yearReviewScene.content,
                    style = style.withTabularFigures(),
                    textAlign = TextAlign.Center,
                )
            }
            chart(Modifier.weight(1f))
        }
    }
}

/** The words over the range, or each on its own side of a fold. */
@Composable
private fun YearReviewRideStacked(
    page: YearReviewPageContext,
    words: @Composable (Modifier) -> Unit,
    chart: @Composable (Modifier) -> Unit,
) {
    val fold = page.fold
    val above = fold?.let { Modifier.height(yearReviewAboveFold(it, page.topReserve)) } ?: Modifier
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        words(Modifier.fillMaxWidth().then(above))
        if (fold != null) Spacer(Modifier.height(fold.second.dp))
        chart(Modifier.weight(1f))
    }
}

/** The month chart's words in their column. */
@Composable
private fun YearReviewRideWords(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .widthIn(max = RIDE_MAX_WIDTH)
            .fillMaxWidth()
            .padding(horizontal = TandemSpacing.extraLarge, vertical = TandemSpacing.small),
    ) {
        content()
    }
}

private val RIDE_MAX_WIDTH = 560.dp
private const val WORDS_SHARE = 0.4f
