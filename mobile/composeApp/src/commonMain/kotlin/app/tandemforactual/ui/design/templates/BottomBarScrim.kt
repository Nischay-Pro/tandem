@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette

internal const val BOTTOM_BAR_SCRIM_TAG = "bottom-bar-scrim"

/**
 * A bar floating over the foot of a scrolling page. The page fades into its background just above the bar and stays
 * hidden down to the window's edge, so nothing shows behind the system gesture line. The scrim takes no touches.
 */
@Composable
internal fun ScrimmedBottomBar(
    insets: WindowInsets,
    modifier: Modifier = Modifier,
    bar: @Composable () -> Unit,
) {
    val background = tandemPalette.background
    Box(modifier) {
        Spacer(
            Modifier
                .matchParentSize()
                .testTag(BOTTOM_BAR_SCRIM_TAG)
                .drawBehind {
                    val fadeAbove = TandemSpacing.medium.toPx()
                    drawRect(
                        Brush.verticalGradient(
                            listOf(background.copy(alpha = 0f), background),
                            startY = -fadeAbove,
                            endY = TandemSpacing.small.toPx(),
                        ),
                        topLeft = Offset(0f, -fadeAbove),
                        size = Size(size.width, size.height + fadeAbove),
                    )
                },
        )
        Box(
            Modifier.fillMaxWidth().windowInsetsPadding(insets),
            contentAlignment = Alignment.BottomCenter,
        ) { bar() }
    }
}
