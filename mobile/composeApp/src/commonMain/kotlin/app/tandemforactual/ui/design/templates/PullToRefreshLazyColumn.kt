@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.feedback.ArcDegrees.FULL_TURN_DEGREES
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemRefreshMark
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_pull_to_refresh
import app.tandemforactual.ui.generated.resources.templates_refreshing
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import org.jetbrains.compose.resources.stringResource

private const val SPIN_MILLIS = 1_000
private const val FINISH_MILLIS = 580
private const val CANCEL_MILLIS = 230
private const val INDICATOR_RESTING_SCALE = 0.72f
private const val INDICATOR_SCALE_GROWTH = 0.28f

/** Pull distance of a page's pull-to-refresh gesture, plus the mark's spin and its return to the logo after a refresh or a short pull. */
private class PullRefreshState {
    var pullDistancePx by mutableStateOf(0f)
    var cancelledPullPx by mutableStateOf(0f)
    val cancel = Animatable(0f)
    val spin = Animatable(0f)
    val finish = Animatable(1f)
}

/** Page lazy column wrapped with a pull-to-refresh gesture and spinner. */
@Composable
internal fun PullToRefreshLazyColumn(
    verticalSpacing: Dp,
    horizontalPadding: Dp,
    modifier: Modifier,
    routeListState: LazyListState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val reduceMotion = tandemReduceMotion
    val refreshThresholdPx = with(density) { 72.dp.toPx() }
    val state = remember(routeListState) { PullRefreshState() }
    val refreshConnection = rememberPullRefreshConnection(routeListState, refreshThresholdPx, state, isRefreshing, onRefresh)
    val pullDistancePx = state.pullDistancePx
    val cancelling = state.cancelledPullPx > 0f
    val finishing = !isRefreshing && state.finish.value < 1f
    val indicatorTarget = if (isRefreshing || finishing) 44.dp else with(density) { pullDistancePx.toDp().coerceAtMost(64.dp) }
    val indicatorOffset by
        animateDpAsState(
            targetValue = indicatorTarget,
            animationSpec = tandemMotionSpec(reduceMotion, TandemMotion.REVEAL_MILLIS),
            label = "pull-to-refresh-offset",
        )
    LaunchedEffect(state, isRefreshing, reduceMotion) { animateRefreshMark(state, isRefreshing, reduceMotion) }
    LaunchedEffect(state, cancelling) {
        if (cancelling) {
            if (!reduceMotion) state.cancel.animateTo(1f, tween(CANCEL_MILLIS, easing = LinearEasing))
            state.cancelledPullPx = 0f
        } else {
            state.cancel.snapTo(0f)
        }
    }
    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = routeListState,
            modifier = Modifier.fillMaxSize().nestedScroll(refreshConnection),
            contentPadding = pageContentPadding(horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content,
        )
        val indicatorShown = isRefreshing || finishing || cancelling || pullDistancePx > 0f
        if (indicatorShown) {
            PullRefreshIndicator(isRefreshing, state, refreshThresholdPx, indicatorOffset, reduceMotion, density)
        }
    }
}

@Composable
private fun rememberPullRefreshConnection(
    routeListState: LazyListState,
    refreshThresholdPx: Float,
    state: PullRefreshState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
): NestedScrollConnection {
    val latestIsRefreshing by rememberUpdatedState(isRefreshing)
    val latestOnRefresh by rememberUpdatedState(onRefresh)
    val haptics by rememberUpdatedState(rememberTandemHaptics())
    return remember(routeListState, refreshThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val atTop = routeListState.firstVisibleItemIndex == 0 && routeListState.firstVisibleItemScrollOffset == 0
                if (available.y <= 0f || !atTop || latestIsRefreshing) return Offset.Zero
                val remainingPull = (refreshThresholdPx * 1.5f - state.pullDistancePx).coerceAtLeast(0f)
                val acceptedPull = available.y.coerceAtMost(remainingPull)
                if (state.pullDistancePx < refreshThresholdPx && state.pullDistancePx + acceptedPull >= refreshThresholdPx) {
                    haptics.perform(HapticEvent.THRESHOLD)
                }
                state.pullDistancePx += acceptedPull
                if (acceptedPull > 0f) state.cancelledPullPx = 0f
                return Offset(x = 0f, y = acceptedPull)
            }

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y >= 0f || state.pullDistancePx <= 0f) return Offset.Zero
                val consumedPull = (-available.y).coerceAtMost(state.pullDistancePx)
                state.pullDistancePx -= consumedPull
                return Offset(x = 0f, y = -consumedPull)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                releasePull()
                return Velocity.Zero
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity {
                releasePull()
                return Velocity.Zero
            }

            private fun releasePull() {
                val pulledPx = state.pullDistancePx
                state.pullDistancePx = 0f
                when {
                    pulledPx >= refreshThresholdPx && !latestIsRefreshing -> latestOnRefresh()
                    pulledPx > 0f -> state.cancelledPullPx = pulledPx
                }
            }
        }
    }
}

