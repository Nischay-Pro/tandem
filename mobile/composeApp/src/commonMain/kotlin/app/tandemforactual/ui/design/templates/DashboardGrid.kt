@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentWithReceiverOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.design.rows.ProvideRowJumpScroll
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private typealias PlacementOffsets = MutableMap<Any, Animatable<IntOffset, AnimationVector2D>>

private data class DashboardPlacementPlan(
    val targets: Map<Any, IntOffset>,
    val jumpPx: Int,
)

/**
 * Holds animated card offsets and receives target layout snapshots from placement without launching animations
 * during the layout pass.
 */
private class DashboardPlacementState {
    private val offsets: PlacementOffsets = mutableMapOf()
    private val jobs: MutableMap<Any, Job> = mutableMapOf()
    private val pendingTargets: MutableMap<Any, IntOffset> = mutableMapOf()
    var latestPlan by mutableStateOf<DashboardPlacementPlan?>(null)
        private set
    private var lastRecordedPlan: DashboardPlacementPlan? = null

    fun recordPlan(plan: DashboardPlacementPlan) {
        if (plan === lastRecordedPlan || plan == lastRecordedPlan) return
        lastRecordedPlan = plan
        latestPlan = plan
    }

    /** Follows small moves such as a resize immediately and lets column jumps glide from the current offset. */
    fun placedOffset(
        key: Any,
        target: IntOffset,
        jumpPx: Int,
        reduceMotion: Boolean,
    ): IntOffset {
        if (reduceMotion) return target
        val offset = offsets[key] ?: return target
        if (offset.targetValue == target) return offset.value
        val distance = offset.targetValue - target
        val animate = offset.isRunning || jobs[key]?.isActive == true || maxOf(abs(distance.x), abs(distance.y)) > jumpPx
        return if (animate) offset.value else target
    }

    suspend fun applyPlan(
        plan: DashboardPlacementPlan,
        reduceMotion: Boolean,
        scope: CoroutineScope,
    ) {
        dropStaleOffsets(plan.targets.keys)
        if (reduceMotion) {
            snapToPlan(plan, scope)
        } else {
            glideToPlan(plan, scope)
        }
    }

    private fun dropStaleOffsets(activeKeys: Set<Any>) {
        offsets.keys.filter { it !in activeKeys }.forEach { staleKey ->
            jobs.remove(staleKey)?.cancel()
            pendingTargets.remove(staleKey)
            offsets.remove(staleKey)
        }
    }

    private fun snapToPlan(
        plan: DashboardPlacementPlan,
        scope: CoroutineScope,
    ) {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        plan.targets.forEach { (key, target) ->
            pendingTargets[key] = target
            val offset = offsets[key]
            if (offset == null) {
                offsets[key] = Animatable(target, IntOffset.VectorConverter)
            } else if (offset.isRunning || offset.targetValue != target || offset.value != target) {
                jobs[key] = scope.launch { offset.snapTo(target) }
            }
        }
    }

    private suspend fun glideToPlan(
        plan: DashboardPlacementPlan,
        scope: CoroutineScope,
    ) {
        plan.targets.forEach { (key, target) ->
            val offset =
                offsets.getOrPut(key) {
                    pendingTargets[key] = target
                    Animatable(target, IntOffset.VectorConverter)
                }
            val alreadyTargeting = jobs[key]?.isActive == true && pendingTargets[key] == target
            val alreadySettled = jobs[key]?.isActive != true && offset.value == target && offset.targetValue == target
            if (alreadyTargeting || alreadySettled) return@forEach
            val previousTarget = pendingTargets[key] ?: offset.targetValue
            val distance = previousTarget - target
            val animate = offset.isRunning || jobs[key]?.isActive == true || maxOf(abs(distance.x), abs(distance.y)) > plan.jumpPx
            jobs.remove(key)?.cancel()
            pendingTargets[key] = target
            if (animate) {
                jobs[key] =
                    scope.launch {
                        offset.animateTo(
                            target,
                            spring(
                                stiffness = Spring.StiffnessMediumLow,
                                visibilityThreshold = IntOffset.VisibilityThreshold,
                            ),
                        )
                    }
            } else {
                offset.snapTo(target)
            }
        }
    }
}

/**
 * Cards in balanced columns, with cards that would sit beside empty lanes sharing the row's width. TalkBack reads
 * them in list order whatever column they land in, and cards that change column on a resize glide there instead
 * of jumping.
 */
