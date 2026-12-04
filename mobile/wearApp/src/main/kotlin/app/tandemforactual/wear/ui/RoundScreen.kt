package app.tandemforactual.wear.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

private val SAFE_INSET_FRACTION = (1f - 1f / sqrt(2f)) / 2f

/** How far in from each side content must sit for its corners to stay inside a round screen. */
fun roundSafeInset(
    screenWidth: Dp,
    isRound: Boolean,
): Dp = if (isRound) screenWidth * SAFE_INSET_FRACTION else 0.dp

/** The extra side inset, beyond the list's own padding, that keeps a row inside a round screen. */
@Composable
fun roundScreenInset(contentPadding: PaddingValues): Dp {
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val width = with(LocalDensity.current) { windowWidth.toDp() }
    val needed = roundSafeInset(width, LocalConfiguration.current.isScreenRound)
    return (needed - contentPadding.calculateLeftPadding(LayoutDirection.Ltr)).coerceAtLeast(0.dp)
}
