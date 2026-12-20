package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.ACCENT_KEY
import app.tandemforactual.ui.core.COLOR_VISION_KEY
import app.tandemforactual.ui.core.HIGH_CONTRAST_KEY
import app.tandemforactual.ui.core.THEME_KEY
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ColorVisionMode
import app.tandemforactual.ui.design.theme.ThemeMode

/** Theme, accent, contrast, and color-vision choices kept on this device. */
internal interface AppearanceSettings {
    var theme: ThemeMode
    var accent: AccentChoice
    var colorVision: ColorVisionMode
    var highContrast: Boolean
}

internal class AppearanceSettingsState : AppearanceSettings {
    override var theme by mutableStateOf(ThemeMode.SYSTEM)
    override var accent by mutableStateOf(AccentChoice.ACTUAL_PURPLE)
    override var colorVision by mutableStateOf(ColorVisionMode.DEFAULT)
    override var highContrast by mutableStateOf(false)
}

internal fun AppearanceSettings.appearancePreferences(): Map<String, String> =
    mapOf(
        THEME_KEY to theme.name,
        ACCENT_KEY to accent.name,
        COLOR_VISION_KEY to colorVision.name,
        HIGH_CONTRAST_KEY to highContrast.toString(),
    )

internal fun AppearanceSettings.restoreAppearanceSettings(saved: Map<String, String>) {
    theme = ThemeMode.entries.firstOrNull { it.name == saved[THEME_KEY] } ?: theme
    accent = AccentChoice.entries.firstOrNull { it.name == saved[ACCENT_KEY] } ?: accent
    colorVision = ColorVisionMode.entries.firstOrNull { it.name == saved[COLOR_VISION_KEY] } ?: colorVision
    highContrast = saved.restoredBoolean(HIGH_CONTRAST_KEY, highContrast)
}
