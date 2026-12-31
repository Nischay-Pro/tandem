@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.tandemforactual.ui.core.SHEET_SCRIM_ALPHA
import app.tandemforactual.ui.core.platform.ignoringFloatingKeyboard
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.design.theme.escapeClosesSheetsInCompose
import app.tandemforactual.ui.design.theme.tandemDialogEnter
import app.tandemforactual.ui.design.theme.tandemDialogExit
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemSheetEnter
import app.tandemforactual.ui.design.theme.tandemSheetExit
import kotlinx.coroutines.flow.first

/**
 * A bottom-anchored task sheet with shared enter, dismiss, and reduce-motion behavior. A [fullScreen] sheet fills a
 * phone, and floats as a centred dialog where the window has room around it, unless [floatsWithRoom] is off. An
 * [inWindow] sheet draws over the app instead of opening a dialog window, so the page under it should use
 * [coveredBySheet].
 */
@Composable
internal fun TandemTaskSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onDismissed: () -> Unit,
    fullScreen: Boolean = false,
    floatsWithRoom: Boolean = true,
    dismissOnBackPress: Boolean = true,
    secure: Boolean = false,
    inWindow: Boolean = false,
    drag: SheetDragState = remember { SheetDragState() },
    content: @Composable () -> Unit,
) {
    val visibleState = rememberSheetVisibility(visible, onDismissed)
    val floats = fullScreen && floatsWithRoom && currentWindowSizeInfo().floatsEditors
    val drawsInWindow = inWindow && !secure && taskSheetsDrawInWindow
    if (!visibleState.currentState && !visibleState.targetState) return
    CountOpenLayer()
    LaunchedEffect(visible) { if (visible) drag.reset() }
    val scrim = rememberSheetScrim(visibleState.targetState, if (floats) TandemMotion.REVEAL_MILLIS else TandemMotion.SHEET_MILLIS)
    val scrimAlpha = { sheetScrimAlpha(scrim.value, drag.fraction) }
    val sheet: @Composable () -> Unit = {
        FormShortcutHost(
            onEscape = onDismissRequest.takeIf { dismissOnBackPress && (escapeClosesSheetsInCompose || drawsInWindow) },
            Modifier.fillMaxSize().ignoringFloatingKeyboard(),
        ) {
            if (floats) {
                FloatingSheet(visibleState, secure, content)
            } else {
                TaskSheetFrame(
                    visibleState = visibleState,
                    fullScreen = fullScreen,
                    dismissOnBackdropTap = !fullScreen && dismissOnBackPress,
                    onDismissRequest = onDismissRequest,
                    secure = secure,
                    drag = drag,
                    content = content,
                )
            }
        }
    }
    if (drawsInWindow) {
        WindowSheetLayer(
            onBack = onDismissRequest.takeIf { dismissOnBackPress },
            scrimAlpha = scrimAlpha,
            sheet = { sheet() },
        )
    } else {
        Dialog(onDismissRequest = onDismissRequest, properties = edgeToEdgeDialogProperties(dismissOnBackPress, secure)) {
            NoPlatformDialogDim()
            val scrimColor = tandemPalette.scrim
            Box(Modifier.fillMaxSize().drawBehind { drawRect(scrimColor, alpha = scrimAlpha()) }) { sheet() }
        }
    }
}

@Composable
private fun rememberSheetVisibility(
    visible: Boolean,
    onDismissed: () -> Unit,
): MutableTransitionState<Boolean> {
    val visibleState = remember { MutableTransitionState(false) }
    val currentOnDismissed = rememberUpdatedState(onDismissed)
    var hasBeenPresented by remember { mutableStateOf(false) }
    SideEffect {
        if (visible) hasBeenPresented = true
        visibleState.targetState = visible
    }
    LaunchedEffect(visible, visibleState) {
        if (!visible && hasBeenPresented) {
            snapshotFlow { visibleState.isIdle && !visibleState.currentState && !visibleState.targetState }
                .first { it }
            hasBeenPresented = false
            currentOnDismissed.value()
        }
    }
    return visibleState
}

/** The backdrop's fade in and out with the sheet, drawn by the app so it can also follow a drag. */
@Composable
private fun rememberSheetScrim(
    shown: Boolean,
    millis: Int,
): Animatable<Float, AnimationVector1D> {
    val reduceMotion = tandemReduceMotion
    val scrim = remember { Animatable(0f) }
    LaunchedEffect(shown) { scrim.animateTo(if (shown) 1f else 0f, tandemMotionSpec(reduceMotion, millis)) }
    return scrim
}

