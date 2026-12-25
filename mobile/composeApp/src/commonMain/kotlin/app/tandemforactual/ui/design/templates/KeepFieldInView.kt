@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalFoundationApi::class)

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Keeps the field being typed into above the keypad. It brings the field into view once, after the layout has settled,
 * when the field becomes active, its figure or message changes, its block grows or the window changes size, and again
 * while the keypad opens and moves under it. Scrolling the page by hand or by this reveal never starts another reveal.
 */
@Composable
internal fun KeepActiveFieldInView(
    keypadTop: Float?,
    shown: Pair<String?, String?>,
    fieldTop: () -> Float,
    blockHeight: () -> Int,
    requester: BringIntoViewRequester,
) {
    val active = keypadTop != null
    val window = LocalWindowInfo.current.containerSize
    val height = blockHeight()
    LaunchedEffect(active, shown, window, height) {
        if (active) {
            withFrameMillis { }
            requester.bringIntoView()
        }
    }
    LaunchedEffect(keypadTop) {
        if (keypadTop != null && keypadTop > 0f) {
            withFrameMillis { }
            if (fieldTop() + blockHeight() > keypadTop) requester.bringIntoView()
        }
    }
}