private suspend fun animateRefreshMark(
    state: PullRefreshState,
    isRefreshing: Boolean,
    reduceMotion: Boolean,
) {
    if (isRefreshing) {
        state.finish.snapTo(0f)
        while (!reduceMotion) state.spin.animateTo(state.spin.value + FULL_TURN_DEGREES, tween(SPIN_MILLIS, easing = LinearEasing))
    } else if (state.finish.value < 1f) {
        val turn = ceil(state.spin.value / FULL_TURN_DEGREES) * FULL_TURN_DEGREES
        val remainingMillis = ((turn - state.spin.value) / FULL_TURN_DEGREES * SPIN_MILLIS).toInt()
        state.spin.animateTo(turn, tween(remainingMillis, easing = LinearEasing))
        state.spin.snapTo(0f)
        state.finish.animateTo(1f, tandemMotionSpec(reduceMotion, FINISH_MILLIS))
    }
}

private fun sweepEase(progress: Float): Float = (1f - cos(PI.toFloat() * progress.coerceIn(0f, 1f))) / 2f

/** Refresh badge whose Tandem mark bends into a double sweep as the page is pulled, spins while refreshing, then settles back. */
@Composable
private fun BoxScope.PullRefreshIndicator(
    isRefreshing: Boolean,
    state: PullRefreshState,
    refreshThresholdPx: Float,
    indicatorOffset: Dp,
    reduceMotion: Boolean,
    density: Density,
) {
    val finish = if (isRefreshing) 0f else state.finish.value
    val cancelling = state.cancelledPullPx > 0f && state.pullDistancePx == 0f
    val shownPullPx = if (cancelling) state.cancelledPullPx else state.pullDistancePx
    val pullProgress = (shownPullPx / refreshThresholdPx).coerceIn(0f, 1f)
    val cancelFade = if (cancelling) state.cancel.value else 0f
    val fade = ((finish - 0.65f) / 0.35f).coerceIn(0f, 1f)
    val morph =
        when {
            reduceMotion -> 0f
            isRefreshing -> 1f
            finish < 1f -> maxOf(1f - sweepEase(finish / 0.65f), sweepEase(pullProgress))
            else -> sweepEase(pullProgress) * (1f - cancelFade)
        }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .offset(y = (indicatorOffset - 20.dp).coerceAtLeast(0.dp))
            .size(40.dp)
            .graphicsLayer {
                val pullVisibility = (shownPullPx / with(density) { 20.dp.toPx() }).coerceIn(0.2f, 1f) * (1f - cancelFade)
                val visibleProgress = if (isRefreshing || finish < 1f) 1f - fade else pullVisibility
                alpha = visibleProgress
                scaleX = INDICATOR_RESTING_SCALE + INDICATOR_SCALE_GROWTH * visibleProgress
                scaleY = INDICATOR_RESTING_SCALE + INDICATOR_SCALE_GROWTH * visibleProgress
                translationY = -fade * with(density) { 44.dp.toPx() }
            }.clip(CircleShape)
            .background(tandemPalette.raised)
            .border(1.dp, tandemPalette.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        TandemRefreshMark(
            morph = morph,
            rotation = state.spin.value,
            color = tandemPalette.accent,
            contentDescription =
                stringResource(
                    if (isRefreshing) Res.string.templates_refreshing else Res.string.templates_pull_to_refresh,
                ),
            modifier = Modifier.size(24.dp),
        )
    }
}
