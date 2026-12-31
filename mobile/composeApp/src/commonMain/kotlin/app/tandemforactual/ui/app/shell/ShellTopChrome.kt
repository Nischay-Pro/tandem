@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.LocalListPaneFraction
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.routeContentStateKey
import app.tandemforactual.ui.core.state.shouldRenderRouteHeader
import app.tandemforactual.ui.core.state.shouldRenderStandaloneRouteHeader
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.auth.needsEncryptedBudgetUnlock

/** The status bar strip and the stationary header above the routes, tinted once the page under them scrolls. */
@Composable
internal fun ShellTopChrome(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    val route = ctx.shellRouteEntry.route
    val showsHeader = !layout.workspaceActive && shouldRenderRouteHeader(route, layout.tabShellRoute != null)
    val headerEntry =
        when {
            showsHeader -> chrome.headerEntry(layout.shellHeaderRoute)
            !layout.workspaceActive && showsStandaloneHeader(route) -> ctx.shellRouteEntry
            else -> null
        }
    Column(
        Modifier
            .fillMaxWidth()
            .scrolledHeaderSurface(headerEntry != null && chrome.isScrolled(headerEntry), hairline = showsHeader)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsHeader) {
            AnimatedContent(
                targetState = layout.shellHeaderRoute,
                transitionSpec = {
                    fadeIn(
                        tween(
                            TandemMotion.TAB_TRANSITION_MILLIS,
                            delayMillis = TandemMotion.TAB_EXIT_MILLIS,
                            easing = TandemMotion.emphasizedEasing,
                        ),
                    ) togetherWith fadeOut(tween(TandemMotion.TAB_EXIT_MILLIS, easing = TandemMotion.exitEasing))
                },
                label = "tandem-header-transition",
            ) { headerRoute -> if (!needsEncryptedBudgetUnlock(ctx.state, headerRoute)) ShellHeader(chrome, headerRoute) }
        }
    }
}

internal fun showsStandaloneHeader(route: AppRoute): Boolean =
    shouldRenderStandaloneRouteHeader(route) && route != AppRoute.WELCOME && route != AppRoute.STARTUP

private fun ShellChromeState.headerEntry(headerRoute: AppRoute): AppRouteEntry? =
    listOfNotNull(ctx.shell.backPreviewRoute, ctx.transactionSheetBaseEntry, ctx.shellRouteEntry).firstOrNull { it.route == headerRoute }

internal fun ShellChromeState.isScrolled(entry: AppRouteEntry): Boolean =
    ctx.shell.scrolledRoutes[routeContentStateKey(entry, ctx.state.selectedBudgetId)] == true

/** Fills the header with the surface colour, over a hairline, while the page under it is scrolled. */
@Composable
internal fun Modifier.scrolledHeaderSurface(
    scrolled: Boolean,
    hairline: Boolean,
): Modifier {
    val palette = tandemPalette
    val shown =
        animateFloatAsState(
            targetValue = if (scrolled) 1f else 0f,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
            label = "header-scrolled",
        )
    return drawBehind {
        val amount = shown.value
        if (amount > 0f) {
            drawRect(palette.surface.copy(alpha = palette.surface.alpha * amount))
            if (hairline) {
                val stroke = HeaderHairline.toPx()
                drawRect(
                    palette.border.copy(alpha = palette.border.alpha * amount),
                    topLeft = Offset(0f, size.height - stroke),
                    size = Size(size.width, stroke),
                )
            }
        }
    }
}

private val HeaderHairline = 1.dp

/** Everything under the header, clear of the side system bars and cutout that the header's own surface runs under. */
@Composable
internal fun ColumnScope.ShellBelowTopChrome(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    Column(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        ShellTopNotice(chrome, layout)
        StayingNotices(chrome.ctx)
        CompositionLocalProvider(LocalListPaneFraction provides chrome.ctx.state.listPaneFractionState) {
            ShellRouteArea(chrome, layout)
        }
    }
}
