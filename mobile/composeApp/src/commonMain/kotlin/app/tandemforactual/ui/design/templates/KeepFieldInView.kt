@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalFoundationApi::class)

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import app.tandemforactual.ui.design.rows.LocalRowJumpScroll
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive

/** A reveal is told that the field is in view a moment before its scrolling ends. */
private const val REVEAL_END_FRAMES = 3

/** What the field shows and how much room it takes. */
private data class FieldLook(
    val value: String?,
    val message: String?,
    val window: IntSize,
    val height: Int,
) {
    /** Whether this shows something [before] didn't; a message going away or a block getting shorter is nothing new. */
    fun isNewsAfter(before: FieldLook): Boolean {
        val newMessage = message != null && message != before.message
        return newMessage || value != before.value || window != before.window || height > before.height
    }
}

/** Whether the page still follows the field, how many reveals of ours are scrolling it right now, and where they left it. */
private class RevealState(
    val requester: BringIntoViewRequester,
    val scroll: ScrollableState?,
) {
    var following = false
    var ours = 0
    val pageAt: Int? get() = (scroll as? ScrollState)?.value
    private var leftAt: Int? = null
    private var seen: FieldLook? = null

    fun follow() {
        following = true
        leftAt = pageAt
    }

    /**
     * Whether the page should go to the active field that looks like [now]: when it has something new to show, or while the
     * page still follows it.
     */
    fun shouldFollow(now: FieldLook?): Boolean {
        val before = seen
        seen = now
        if (now == null) return false
        return following || before == null || now.isNewsAfter(before)
    }

    /** A wheel or a key scrolls in one step that never shows as in progress, so the page's place tells it too. */
    fun noticeScroll(seen: Pair<Boolean, Int?>) {
        val (inProgress, place) = seen
        if (ours == 0 && (inProgress || place != leftAt)) following = false
    }

    /** Brings the field into view; a drag that takes over the scrolling ends it, not the effect that asked for it. */
    suspend fun reveal() {
        ours++
        try {
            requester.bringIntoView()
            repeat(REVEAL_END_FRAMES) { if (scroll?.isScrollInProgress == true) withFrameMillis { } }
        } catch (interrupted: CancellationException) {
            if (!currentCoroutineContext().isActive) throw interrupted
        } finally {
            ours--
            leftAt = pageAt
        }
    }
}

/**
 * Keeps the field being typed into above the keypad. It brings the field into view once, after the layout has settled,
 * when the field becomes active, its figure or message changes, its block grows or the window changes size, and again
 * while the keypad opens and moves under it. A message that goes away leaves a page the person scrolled alone. While the person has not scrolled the page since, it also brings the field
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
    val state = remember(requester, scroll) { RevealState(requester, scroll) }
    LaunchedEffect(active, shown, window, height) {
        if (state.shouldFollow(FieldLook(shown.first, shown.second, window, height).takeIf { active })) {
            state.follow()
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
            val contentTop = { (fieldTop() + (state.pageAt ?: 0)).roundToInt() }
            snapshotFlow(contentTop).drop(1).collect {
                do withFrameMillis { } while (state.ours > 0)
                if (state.following) state.reveal()
            }
        }
    }
    LaunchedEffect(active, scroll) {
        if (active && scroll != null) {
            snapshotFlow { scroll.isScrollInProgress to state.pageAt }.collect { state.noticeScroll(it) }
        }
    }
}
