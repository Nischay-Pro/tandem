@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import app.tandemforactual.ui.core.keyboard.SHORTCUTS
import app.tandemforactual.ui.core.keyboard.ShortcutAction
import app.tandemforactual.ui.core.keyboard.ShortcutScope
import app.tandemforactual.ui.core.keyboard.keyPress
import app.tandemforactual.ui.core.keyboard.match

/** The form rows of the shortcut table: save keys beat the focused field, Enter and Esc only reach a form it declined. */
private fun KeyEvent.formAction(scope: ShortcutScope): ShortcutAction? = SHORTCUTS.match(keyPress(), scope)?.action

/** The primary actions on screen in one sheet; the keyboard saves only when exactly one is showing. */
internal class FormSubmitActions {
    internal class Action(
        var enabled: Boolean,
        var onSubmit: () -> Unit,
    )

    private val actions = mutableStateListOf<Action>()

    fun add(action: Action) {
        actions += action
    }

    fun remove(action: Action) {
        actions -= action
    }

    fun submit(): Boolean {
        val action = actions.singleOrNull()?.takeIf { it.enabled } ?: return false
        action.onSubmit()
        return true
    }
}

internal val LocalFormSubmitActions = staticCompositionLocalOf<FormSubmitActions?> { null }

/** What Esc closes inside a sheet before the sheet itself, the latest opened first, wherever focus sits. */
internal class EscapeLayers {
    private val layers = mutableListOf<() -> Unit>()

    fun add(layer: () -> Unit) {
        layers += layer
    }

    fun remove(layer: () -> Unit) {
        layers -= layer
    }

    fun closeLatest(): Boolean {
        val layer = layers.lastOrNull() ?: return false
        layer()
        return true
    }
}

internal val LocalEscapeLayers = staticCompositionLocalOf<EscapeLayers?> { null }

/** While [open], the sheet's Esc closes this first, such as a keypad, and only the next Esc closes the sheet. */
@Composable
internal fun RegisterEscapeLayer(
    open: Boolean,
    onClose: () -> Unit,
) {
    val layers = LocalEscapeLayers.current
    val latest = rememberUpdatedState(onClose)
    DisposableEffect(layers, open) {
        val layer = { latest.value() }
        if (open) layers?.add(layer)
        onDispose { layers?.remove(layer) }
    }
}

/** Lets the keyboard press this primary button: ⌘S, ⌘Enter, or Enter when no field handled it. */
@Composable
internal fun RegisterFormSubmit(
    enabled: Boolean,
    onSubmit: () -> Unit,
) {
    val actions = LocalFormSubmitActions.current
    val action = remember { FormSubmitActions.Action(enabled, onSubmit) }
    SideEffect {
        action.enabled = enabled
        action.onSubmit = onSubmit
    }
    DisposableEffect(actions, action) {
        actions?.add(action)
        onDispose { actions?.remove(action) }
    }
}

/**
 * Keyboard handling for a sheet: save shortcuts reach the sheet's single primary button, and [onEscape] closes it. The
 * sheet takes focus whenever nothing inside it has, so a hardware keyboard works before any field is touched.
 */
@Composable
internal fun FormShortcutHost(
    onEscape: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val actions = remember { FormSubmitActions() }
    val layers = remember { EscapeLayers() }
    val focusRequester = remember { FocusRequester() }
    val hasFocus = remember { mutableStateOf(false) }
    val inChild = remember { mutableStateOf(false) }
    val currentOnEscape = rememberUpdatedState(onEscape)
    LaunchedEffect(focusRequester, hasFocus.value) {
        withFrameNanos {}
        if (!hasFocus.value) runCatching { focusRequester.requestFocus() }
    }
    CompositionLocalProvider(LocalFormSubmitActions provides actions, LocalEscapeLayers provides layers) {
        Box(
            modifier
                .onPreviewKeyEvent { event -> event.formAction(ShortcutScope.TEXT_FIELD) == ShortcutAction.SAVE && actions.submit() }
                .onKeyEvent { event ->
                    when (event.formAction(ShortcutScope.EDITOR)) {
                        ShortcutAction.SUBMIT -> {
                            actions.submit()
                        }

                        ShortcutAction.CLOSE -> {
                            val close = currentOnEscape.value
                            layers.closeLatest() || (close != null).also { close?.invoke() }
                        }

                        else -> {
                            false
                        }
                    }
                }.onFocusChanged {
                    hasFocus.value = it.hasFocus
                    inChild.value = it.hasFocus && !it.isFocused
                }.focusProperties { canFocus = !inChild.value }
                .focusRequester(focusRequester)
                .focusable(),
        ) {
            content()
        }
    }
}