@Composable
internal fun DashboardGrid(
    columns: Int,
    cards: List<DashboardCard>,
    gap: Dp,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = tandemReduceMotion
    val placementState = remember { DashboardPlacementState() }
    LaunchedEffect(placementState, reduceMotion) {
        snapshotFlow { placementState.latestPlan }.collect { plan ->
            if (plan != null) placementState.applyPlan(plan, reduceMotion, this)
        }
    }
    Layout(
        content = {
            cards.forEachIndexed { index, card ->
                key(card.key) {
                    Box(Modifier.semantics { traversalIndex = index.toFloat() }) { card.content() }
                }
            }
        },
        modifier = modifier.fillMaxWidth().semantics { isTraversalGroup = true },
    ) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val placeables = ArrayList<Placeable>(measurables.size)
        val slots =
            dashboardSlots(cards.map { it.fullWidth }, columns, gapPx) { index, lanes ->
                val placeable = measurables[index].measure(Constraints.fixedWidth(dashboardLaneWidth(width, lanes, gapPx)))
                placeables += placeable
                placeable.height
            }
        val heights = placeables.map { it.height }
        val targets =
            List(cards.size) { index ->
                val slot = slots[index]
                IntOffset(slot.lane * (dashboardLaneWidth(width, slot.lanes, gapPx) + gapPx), slot.top)
            }
        val plan =
            DashboardPlacementPlan(
                buildMap(cards.size) {
                    cards.forEachIndexed { index, card -> put(card.key, targets[index]) }
                },
                gapPx * 2,
            )
        layout(width, dashboardHeight(slots, heights).coerceIn(constraints.minHeight, constraints.maxHeight)) {
            placementState.recordPlan(plan)
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(
                    placementState.placedOffset(cards[index].key, targets[index], plan.jumpPx, reduceMotion),
                )
            }
        }
    }
}

/** One lazy item per card in a single column, or one grid item once there is room for more columns. */
internal fun LazyListScope.dashboardItems(
    key: String,
    columns: Int,
    gap: Dp,
    cards: List<DashboardCard>,
) {
    if (columns > 1) {
        item(key = key) { DashboardGrid(columns, cards, gap) }
        return
    }
    cards.forEach { card ->
        item(key = card.key) { Box(tandemListItemModifier(tandemReduceMotion)) { card.content() } }
    }
}

/** A scrolling page of cards: one readable column on phones, balanced columns on wide windows. */
@Composable
internal fun PageGrid(
    cards: List<DashboardCard>,
    verticalSpacing: Dp = TandemSpacing.large,
    horizontalPadding: Dp = TandemSpacing.screen,
) {
    val scrollState = LocalRouteScrollState.current ?: rememberScrollState()
    val widthClass = currentWindowSizeInfo().widthClass
    ProvideRowJumpScroll(scrollState) { viewport ->
        BoxWithConstraints(Modifier.fillMaxSize().passesUnderBottomBar().then(viewport)) {
            val columns = dashboardColumnCount(widthClass, maxWidth - horizontalPadding * 2, verticalSpacing)
            DashboardGrid(
                columns,
                cards,
                verticalSpacing,
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(pageContentPadding(dashboardPadding(maxWidth, horizontalPadding, columns))),
            )
        }
    }
}

/**
 * A scrolling page with its main content first and supporting content after it, side by side on wide windows.
 * Each side keeps its state when the window crosses between one and two columns.
 */
@Composable
internal fun PageColumns(
    verticalSpacing: Dp = TandemSpacing.large,
    horizontalPadding: Dp = TandemSpacing.screen,
    primary: @Composable ColumnScope.() -> Unit,
    secondary: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = LocalRouteScrollState.current ?: rememberScrollState()
    val widthClass = currentWindowSizeInfo().widthClass
    val currentPrimary by rememberUpdatedState(primary)
    val currentSecondary by rememberUpdatedState(secondary)
    val primaryContent = remember { movableContentWithReceiverOf<ColumnScope> { currentPrimary() } }
    val secondaryContent = remember { movableContentWithReceiverOf<ColumnScope> { currentSecondary() } }
    ProvideRowJumpScroll(scrollState) { viewport ->
        BoxWithConstraints(Modifier.fillMaxSize().passesUnderBottomBar().then(viewport)) {
            val columns = dashboardColumnCount(widthClass, maxWidth - horizontalPadding * 2, verticalSpacing).coerceAtMost(2)
            val pageModifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(pageContentPadding(dashboardPadding(maxWidth, horizontalPadding, columns)))
            val spacing = Arrangement.spacedBy(verticalSpacing)
            if (columns == 1) {
                Column(pageModifier, verticalArrangement = spacing) {
                    primaryContent()
                    secondaryContent()
                }
            } else {
                Row(pageModifier, horizontalArrangement = spacing, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).semantics { isTraversalGroup = true }, verticalArrangement = spacing) { primaryContent() }
                    Column(Modifier.weight(1f).semantics { isTraversalGroup = true }, verticalArrangement = spacing) { secondaryContent() }
                }
            }
        }
    }
}
