@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.sheets.RegisterEscapeLayer
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import org.jetbrains.compose.resources.stringResource

/** The keypad of the screen and the budget's number marks, so a field only needs its own id, label and rules. */
@Immutable
internal class NumberContext(
    val keypad: NumberKeypadState,
    val separators: DecimalSeparators,
)

internal val LocalNumberContext = compositionLocalOf<NumberContext?> { null }

private var lastRowId = 0

/** An id for one row of a list that rows can be removed from, so its fields keep their keypad state when other rows go. */
internal fun newRowId(): Int = ++lastRowId

/** The keypad of the nearest [ProvideNumberKeypad], for a row's remove button to close it first. */
@Composable
internal fun currentNumberKeypad(): NumberKeypadState = requireNotNull(LocalNumberContext.current).keypad

/** The column of a sheet's buttons, so a keypad in it shrinks to what the buttons leave instead of pushing them out of view. */
internal val LocalButtonsColumn = compositionLocalOf<ColumnScope?> { null }

/** What a keypad in a sheet's buttons leaves for the field above it when the window is short. */
private val FIELD_ROOM = 96.dp

/** The most room the keypad takes: all the buttons leave less [FIELD_ROOM], but never under one key row or its own minimum. */
private fun Modifier.leaveRoomForField(): Modifier =
    layout { measurable, constraints ->
        val least = maxOf(minOf(MIN_TOUCH_TARGET.roundToPx(), constraints.maxHeight), constraints.minHeight)
        val room =
            if (constraints.hasBoundedHeight) {
                (constraints.maxHeight - FIELD_ROOM.roundToPx()).coerceAtLeast(
                    least,
                )
            } else {
                constraints.maxHeight
            }
        val placeable = measurable.measure(constraints.copy(maxHeight = room))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/** Whether a [ProvideNumberKeypad] is above, so a keypad may open in the buttons of this sheet or page. */
@Composable
internal fun hasNumberKeypad(): Boolean = LocalNumberContext.current != null

/** Gives the fields below it one number keypad; the caller places it with [NumberKeypadSlot]. */
@Composable
internal fun ProvideNumberKeypad(
    separators: DecimalSeparators,
    keypad: NumberKeypadState = rememberNumberKeypadState(),
    content: @Composable (NumberKeypadState) -> Unit,
) {
    val context = remember(keypad, separators) { NumberContext(keypad, separators) }
    CompositionLocalProvider(LocalNumberContext provides context) { content(keypad) }
}

/** The keypad of the nearest [ProvideNumberKeypad], opening under the fields when one is tapped. */
@Composable
internal fun NumberKeypadSlot(
    modifier: Modifier = Modifier,
    height: Dp? = null,
) {
    val context = requireNotNull(LocalNumberContext.current)
    if (LocalKeypadBeside.current) return
    val deferral = LocalKeypadDeferral.current
    if (deferral != null) {
        DisposableEffect(deferral, modifier, height) {
            deferral.render = { KeypadSlotBody(context, modifier, height) }
            onDispose { deferral.render = null }
        }
        return
    }
    KeypadSlotBody(context, modifier, height)
}

/** Lets a sheet's buttons come first, so the keypad slot a sheet puts among them is drawn after them. */
@Stable
internal class KeypadDeferral {
    var render by mutableStateOf<(@Composable () -> Unit)?>(null)
}

internal val LocalKeypadDeferral = staticCompositionLocalOf<KeypadDeferral?> { null }

@Composable
internal fun ColumnScope.ButtonsThenKeypad(content: @Composable ColumnScope.() -> Unit) {
    val deferral = remember { KeypadDeferral() }
    CompositionLocalProvider(LocalButtonsColumn provides this, LocalKeypadDeferral provides deferral) {
        content()
        deferral.render?.invoke()
    }
}

@Composable
private fun KeypadSlotBody(
    context: NumberContext,
    modifier: Modifier,
    height: Dp?,
) {
    val reduceMotion = tandemReduceMotion
    RegisterEscapeLayer(context.keypad.activeId != null) { context.keypad.close() }
    TandemBackHandler(context.keypad.activeId != null, { context.keypad.close() }) { _, _ -> }
    LaunchedEffect(context.keypad) {
        withFrameNanos { }
        if (context.keypad.active == null) context.keypad.close()
    }
    AnimatedVisibility(
        visible = context.keypad.activeId != null,
        modifier =
            modifier.fillMaxWidth().closesKeypadOnEscape(context.keypad).then(
                LocalButtonsColumn.current?.run { Modifier.weight(1f, fill = false).leaveRoomForField() } ?: Modifier,
            ),
        enter = tandemRevealEnter(reduceMotion),
        exit = tandemRevealExit(reduceMotion),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            NumberKeypad(context.keypad, Modifier.widthIn(max = TandemLayout.editorDialogWidth), height)
        }
    }
}

/** Whether a page's keypad is open, so the floating buttons over the page step aside for it. */
@Stable
internal class DockedKeypad {
    var open by mutableStateOf(false)
}

internal val LocalDockedKeypad = staticCompositionLocalOf<DockedKeypad?> { null }

/** A full-height page whose fields share one keypad that opens at its foot. */
@Composable
internal fun NumberKeypadPage(
    separators: DecimalSeparators,
    content: @Composable (NumberKeypadState) -> Unit,
) {
    ProvideNumberKeypad(separators) { keypad ->
        val docked = LocalDockedKeypad.current
        val open = keypad.activeId != null
        DisposableEffect(docked, open) {
            docked?.open = open
            onDispose { docked?.open = false }
        }
        KeypadBesideWhenShort(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { content(keypad) }
                NumberKeypadSlot()
            }
        }
    }
}

/** A number field on the keypad of the nearest [ProvideNumberKeypad]; [id] must be unique on the screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FormNumberField(
    id: String,
    label: String,
    spec: NumberFieldSpec,
    value: String?,
    onValueChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String? = null,
    help: String? = null,
    prominentTone: String? = null,
    optional: Boolean = false,
    problem: FieldProblem? = null,
) {
    val context = requireNotNull(LocalNumberContext.current)
    val marked = problem?.takeIf { it.fieldId == id }
    NumberField(
        context.keypad,
        id,
        label,
        spec,
        value,
        {
            onValueChange(it)
            marked?.clearIf(id)
        },
        context.separators,
        if (marked != null) modifier.bringIntoViewRequester(marked.inView) else modifier,
        placeholder,
        error ?: marked?.message?.let { stringResource(it) },
        help,
        prominentTone,
        optional,
    )
}
