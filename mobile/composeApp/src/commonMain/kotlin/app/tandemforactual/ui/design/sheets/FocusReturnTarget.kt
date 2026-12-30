package app.tandemforactual.ui.design.sheets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Remembers which control under a full-screen page had focus, and gives it back when the page closes. The focus
 * system's own save and restore only reaches the direct children of what it is called on.
 */
internal class FocusReturnTarget {
    var covered = false
    private var holder: FocusRequester? = null
    private var owed = false

    fun focusChanged(
        requester: FocusRequester,
        focused: Boolean,
    ) {
        if (focused) {
            holder = requester
        } else if (!covered && holder === requester) {
            holder = null
        }
    }

    suspend fun coverChanged() {
        if (covered) {
            owed = true
        } else if (owed) {
            owed = false
            // After the shell has put focus on itself.
            withFrameNanos {}
            runCatching { holder?.requestFocus() }
        }
    }
}

internal val LocalFocusReturnTarget = staticCompositionLocalOf<FocusReturnTarget?> { null }

@Composable
internal fun rememberFocusReturnTarget(covered: Boolean): FocusReturnTarget {
    val target = remember { FocusReturnTarget() }
    // Set while composing: the covered control can lose focus before any effect runs.
    target.covered = covered
    LaunchedEffect(covered) { target.coverChanged() }
    return target
}

/** For a control that focus can come back to after a full-screen page. Put it before the clickable. */
internal fun Modifier.focusReturnPoint(): Modifier =
    composed {
        val target = LocalFocusReturnTarget.current ?: return@composed Modifier
        val requester = remember { FocusRequester() }
        onFocusChanged { target.focusChanged(requester, it.isFocused) }.focusRequester(requester)
    }

/**
 * For a control that opens a page which replaces its own: focus goes back to it when its page returns. Put [point]
 * before the clickable and call [leaving] on the click.
 */
internal class FocusComeback(
    val point: Modifier,
    val leaving: () -> Unit,
)

@Composable
internal fun rememberFocusComeback(): FocusComeback {
    var owed by rememberSaveable { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (owed) {
            owed = false
            // After the returning page has put focus on itself.
            withFrameNanos {}
            runCatching { requester.requestFocus() }
        }
    }
    return FocusComeback(Modifier.focusRequester(requester)) { owed = true }
}
