package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

internal class SyncedTextFieldState(
    val state: TextFieldState,
    val flushPending: () -> Unit,
)

private class SyncTracker<T>(
    var lastExternal: T,
) {
    val inFlight = ArrayDeque<T>()
    var lastEmitted: T? = null
}

/**
 * Bridges a controlled [value]/[onValueChange] string pair to a non-saveable Compose [TextFieldState].
 * Keeping it non-saveable ensures callers control saveability (never leaking secrets into SavedInstanceState).
 */
@Composable
internal fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
    onExternalChange: ((String) -> Unit)? = null,
): TextFieldState = rememberSyncedStringField(value, onValueChange, onExternalChange).state

@Composable
internal fun rememberSyncedStringField(
    value: String,
    onValueChange: (String) -> Unit,
    onExternalChange: ((String) -> Unit)? = null,
): SyncedTextFieldState {
    val state = remember { TextFieldState(initialText = value) }
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnExternalChange by rememberUpdatedState(onExternalChange)
    val tracker = remember { SyncTracker(value) }
    var reconcileVersion by remember { mutableIntStateOf(0) }
    val emitIfNeeded = { text: String ->
        val shouldEmit = shouldEmitUpdate(state.text.toString(), text, latestValue, tracker)
        if (shouldEmit && text != tracker.lastEmitted) {
            tracker.inFlight.addLast(text)
            tracker.lastEmitted = text
            latestOnValueChange(text)
            reconcileVersion += 1
        }
    }
    SideEffect {
        applyExternalString(state, value, tracker, latestOnExternalChange)
    }
    LaunchedEffect(reconcileVersion) {
        if (reconcileVersion == 0) return@LaunchedEffect
        val emitted = tracker.lastEmitted ?: return@LaunchedEffect
        val currentText = state.text.toString()
        if (currentText == latestValue || currentText == emitted) {
            tracker.inFlight.clear()
            tracker.lastEmitted = null
            if (currentText != latestValue) state.replacePreservingSelection(latestValue)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .collect { text -> emitIfNeeded(text) }
    }
    return remember(state) { SyncedTextFieldState(state) { emitIfNeeded(state.text.toString()) } }
}

/** Bridges a controlled [TextFieldValue]/[onValueChange] pair to a non-saveable Compose [TextFieldState]. */
@Composable
internal fun rememberSyncedTextFieldValueState(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
): TextFieldState = rememberSyncedValueField(value, onValueChange).state

@Composable
internal fun rememberSyncedValueField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
): SyncedTextFieldState {
    val state = remember { TextFieldState(initialText = value.text, initialSelection = value.selection) }
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val tracker = remember { SyncTracker(value.text to value.selection) }
    var reconcileVersion by remember { mutableIntStateOf(0) }
    val emitIfNeeded = { text: String, selection: TextRange ->
        val current = state.text.toString() to state.selection
        val latest = latestValue.text to coercedSelection(latestValue.selection, latestValue.text.length)
        val shouldEmit = shouldEmitUpdate(current, text to selection, latest, tracker)
        if (shouldEmit && current != tracker.lastEmitted) {
            tracker.inFlight.addLast(current)
            tracker.lastEmitted = current
            latestOnValueChange(TextFieldValue(text, selection))
            reconcileVersion += 1
        }
    }
    SideEffect {
        applyExternalValue(state, value, tracker)
    }
    LaunchedEffect(reconcileVersion) {
        if (reconcileVersion == 0) return@LaunchedEffect
        val emitted = tracker.lastEmitted ?: return@LaunchedEffect
        val current = state.text.toString() to state.selection
        val latest = latestValue.text to coercedSelection(latestValue.selection, latestValue.text.length)
        if (current == latest || current == emitted) {
            tracker.inFlight.clear()
            tracker.lastEmitted = null
            if (current != latest) state.replaceWith(latest.first, latest.second)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() to state.selection }
            .collect { (text, selection) -> emitIfNeeded(text, selection) }
    }
    return remember(state) { SyncedTextFieldState(state) { emitIfNeeded(state.text.toString(), state.selection) } }
}

private fun <T> shouldEmitUpdate(
    current: T,
    snapshot: T,
    latest: T,
    tracker: SyncTracker<T>,
): Boolean = current == snapshot && (current != latest || current != tracker.lastExternal || tracker.inFlight.isNotEmpty())

private fun applyExternalString(
    state: TextFieldState,
    value: String,
    tracker: SyncTracker<String>,
    onExternalChange: ((String) -> Unit)?,
) {
    if (value == tracker.lastExternal) return
    tracker.lastExternal = value
    val ackIndex = tracker.inFlight.indexOf(value)
    if (ackIndex >= 0) {
        repeat(ackIndex + 1) { tracker.inFlight.removeFirst() }
        if (tracker.inFlight.isEmpty()) tracker.lastEmitted = null
    } else {
        tracker.inFlight.clear()
        tracker.lastEmitted = null
        if (state.text.toString() != value) {
            state.replacePreservingSelection(value)
        }
        onExternalChange?.invoke(value)
    }
}

private fun applyExternalValue(
    state: TextFieldState,
    value: TextFieldValue,
    tracker: SyncTracker<Pair<String, TextRange>>,
) {
    val targetSelection = coercedSelection(value.selection, value.text.length)
    val key = value.text to targetSelection
    if (key == tracker.lastExternal) return
    tracker.lastExternal = key
    val ackIndex = tracker.inFlight.indexOf(key)
    if (ackIndex >= 0) {
        repeat(ackIndex + 1) { tracker.inFlight.removeFirst() }
        if (tracker.inFlight.isEmpty()) tracker.lastEmitted = null
    } else {
        tracker.inFlight.clear()
        tracker.lastEmitted = null
        if (state.text.toString() != key.first || state.selection != key.second) {
            state.replaceWith(key.first, key.second)
        }
    }
}

private fun TextFieldState.replacePreservingSelection(text: String) {
    val nextSelection = coercedSelection(selection, text.length)
    replaceWith(text, nextSelection)
}

private fun TextFieldState.replaceWith(
    text: String,
    targetSelection: TextRange,
) {
    edit {
        if (asCharSequence().toString() != text) {
            replace(0, length, text)
        }
        selection = targetSelection
    }
}

private fun coercedSelection(
    selection: TextRange,
    length: Int,
): TextRange = TextRange(selection.start.coerceIn(0, length), selection.end.coerceIn(0, length))
