@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo

/** Windows shorter than this have no room for a form and a keypad under it. */
internal val SHORT_FORM_MAX_HEIGHT = 560.dp

/** The width of a keypad beside a form. */
internal val KEYPAD_SIDE_WIDTH = 336.dp
private val SIDE_FORM_MIN_WIDTH = 360.dp

/** True inside [KeypadBesideWhenShort] while the keypad sits beside the form, so a [NumberKeypadSlot] there stays empty. */
internal val LocalKeypadBeside = staticCompositionLocalOf { false }

/**
 * Lays out [content] with its keypad, if it has one: the keypad stays where [NumberKeypadSlot] puts it, except in a
 * window too short for both, where it opens beside [content] in a card of its own. The [side] buttons, which hold the
 * keypad's slot among them, then sit in that card, under the keypad, so the field is left, the keypad and Save right.
 */
@Composable
internal fun KeypadBesideWhenShort(
    modifier: Modifier = Modifier,
    side: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val window = currentWindowSizeInfo()
    val beside = window.heightDp < SHORT_FORM_MAX_HEIGHT.value && window.widthDp >= (KEYPAD_SIDE_WIDTH + SIDE_FORM_MIN_WIDTH).value
    if (!beside || !hasNumberKeypad()) {
        content()
        return
    }
    val keypad = currentNumberKeypad()
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f, fill = false)) { CompositionLocalProvider(LocalKeypadBeside provides true) { content() } }
        if (side != null || keypad.activeId != null) {
            SurfaceCard(Modifier.width(KEYPAD_SIDE_WIDTH).padding(end = TandemSpacing.large)) {
                CompositionLocalProvider(*rowsAmongFields) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.small),
                        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                    ) {
                        CompositionLocalProvider(LocalButtonsColumn provides this) { side?.invoke(this) ?: NumberKeypadSlot() }
                    }
                }
            }
        }
    }
}
