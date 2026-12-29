@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.sheets.focusReturnPoint
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion

@Composable
internal fun BottomNavigation(
    selected: AppRoute?,
    selectTab: (AppRoute) -> Unit,
    visible: Boolean = true,
) {
    val palette = tandemPalette
    val items =
        navigationTabs()
    val gap = TandemSpacing.xxSmall
    val tabShape = RoundedCornerShape(TandemShapes.capsule - TandemSpacing.extraSmall)
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (visible) 1f else 0f }
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small)
                .reservesNoticeSpace(enabled = visible)
                .clip(RoundedCornerShape(TandemShapes.capsule))
                .background(palette.raised)
                .border(1.dp, palette.border, RoundedCornerShape(TandemShapes.capsule))
                .padding(TandemSpacing.extraSmall),
    ) {
        val availableWidth = maxWidth
        val tabWidth = (availableWidth - gap * (items.size - 1)) / items.size
        val labelStyle = LocalTextStyle.current.merge(TextStyle(fontSize = navigationLabelSize(), fontWeight = FontWeight.SemiBold))
        val labelWidth = widestLabel(items.map { it.second }, labelStyle)
        val singleRow = tabWidth >= MIN_TOUCH_TARGET && labelWidth <= tabWidth
        // Reflow the destinations so long translations and scaled labels stay visible.
        val maxColumns = ((availableWidth + gap) / (MIN_TOUCH_TARGET + gap)).toInt().coerceAtLeast(1)
        val threeFit = labelWidth <= (availableWidth - gap * (WIDE_COLUMNS - 1)) / WIDE_COLUMNS
        val columns =
            if (singleRow) {
                items.size
            } else if (!threeFit && LocalDensity.current.fontScale >= LARGE_LABEL_FONT_SCALE) {
                2.coerceAtMost(maxColumns)
            } else {
                maxColumns.coerceAtMost(WIDE_COLUMNS)
            }
        // Two columns take three rows, so a label that fits beside its glyph goes there to keep the bar short.
        val beside = columns == 2 && labelWidth + TandemIconSize.large + TandemSpacing.small <= (availableWidth - gap) / 2
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(columns).forEach { row ->
                BottomNavigationRow(row, selected, selectTab, visible, tabShape, availableWidth, gap, beside)
            }
        }
    }
}

private const val LARGE_LABEL_FONT_SCALE = 1.5f

/** Tab labels grow with the text size only this far, so the bar stays one row; the glyphs above them keep their size. */
private const val NAVIGATION_LABEL_MAX_FONT_SCALE = 1.1f

@Composable
private fun navigationLabelSize(): TextUnit {
    val fontScale = LocalDensity.current.fontScale
    return TandemTypography.label * (NAVIGATION_LABEL_MAX_FONT_SCALE / fontScale).coerceAtMost(1f)
}

private const val WIDE_COLUMNS = 3

@Composable
private fun BottomNavigationRow(
    items: List<Pair<AppRoute, String>>,
    selected: AppRoute?,
    selectTab: (AppRoute) -> Unit,
    visible: Boolean,
    tabShape: RoundedCornerShape,
    width: Dp,
    gap: Dp,
    beside: Boolean,
) {
    val palette = tandemPalette
    val tabWidth = (width - gap * (items.size - 1)) / items.size
    val selectedIndex = items.indexOfFirst { it.first == selected }
    val indicatorOffset by
        animateDpAsState(
            targetValue = (tabWidth + gap) * selectedIndex.coerceAtLeast(0),
            animationSpec =
                if (tandemReduceMotion) {
                    tandemMotionSpec(true, TandemMotion.CONTROL_MILLIS)
                } else {
                    spring(dampingRatio = 0.82f, stiffness = 520f)
                },
            label = "tab-indicator-offset",
        )
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize()) {
            if (selectedIndex >= 0) {
                Box(
                    Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(tabShape)
                        .background(palette.accentSurface),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (route, label) ->
                BottomNavigationTab(route, label, route == selected, visible, tabShape, beside, selectTab)
            }
        }
    }
}

/** How wide the longest label is on one line at the current font scale. */
@Composable
private fun widestLabel(
    labels: List<String>,
    style: TextStyle,
): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, style, density) {
        with(density) { labels.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() }
    }
}

/** One tab in the bottom bar: its glyph and label, stacked or [beside] each other, tinted and scaled when selected. */
@Composable
private fun RowScope.BottomNavigationTab(
    route: AppRoute,
    label: String,
    active: Boolean,
    visible: Boolean,
    tabShape: RoundedCornerShape,
    beside: Boolean,
    selectTab: (AppRoute) -> Unit,
) {
    val palette = tandemPalette
    val haptics = rememberTandemHaptics()
    val tabColor by
        animateColorAsState(
            targetValue = if (active) palette.accent else palette.muted,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
            label = "tab-color-${route.name.lowercase()}",
        )
    val iconScale by
        animateFloatAsState(
            targetValue = if (active) 1.08f else 1f,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
            label = "tab-icon-scale-${route.name.lowercase()}",
        )
    val tab =
        Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 52.dp)
            .clip(tabShape)
            .pointerHighlight(tandemPalette.text, tabShape, tandemReduceMotion, visible)
            .focusReturnPoint()
            .selectable(
                selected = active,
                enabled = visible,
                role = Role.Tab,
                onClick = {
                    haptics.perform(HapticEvent.SELECTION)
                    selectTab(route)
                },
            ).semantics(mergeDescendants = true) {
                if (visible) {
                    contentDescription = label
                    this.selected = active
                }
            }.then(if (visible) Modifier else Modifier.clearAndSetSemantics {})
            .padding(vertical = TandemSpacing.small)
    if (beside) {
        Row(
            tab,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavigationGlyph(route, tabColor, iconScale)
            BottomNavigationLabel(label, active, Modifier) { tabColor }
        }
    } else {
        Column(
            tab,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall, Alignment.CenterVertically),
        ) {
            NavigationGlyph(route, tabColor, iconScale)
            BottomNavigationLabel(label, active, Modifier.fillMaxWidth()) { tabColor }
        }
    }
}

@Composable
private fun BottomNavigationLabel(
    label: String,
    active: Boolean,
    modifier: Modifier,
    color: ColorProducer,
) {
    BasicText(
        label,
        modifier = modifier,
        style =
            LocalTextStyle.current.merge(
                TextStyle(
                    fontSize = navigationLabelSize(),
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                ),
            ),
        color = color,
    )
}
