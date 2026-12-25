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
import app.tandemforactual.ui.design.rows.LocalRowJumpScroll
import app.tandemforactual.ui.design.theme.TandemMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val QUIET_MILLIS = 150L

/** Follows the field through a page that is still moving, until it holds still or the person scrolls it themselves. */
private class FieldFollow(
    private val requester: BringIntoViewRequester,
    private val personScrolls: () -> Boolean,
) {
    var settlesUntil = 0L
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
            currentCoroutineContext().ensureActive()
        } finally {
            ours--
        }
    }

    suspend fun follow() {
        val now = withFrameMillis { it }
        if (now <= settlesUntil) {
            settlesUntil = now + QUIET_MILLIS
            bringIn()
        }
    }
}

/** Keeps the field being typed into above the keypad: as it opens, as the figure or its message changes, and while the page settles. */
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
    LaunchedEffect(active, keypadTop, shown) {
        if (!active) {
            follow.settlesUntil = 0L
        } else {
            follow.settlesUntil = withFrameMillis { it } + TandemMotion.REVEAL_MILLIS * 2
            follow.bringIn()
        }
    }
    LaunchedEffect(active) {
        if (active) snapshotFlow { fieldTop() }.collect { follow.follow() }
    }
}
