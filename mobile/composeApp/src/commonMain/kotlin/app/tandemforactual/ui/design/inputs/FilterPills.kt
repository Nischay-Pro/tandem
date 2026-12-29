@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.FLAG_TEST_TAG
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.tabularTextStyle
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
    amountLabels: Boolean = false,
) {
    val scroll = rememberScrollState()
    val bounds = remember { mutableStateMapOf<Int, IntRange>() }
    val index = options.indexOfFirst { it.first == selected }
    val marginPx = with(LocalDensity.current) { TandemSpacing.large.roundToPx() }
    LaunchedEffect(index, bounds[index], scroll.viewportSize) {
        val pill = bounds[index] ?: return@LaunchedEffect
        val target = pillScrollTarget(pill, scroll.value, scroll.viewportSize, marginPx)
        if (target != scroll.value) scroll.animateScrollTo(target.coerceIn(0, scroll.maxValue))
    }
    Row(
        modifier.wheelScrollsHorizontally(scroll, tandemReduceMotion).horizontalScroll(scroll).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, (value, label) ->
            Box(
                Modifier.onGloballyPositioned {
                    val x = it.positionInParent().x.toInt()
                    bounds[i] = x until x + it.size.width
                },
            ) {
                FilterPill(label, value == selected, amount = amountLabels) { onSelect(value) }
            }
        }
    }
}

/**
 * Where the pill row should scroll so the [pill] is in view: unchanged while it already shows whole, otherwise just far
 * enough to bring it in with [marginPx] beside it. Jumping the selected pill to the start would cut off the ones before it.
 */
internal fun pillScrollTarget(
    pill: IntRange,
    scrolled: Int,
    viewport: Int,
    marginPx: Int,
): Int =
    when {
        viewport <= 0 -> scrolled
        pill.first < scrolled -> pill.first - marginPx
        pill.last + 1 > scrolled + viewport -> pill.last + 1 - viewport + marginPx
        else -> scrolled
    }

/**
 * The same choices as [FilterPills], in rows of up to [columns]; fewer when a word would not fit, so every option shows whole.
 * [flag] gives an option's country code to lead it with that flag.
 */
@Composable
internal fun <T> PillGrid(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    columns: Int,
    modifier: Modifier = Modifier,
    flag: (T) -> String? = { null },
) {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = TandemTypography.compactBody, fontWeight = FontWeight.SemiBold))
    val flags = options.map { flagEmoji(flag(it.first).orEmpty()) }.filter { it.isNotEmpty() }
    val flagWidth = flags.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0
    val longestWord =
        options.maxOfOrNull { (_, label) -> label.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width } } ?: 0
    val flagRoom = if (flags.isNotEmpty()) TandemSpacing.extraSmall else 0.dp
    val wordWidth = with(LocalDensity.current) { (longestWord + flagWidth).toDp() }
    val cell = maxOf(PILL_GRID_MIN_CELL, wordWidth + TandemSpacing.extraSmall * 2 + flagRoom + PILL_GRID_ROUNDING)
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
                        FilterPill(label, value == selected, Modifier.weight(1f), compact = true, flag = flag(value)) { onSelect(value) }
                    }
                    repeat(shown - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val PILL_GRID_MIN_CELL = 52.dp

/** Room for the widths a row of pills rounds to whole pixels. */
private val PILL_GRID_ROUNDING = 1.dp
private val SELECTED_OUTLINE_WIDTH = 1.5.dp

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

/** The single choice of [FilterPills], wrapping onto more rows so every choice shows whole inside a card or sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> WrappingFilterPills(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    amountLabels: Boolean = false,
    centered: Boolean = false,
) {
    FlowRow(
        modifier,
        horizontalArrangement =
            if (centered) {
                Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally)
            } else {
                Arrangement.spacedBy(TandemSpacing.small)
            },
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        options.forEach { (value, label) -> FilterPill(label, value == selected, amount = amountLabels) { onSelect(value) } }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    multiple: Boolean = false,
    flag: String? = null,
    amount: Boolean = false,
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
        val shape = RoundedCornerShape(TandemShapes.control)
        val decoration =
            (if (compact) Modifier.fillMaxWidth() else Modifier)
                .clip(shape)
                .background(background)
                .then(if (selected) Modifier.border(SELECTED_OUTLINE_WIDTH, palette.accent, shape) else Modifier)
                .pointerHighlight(palette.text, shape, tandemReduceMotion)
                .indication(interactions, LocalIndication.current)
                .heightIn(min = 40.dp)
                .padding(horizontal = if (compact) TandemSpacing.extraSmall else TandemSpacing.large, vertical = 10.dp)
        FilterPillLabel(label, flagEmoji(flag.orEmpty()), decoration, content, selected, amount)
    }
}

@Composable
private fun FilterPillLabel(
    label: String,
    emoji: String,
    decoration: Modifier,
    content: Color,
    selected: Boolean,
    amount: Boolean,
) {
    val weight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    if (emoji.isEmpty()) {
        val style = if (amount) tabularTextStyle else LocalTextStyle.current
        Box(decoration.wrapContentHeight(), contentAlignment = Alignment.Center) {
            Text(
                label,
                Modifier.alpha(0f).clearAndSetSemantics {},
                textAlign = TextAlign.Center,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
                style = style,
            )
            Text(
                label,
                color = content,
                textAlign = TextAlign.Center,
                fontSize = TandemTypography.compactBody,
                fontWeight = weight,
                style = style,
            )
        }
    } else {
        Row(
            decoration,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(emoji, Modifier.clearAndSetSemantics { testTag = FLAG_TEST_TAG }, fontSize = TandemTypography.compactBody)
            Text(
                label,
                Modifier.weight(1f, fill = false),
                color = content,
                textAlign = TextAlign.Center,
                fontSize = TandemTypography.compactBody,
                fontWeight = weight,
            )
        }
    }
}
