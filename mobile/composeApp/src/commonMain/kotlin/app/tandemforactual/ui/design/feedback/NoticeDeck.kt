@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import app.tandemforactual.ui.core.NOTICE_DECK_SCALE_STEP
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFadeEnter
import app.tandemforactual.ui.design.theme.tandemFadeExit
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemReduceMotion

private class DeckCard<T>(
    val key: Any,
    var notice: T,
    shownAtOnce: Boolean,
) {
    val visibility = MutableTransitionState(shownAtOnce).apply { targetState = true }
    var depth = 0
    var layer = 0
    var height by mutableIntStateOf(0)

    val front get() = depth == 0 && visibility.targetState
}

private class DeckCards<T> {
    var cards: List<DeckCard<T>> = emptyList()

    fun sync(
        notices: List<T>,
        keyOf: (T) -> Any,
    ): List<DeckCard<T>> {
        val known = cards.associateBy { it.key }
        val live =
            notices.map { notice ->
                known[keyOf(notice)]?.also { it.notice = notice } ?: DeckCard(keyOf(notice), notice, shownAtOnce = cards.isEmpty())
            }
        live.forEachIndexed { index, card ->
            card.depth = live.lastIndex - index
            card.layer = index
        }
        val liveKeys = live.mapTo(mutableSetOf()) { it.key }
        val leaving = cards.filter { it.key !in liveKeys && (it.visibility.targetState || !it.visibility.isIdle) }
        leaving.forEach { it.visibility.targetState = false }
        cards = leaving + live
        return cards
    }
}

/**
 * Stacks [notices], oldest first, like a pack of cards: the newest sits in front at full size and the older ones peek
 * out behind it, a little smaller. Only the front card reaches screen readers; [card] learns whether it is in front.
 */
@Composable
internal fun <T> NoticeDeck(
    notices: List<T>,
    keyOf: (T) -> Any,
    modifier: Modifier = Modifier,
    card: @Composable (notice: T, front: Boolean) -> Unit,
) {
    val deck = remember { DeckCards<T>() }
    val cards = deck.sync(notices, keyOf)
    val frontHeight = cards.lastOrNull { it.front }?.height ?: 0
    val peek = with(LocalDensity.current) { TandemSpacing.small.toPx() }
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        cards.forEach { entry ->
            key(entry.key) { DeckCardView(entry, entry.depth * peek + maxOf(frontHeight - entry.height, 0), card) }
        }
    }
}

@Composable
private fun <T> DeckCardView(
    entry: DeckCard<T>,
    lift: Float,
    card: @Composable (notice: T, front: Boolean) -> Unit,
) {
    val reduceMotion = tandemReduceMotion
    val front = entry.front
    val shownLift by animateFloatAsState(lift, tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS), label = "notice-deck-lift")
    val scale by animateFloatAsState(
        1f - entry.depth * NOTICE_DECK_SCALE_STEP,
        tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS),
        label = "notice-deck-scale",
    )
    AnimatedVisibility(
        visibleState = entry.visibility,
        modifier =
            Modifier
                .zIndex(entry.layer.toFloat())
                .onSizeChanged { entry.height = it.height }
                .graphicsLayer {
                    translationY = -shownLift
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(pivotFractionX = 0.5f, pivotFractionY = 0f)
                }.then(if (front) Modifier else Modifier.clearAndSetSemantics {}),
        enter = noticeDeckEnter(reduceMotion),
        exit = tandemFadeExit(reduceMotion),
    ) { card(entry.notice, front) }
}

private fun noticeDeckEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        tandemFadeEnter(reduceMotion)
    } else {
        tandemFadeEnter(reduceMotion) + slideInVertically(tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS)) { it / 2 }
    }