/** How dark the backdrop is: full while [shown] is `1f`, lightening as the sheet is pulled down by [dragFraction] of its height. */
internal fun sheetScrimAlpha(
    shown: Float,
    dragFraction: Float,
): Float = SHEET_SCRIM_ALPHA * shown.coerceIn(0f, 1f) * (1f - dragFraction.coerceIn(0f, 1f))

/** A dialog window's dimmed backdrop, back handling and touch blocking, drawn in the app's own window. */
@Composable
private fun WindowSheetLayer(
    onBack: (() -> Unit)?,
    scrimAlpha: () -> Float,
    sheet: @Composable () -> Unit,
) {
    TandemBackHandler(enabled = true, onBack = { onBack?.invoke() }, onBackProgress = { _, _ -> })
    val scrimColor = tandemPalette.scrim
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(scrimColor, alpha = scrimAlpha()) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .semantics { dialog() },
    ) {
        sheet()
    }
}

/**
 * Keeps a page under an in-window sheet out of reach of screen readers and keyboard focus, as a dialog window would.
 * What covers it on every platform is [alwaysInWindow]; sheets are that only where [taskSheetsDrawInWindow].
 */
internal fun Modifier.coveredBySheet(
    covered: Boolean,
    alwaysInWindow: Boolean = false,
): Modifier {
    val hidden = covered && (alwaysInWindow || taskSheetsDrawInWindow)
    return then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
        .focusProperties { if (hidden) onEnter = { cancelFocusChange() } }
        .focusGroup()
}

@Composable
private fun TaskSheetFrame(
    visibleState: MutableTransitionState<Boolean>,
    fullScreen: Boolean,
    dismissOnBackdropTap: Boolean,
    onDismissRequest: () -> Unit,
    secure: Boolean,
    drag: SheetDragState,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (fullScreen) Modifier else Modifier.safeDrawingPadding()),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (dismissOnBackdropTap) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } },
            )
        }
        AnimatedVisibility(
            modifier = Modifier.fillMaxWidth(),
            visibleState = visibleState,
            enter = tandemSheetEnter(tandemReduceMotion),
            exit = tandemSheetExit(tandemReduceMotion),
        ) {
            if (fullScreen) {
                Box(Modifier.fillMaxSize().background(tandemPalette.background).safeDrawingPadding()) {
                    SecureSheetContent(secure, content)
                }
            } else {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        if (dismissOnBackdropTap) {
                            Modifier
                                .sheetDragToDismiss(drag, onDismissRequest) { visibleState.targetState }
                                .pointerInput(Unit) { detectTapGestures {} }
                        } else {
                            Modifier
                        },
                    ) {
                        SecureSheetContent(secure, content)
                    }
                }
            }
        }
    }
}

/** A full-screen sheet's content as a centred card, so an iPad or unfolded phone keeps the page visible around it. */
@Composable
private fun FloatingSheet(
    visibleState: MutableTransitionState<Boolean>,
    secure: Boolean,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(TandemShapes.large)
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(TandemSpacing.extraLarge),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = tandemDialogEnter(tandemReduceMotion),
            exit = tandemDialogExit(tandemReduceMotion),
        ) {
            Box(
                Modifier
                    .widthIn(max = TandemLayout.editorDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = TandemLayout.editorDialogMaxHeight)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(tandemPalette.background)
                    .border(1.dp, tandemPalette.border, shape),
            ) {
                SecureSheetContent(secure, content)
            }
        }
    }
}

/** Turns off the dialog window's own dim, since the sheet draws a backdrop that can fade with a drag. */
@Composable
internal expect fun NoPlatformDialogDim()

/** Whether an `inWindow` sheet is drawn in the app's window: on Android, where each dialog window costs frames and GPU memory. */
internal expect val taskSheetsDrawInWindow: Boolean

/**
 * Dialog properties that let the sheet draw behind the system bars and the keyboard, so it can pad for them itself. A
 * [secure] sheet shows a secret, so it's kept out of screenshots and screen recordings where the platform allows.
 */
internal expect fun edgeToEdgeDialogProperties(
    dismissOnBackPress: Boolean,
    secure: Boolean = false,
): DialogProperties

/** Where the platform can't keep a [secure] sheet out of captures itself, it covers the sheet while the screen is captured. */
@Composable
internal expect fun SecureSheetContent(
    secure: Boolean,
    content: @Composable () -> Unit,
)
