@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo

/** Windows shorter than this have no room for a form and a keypad under it. */
internal val SHORT_FORM_MAX_HEIGHT = 560.dp

/** The width of a keypad beside a form. */
internal val KEYPAD_SIDE_WIDTH = 336.dp

/** Five 48 dp keys, 8 dp beside them, the card's 8 dp and the 8 dp end margin: the narrowest column that keeps every key 48 dp wide. */
private val SIDE_KEYPAD_MIN_WIDTH = 280.dp
private val SIDE_FORM_MIN_WIDTH = 250.dp

/** The margin and padding of a keypad card in [width]: 16 dp, 8 dp below 336 dp and 4 dp below 300 dp, so every key stays 48 dp wide. */
internal fun keypadMargin(width: Dp): Dp =
    when {
        width < NARROWEST_CARD_WIDTH -> TandemSpacing.extraSmall
        width < KEYPAD_SIDE_WIDTH -> TandemSpacing.small
        else -> TandemSpacing.large
    }

private val NARROWEST_CARD_WIDTH = 300.dp

internal fun keypadPadding(width: Dp): Dp = if (width < KEYPAD_SIDE_WIDTH) keypadMargin(width) else TandemSpacing.medium

/** The width a keypad beside a form takes of [available], narrower down to 280 dp before it gives way; null when there is no room. */
internal fun keypadSideWidth(available: Dp): Dp? =
    (available - SIDE_FORM_MIN_WIDTH).takeIf { it >= SIDE_KEYPAD_MIN_WIDTH }?.coerceAtMost(KEYPAD_SIDE_WIDTH)

/** True inside [KeypadBesideWhenShort] while the keypad sits beside the form, so a [NumberKeypadSlot] there stays empty. */
internal val LocalKeypadBeside = staticCompositionLocalOf { false }

/** Where a pane too narrow for a keypad beside its form puts the keypad instead: the place of the list pane. */
@Stable
internal class KeypadPortal {
    var content by mutableStateOf<(@Composable (Dp) -> Unit)?>(null)
}

internal val LocalKeypadPortal = staticCompositionLocalOf<KeypadPortal?> { null }

/**
 * Lays out [content] with its keypad, if it has one: the keypad stays where [NumberKeypadSlot] puts it, except in a
 * window too short for both, where it opens beside [content] in a card of its own, or in the list pane's place when
 * [content] is a detail pane too narrow for that. The [side] buttons, which hold the keypad's slot among them, then
 * sit in that card, under the keypad, so the field is left, the keypad and Save right.
 */
@Composable
internal fun KeypadBesideWhenShort(
    modifier: Modifier = Modifier,
    side: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val current = rememberUpdatedState(content)
    val movable = remember { movableContentOf { current.value() } }
    if (currentWindowSizeInfo().heightDp >= SHORT_FORM_MAX_HEIGHT.value || !hasNumberKeypad()) {
        movable()
        return
    }
    BoxWithConstraints(modifier) {
        val portal = LocalKeypadPortal.current
        val sideWidth = keypadSideWidth(maxWidth)
        when {
            sideWidth != null -> KeypadRow(Modifier.fillMaxSize(), sideWidth, side, movable)
            portal != null -> KeypadInListPane(portal, side, movable)
            else -> movable()
        }
    }
}

@Composable
private fun KeypadRow(
    modifier: Modifier,
    sideWidth: Dp,
    side: (@Composable ColumnScope.() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val keypad = currentNumberKeypad()
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalKeypadBeside provides true) { content() } }
        if (side != null || keypad.activeId != null) {
            val margin = keypadMargin(sideWidth)
            SurfaceCard(Modifier.width(sideWidth).padding(end = margin, bottom = margin)) {
                KeypadCardBody(side, keypadPadding(sideWidth))
            }
        }
    }
}

@Composable
private fun KeypadCardBody(
    side: (@Composable ColumnScope.() -> Unit)?,
    padding: Dp = TandemSpacing.medium,
) {
    CompositionLocalProvider(*rowsAmongFields) {
        Column(
            Modifier.fillMaxWidth().padding(padding),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            CompositionLocalProvider(LocalButtonsColumn provides this) { side?.invoke(this) ?: NumberKeypadSlot() }
        }
    }
}

@Composable
private fun KeypadInListPane(
    portal: KeypadPortal,
    side: (@Composable ColumnScope.() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val context = requireNotNull(LocalNumberContext.current)
    val entering = currentNumberKeypad().activeId != null
    val currentSide = rememberUpdatedState(side)
    DisposableEffect(portal, entering, context) {
        val card: @Composable (Dp) -> Unit = { width ->
            CompositionLocalProvider(LocalNumberContext provides context) {
                SurfaceCard(
                    Modifier.fillMaxWidth().padding(keypadMargin(width)),
                ) { KeypadCardBody(currentSide.value, keypadPadding(width)) }
            }
        }
        if (entering) portal.content = card
        onDispose { if (portal.content === card) portal.content = null }
    }
    CompositionLocalProvider(LocalKeypadBeside provides entering) { content() }
}

/** The keypad panel a pane shows in place of its list, if one is being typed on. */
@Composable
internal fun KeypadPortalHost(
    portal: KeypadPortal,
    list: @Composable () -> Unit,
) {
    val keypad = portal.content
    Box(Modifier.fillMaxSize()) {
        Box(if (keypad != null) Modifier.size(0.dp) else Modifier.fillMaxSize()) { list() }
        keypad?.let { card ->
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { card(maxWidth) }
        }
    }
}
