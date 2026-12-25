@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalFoundationApi::class)

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalWindowInfo
import app.tandemforactual.ui.design.rows.LocalRowJumpScroll
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/** Whether the page still follows the field, and how many reveals of ours are scrolling it right now. */
private class RevealState(
    val requester: BringIntoViewRequester,
) {
    var following = false
    var ours = 0

    suspend fun reveal() {
        ours++
        try {
            requester.bringIntoView()
        } finally {
            ours--
        }
    }
}

/**
 * Keeps the field being typed into above the keypad. It brings the field into view once, after the layout has settled,
 * when the field becomes active, its figure or message changes, its block grows or the window changes size, and again
 * while the keypad opens and moves under it. While the person has not scrolled the page since, it also brings the field
 * back when content above it grows or shrinks. Scrolling by hand or by a reveal never starts a reveal by itself.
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
    val scroll = LocalRowJumpScroll.current?.scroll
    val state = remember(requester) { RevealState(requester) }
    LaunchedEffect(active, shown, window, height) {
        if (active) {
            state.following = true
            withFrameMillis { }
            state.reveal()
        }
    }
    LaunchedEffect(keypadTop) {
        if (keypadTop != null && keypadTop > 0f) {
            withFrameMillis { }
            if (fieldTop() + blockHeight() > keypadTop) state.reveal()
        }
    }
    LaunchedEffect(active, scroll) {
        if (active && scroll != null) {
            val contentTop = { (fieldTop() + ((scroll as? ScrollState)?.value ?: 0)).roundToInt() }
            snapshotFlow(contentTop).drop(1).collect {
                if (state.following && state.ours == 0) {
                    withFrameMillis { }
                    state.reveal()
                }
            }
        }
    }
    LaunchedEffect(active, scroll) {
        if (active && scroll != null) {
            snapshotFlow { scroll.isScrollInProgress }.collect { if (it && state.ours == 0) state.following = false }
        }
    }
}
