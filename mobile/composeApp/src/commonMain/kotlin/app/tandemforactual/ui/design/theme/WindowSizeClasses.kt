package app.tandemforactual.ui.design.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

/** Material window width classes, measured on the window rather than the device. */
internal enum class WindowWidthClass(
    val minDp: Float,
) {
    COMPACT(minDp = 0f),
    MEDIUM(minDp = 600f),
    EXPANDED(minDp = 840f),
    LARGE(minDp = 1_200f),
    EXTRA_LARGE(minDp = 1_600f),
    ;

    companion object {
        fun of(widthDp: Float): WindowWidthClass = entries.last { widthDp >= it.minDp }
    }
}

/** Material window height classes, measured on the window rather than the device. */
internal enum class WindowHeightClass(
    val minDp: Float,
) {
    COMPACT(minDp = 0f),
    MEDIUM(minDp = 480f),
    EXPANDED(minDp = 900f),
    ;

    companion object {
        fun of(heightDp: Float): WindowHeightClass = entries.last { heightDp >= it.minDp }
    }
}

/** The one description of the window every layout decision reads. */
internal data class WindowSizeInfo(
    val widthDp: Float,
    val heightDp: Float,
) {
    val widthClass = WindowWidthClass.of(widthDp)
    val heightClass = WindowHeightClass.of(heightDp)

    /** The rail needs both width and height; short windows such as landscape phones and cover screens keep the bottom bar. */
    val usesRail = widthClass >= WindowWidthClass.MEDIUM && heightClass >= WindowHeightClass.MEDIUM

    /** Short windows tighten the header and move the add action into it. */
    val compactHeight = heightClass == WindowHeightClass.COMPACT

    /** Editors that fill a phone float as a centred dialog once the window has room around them. */
    val floatsEditors = widthClass >= WindowWidthClass.MEDIUM && heightClass >= WindowHeightClass.MEDIUM

    /** Width left for content beside the navigation. */
    val contentWidthDp = if (usesRail) widthDp - TandemLayout.railWidth.value else widthDp
}

/** A horizontal fold half open like a laptop, in window pixels, with the height of the window it splits. */
data class TabletopFold(
    val top: Float,
    val bottom: Float,
    val windowHeight: Float,
) {
    val belowFold: Float get() = windowHeight - bottom
}

internal val LocalTabletopFold = staticCompositionLocalOf<TabletopFold?> { null }

@Composable
internal fun currentWindowSizeInfo(): WindowSizeInfo {
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current.density
    return remember(size, density) { WindowSizeInfo(size.width / density, size.height / density) }
}

/** A fixed keyboard height in pixels for tests, in place of the window's own inset. */
internal val LocalKeyboardInsetOverride = staticCompositionLocalOf<Int?> { null }

/** How far the keyboard rises into the window, in pixels; 0 while it is down. */
@Composable
internal fun keyboardInsetPx(): Int = LocalKeyboardInsetOverride.current ?: WindowInsets.ime.getBottom(LocalDensity.current)

/** Whether a keyboard is up in a window too short to give it, the page and its header all room. */
@Composable
internal fun keyboardCrampsPage(): Boolean = currentWindowSizeInfo().compactHeight && keyboardInsetPx() > 0
