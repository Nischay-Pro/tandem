@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** A scrolling row of single-choice filters, like Coinbase's All · Tradable · Gainers pills. */
@Composable
internal fun <T> FilterPills(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scroll = rememberScrollState()
    val offsets = remember { mutableStateMapOf<Int, Int>() }
    val index = options.indexOfFirst { it.first == selected }
    val density = LocalDensity.current
    LaunchedEffect(index, offsets[index]) {
        val x = offsets[index] ?: return@LaunchedEffect
        scroll.animateScrollTo((x - with(density) { TandemSpacing.large.roundToPx() }).coerceAtLeast(0))
    }
    Row(
        modifier.wheelScrollsHorizontally(scroll, tandemReduceMotion).horizontalScroll(scroll).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, (value, label) ->
            Box(Modifier.onGloballyPositioned { offsets[i] = it.positionInParent().x.toInt() }) {
                FilterPill(label, value == selected) { onSelect(value) }
            }
        }
    }
}

/** The same choices as [FilterPills], in rows of up to [columns]; fewer when a word would not fit, so every option shows whole. */
@Composable
internal fun <T> PillGrid(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = TandemTypography.compactBody, fontWeight = FontWeight.SemiBold)
    val longestWord =
        options.maxOfOrNull { (_, label) -> label.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width } } ?: 0
    val cell = maxOf(PILL_GRID_MIN_CELL, with(LocalDensity.current) { longestWord.toDp() } + TandemSpacing.extraSmall * 2)
    BoxWithConstraints(modifier) {
        val gap = TandemSpacing.small
        val fit = ((maxWidth + gap) / (cell + gap)).toInt().coerceAtLeast(1)
        val shown = columns.coerceAtMost(fit)
        Column {
            options.chunked(shown).forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { (value, label) ->
                        FilterPill(label, value == selected, Modifier.weight(1f), compact = true) { onSelect(value) }
                    }
                    repeat(shown - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val PILL_GRID_MIN_CELL = 52.dp

/** Pills where several can be on at once, wrapping onto more rows so every choice and its state stays in view. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ToggleFilterPills(
    options: List<Pair<T, String>>,
    selected: Set<T>,
    onToggle: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        options.forEach { (value, label) -> FilterPill(label, value in selected, multiple = true) { onToggle(value) } }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    multiple: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val background by animateColorAsState(
        if (selected) palette.accentSurface else palette.raised,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "filter-pill",
    )
    val content by animateColorAsState(
        if (selected) palette.accent else palette.muted,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "filter-pill-text",
    )
    val interactions = remember { MutableInteractionSource() }
    val haptics = rememberTandemHaptics()
    val choose = {
        haptics.perform(HapticEvent.SELECTION)
        onClick()
    }
    Box(
        modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .then(
                if (multiple) {
                    Modifier.toggleable(selected, interactions, null, role = Role.Checkbox) { choose() }
                } else {
                    Modifier.selectable(selected, interactions, null, role = Role.RadioButton, onClick = choose)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            (if (compact) Modifier.fillMaxWidth() else Modifier)
                .clip(RoundedCornerShape(TandemShapes.control))
                .background(background)
                .pointerHighlight(palette.text, RoundedCornerShape(TandemShapes.control), tandemReduceMotion)
                .indication(interactions, LocalIndication.current)
                .heightIn(min = 40.dp)
                .padding(horizontal = if (compact) TandemSpacing.extraSmall else TandemSpacing.large, vertical = 10.dp)
                .wrapContentHeight(),
            color = content,
            textAlign = TextAlign.Center,
            fontSize = TandemTypography.compactBody,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
