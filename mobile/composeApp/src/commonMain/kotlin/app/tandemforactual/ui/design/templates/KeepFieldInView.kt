@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalFoundationApi::class)

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalWindowInfo
import app.tandemforactual.ui.design.rows.LocalRowJumpScroll
import app.tandemforactual.ui.design.theme.TandemMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

private const val QUIET_MILLIS = 150L

/** Follows the field through a page that is still moving, until it holds still or the person scrolls it themselves. */
private class FieldFollow(
    private val requester: BringIntoViewRequester,
    private val personScrolls: () -> Boolean,
) {
    var settlesUntil = 0L
    var hardEnd = 0L
    private var ours = 0

    suspend fun bringIn() {
        if (personScrolls() && ours == 0) {
            settlesUntil = 0L
            return
        }
        ours++
        try {
            requester.bringIntoView()
        } catch (interrupted: CancellationException) {
            if (!currentCoroutineContext().isActive) throw interrupted
        } finally {
            ours--
        }
    }

    suspend fun follow() {
        val now = withFrameMillis { it }
        if (now <= settlesUntil) {
            settlesUntil = minOf(now + QUIET_MILLIS, hardEnd)
            bringIn()
        }
    }
}

/** Keeps the field being typed into above the keypad: as it opens, as the figure, its message or the window changes, and while the page settles. */
@Composable
internal fun KeepActiveFieldInView(
    active: Boolean,
    keypadTop: Float,
    shown: Pair<String?, String?>,
    fieldTop: () -> Float,
    requester: BringIntoViewRequester,
) {
    val scroll = LocalRowJumpScroll.current?.scroll
    val follow = remember(requester, scroll) { FieldFollow(requester) { scroll?.isScrollInProgress == true } }
    val window = LocalWindowInfo.current.containerSize
    LaunchedEffect(active, shown, window) {
        if (!active) {
            follow.hardEnd = 0L
            follow.settlesUntil = 0L
        } else {
            follow.hardEnd = withFrameMillis { it } + TandemMotion.REVEAL_MILLIS * 2
            follow.settlesUntil = follow.hardEnd
            follow.bringIn()
        }
    }
    LaunchedEffect(active, keypadTop) {
        if (active && withFrameMillis { it } <= follow.hardEnd) follow.bringIn()
    }
    LaunchedEffect(active) {
        if (active) snapshotFlow { fieldTop() }.collect { follow.follow() }
    }
}
