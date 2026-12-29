@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntOffset
import app.tandemforactual.ui.core.keyboard.TypingState
import app.tandemforactual.ui.design.sheets.LocalFocusReturnTarget
import app.tandemforactual.ui.design.sheets.closesOnEscape
import app.tandemforactual.ui.design.sheets.coveredBySheet
import app.tandemforactual.ui.design.sheets.rememberFocusReturnTarget
import app.tandemforactual.ui.design.templates.appBackgroundBrush
import app.tandemforactual.ui.design.theme.TandemBackHandler
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemEdgeBackGesture
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * The scaffold and, over it, a full-screen page. While one is open the scaffold can't be focused, read or touched,
 * and once it has slid in the scaffold isn't drawn.
 */
@Composable
internal fun ShellPages(
    chrome: ShellChromeState,
    typing: TypingState,
    editorOpen: Boolean,
    gestures: Modifier,
) {
    val ctx = chrome.ctx
    val storyOpen = ctx.fullScreenEntry != null && !ctx.contentLocked
    var settled by remember { mutableStateOf(false) }
    val focusReturn = rememberFocusReturnTarget(storyOpen)
    Box(
        Modifier
            .fillMaxSize()
            .then(gestures)
            .coveredBySheet(editorOpen || storyOpen, alwaysInWindow = storyOpen)
            .drawWithContent { if (!settled || ctx.shell.backGestureProgress > 0f) drawContent() },
    ) {
        CompositionLocalProvider(LocalFocusReturnTarget provides focusReturn) { ShellScaffold(chrome, typing) }
    }
    if (!ctx.contentLocked) {
        ShellFullScreenPage(chrome, Modifier.fillMaxSize().then(gestures).coveredBySheet(editorOpen)) { settled = it }
    }
}

/** A full-screen page slides over the shell, which stays laid out as it was under it. */
@Composable
private fun ShellFullScreenPage(
    chrome: ShellChromeState,
    modifier: Modifier,
    onSettled: (Boolean) -> Unit,
) {
    val ctx = chrome.ctx
    val shell = ctx.shell
    val background = appBackgroundBrush(ctx.state.backgroundStyle, tandemPalette, ctx.state.theme == ThemeMode.PURE_BLACK)
    val inputBlocked = rememberUpdatedState(shell.routeTransitionInputBlocked)
    val slide = tween<IntOffset>(TandemMotion.ROUTE_MILLIS, easing = TandemMotion.emphasizedEasing)
    AnimatedContent(
        targetState = ctx.fullScreenEntry,
        modifier = modifier,
        transitionSpec = {
            when {
                ctx.reduceMotion || shell.skipNextRouteTransition -> EnterTransition.None togetherWith ExitTransition.None
                targetState != null -> slideInHorizontally(slide) { it } togetherWith ExitTransition.None
                else -> EnterTransition.None togetherWith slideOutHorizontally(slide) { it }
            }
        },
        contentKey = { it?.stateKey },
        label = "tandem-full-screen-page",
    ) { entry ->
        if (entry != null) {
            val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            DisposableEffect(settled) {
                onSettled(settled)
                onDispose { onSettled(false) }
            }
            val current = entry == ctx.fullScreenEntry
            // Registered after the covered page's own back handlers, so it answers before them.
            TandemBackHandler(
                enabled = current && !ctx.transactionSheetActive,
                onBack = ctx.navigator::handleCurrentRouteBack,
                onBackProgress = ctx.navigator::updateBackGesture,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    // A page on its way out would otherwise take focus back from the control it was just given to.
                    .coveredBySheet(!current, alwaysInWindow = true)
                    .then(if (current) Modifier.closesOnEscape(ctx.navigator::handleCurrentRouteBack) else Modifier)
                    .transitionInputBlocker(ctx.state, inputBlocked)
                    .tandemEdgeBackGesture(
                        ctx.backStack.size > 1 && !ctx.transactionSheetActive,
                        ctx.navigator::handleBack,
                        ctx.navigator::updateBackGesture,
                    ),
            ) {
                ShellRoute(chrome, entry, Modifier.fillMaxSize().backGestureOutgoing(shell, entry).background(background), true, false)
            }
        }
    }
}

/** Nothing while [covered], for what would otherwise still answer under a full-screen page. */
internal fun Modifier.unless(covered: Boolean): Modifier = if (covered) Modifier else this
