@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.Colors
import androidx.compose.material.LocalElevationOverlay
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Typography
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import app.tandemforactual.ui.core.format.AppLanguageController
import app.tandemforactual.ui.core.format.AppLocaleEnvironment
import app.tandemforactual.ui.core.format.LocalAppLanguage
import app.tandemforactual.ui.core.format.appLanguageTag
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.LocalInterfaceMode

private class ThemePolarity(
    var isDark: Boolean,
)

@Composable
internal fun TandemTheme(
    mode: ThemeMode,
    accent: AccentChoice,
    colorVision: ColorVisionMode = ColorVisionMode.DEFAULT,
    reduceMotion: Boolean = false,
    animateThemeChanges: Boolean = true,
    language: AppLanguageController? = null,
    interfaceMode: InterfaceMode = InterfaceMode.MINIMAL,
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemIsDark = isSystemInDarkTheme()
    val dark = isDarkTheme(mode, systemIsDark)
    val palette = tandemPaletteFor(mode, systemIsDark, accent, colorVision, highContrast)
    val previousDarkMode = remember { ThemePolarity(dark) }
    // Keep text and surfaces from crossing through low-contrast colors when the mode polarity flips.
    val canAnimatePalette = animateThemeChanges && previousDarkMode.isDark == dark
    SideEffect { previousDarkMode.isDark = dark }

    // Enter and leave high contrast immediately and keep its palette exact during changes.
    val animatedPalette =
        key(highContrast) {
            if (highContrast) palette else animatedTandemPalette(palette, instant = reduceMotion || !canAnimatePalette)
        }

    CompositionLocalProvider(
        LocalInterfaceMode provides interfaceMode,
        LocalTandemPalette provides animatedPalette,
        LocalReduceMotion provides reduceMotion,
        LocalKeypadFold provides remember { KeypadFold() },
    ) {
        val interFamily = tandemInterFamily()
        val materialTypography = remember(interFamily) { tandemTypography(interFamily) }
        val materialColors = tandemMaterialColors(dark, animatedPalette)
        val flatContent: @Composable () -> Unit = {
            CompositionLocalProvider(LocalElevationOverlay provides null) { ProvidePersonScroll(content) }
        }
        if (language == null) {
            MaterialTheme(colors = materialColors, typography = materialTypography, content = flatContent)
        } else {
            AppLocaleEnvironment(appLanguageTag(language.current)) {
                CompositionLocalProvider(LocalAppLanguage provides language) {
                    MaterialTheme(colors = materialColors, typography = materialTypography, content = flatContent)
                }
            }
        }
    }
}

/** The palette a theme change animates from and to, with one shared progress for every color. */
private class PaletteTransition(
    palette: TandemPalette,
) {
    var from by mutableStateOf(palette)
    var to by mutableStateOf(palette)
    val progress = Animatable(1f)

    fun current(): TandemPalette {
        val fraction = progress.value
        return if (fraction >= 1f) to else from.lerpTo(to, fraction)
    }
}

@Composable
private fun animatedTandemPalette(
    palette: TandemPalette,
    instant: Boolean,
): TandemPalette {
    val transition = remember { PaletteTransition(palette) }
    LaunchedEffect(palette) {
        if (palette == transition.to) return@LaunchedEffect
        transition.from = transition.current()
        transition.to = palette
        if (instant) {
            transition.progress.snapTo(1f)
        } else {
            transition.progress.snapTo(0f)
            transition.progress.animateTo(1f, tandemMotionSpec<Float>(reduceMotion = false, durationMillis = TandemMotion.COLOR_MILLIS))
        }
    }
    val current = transition.current()
    return if (current.categories == palette.categories) current else current.copy(categories = palette.categories)
}

internal fun TandemPalette.lerpTo(
    target: TandemPalette,
    fraction: Float,
): TandemPalette {
    fun mix(
        start: Color,
        stop: Color,
    ) = lerp(start, stop, fraction)

    return TandemPalette(
        background = mix(background, target.background),
        surface = mix(surface, target.surface),
        raised = mix(raised, target.raised),
        border = mix(border, target.border),
        outline = mix(outline, target.outline),
        text = mix(text, target.text),
        muted = mix(muted, target.muted),
        accent = mix(accent, target.accent),
        accentContent = mix(accentContent, target.accentContent),
        accentSurface = mix(accentSurface, target.accentSurface),
        positive = mix(positive, target.positive),
        syncing = mix(syncing, target.syncing),
        warning = mix(warning, target.warning),
        attention = mix(attention, target.attention),
        negative = mix(negative, target.negative),
        negativeContent = mix(negativeContent, target.negativeContent),
        approve = mix(approve, target.approve),
        approveContent = mix(approveContent, target.approveContent),
        decline = mix(decline, target.decline),
        declineContent = mix(declineContent, target.declineContent),
        scrim = mix(scrim, target.scrim),
        categories = target.categories,
    )
}

private fun tandemMaterialColors(
    dark: Boolean,
    animatedPalette: TandemPalette,
): Colors =
    if (dark) {
        darkColors(
            primary = animatedPalette.accent,
            primaryVariant = animatedPalette.accent,
            secondary = animatedPalette.accent,
            secondaryVariant = animatedPalette.accent,
            background = animatedPalette.background,
            surface = animatedPalette.raised,
            error = animatedPalette.negative,
            onPrimary = animatedPalette.accentContent,
            onSecondary = animatedPalette.accentContent,
            onBackground = animatedPalette.text,
            onSurface = animatedPalette.text,
            onError = animatedPalette.negativeContent,
        )
    } else {
        lightColors(
            primary = animatedPalette.accent,
            primaryVariant = animatedPalette.accent,
            secondary = animatedPalette.accent,
            secondaryVariant = animatedPalette.accent,
            background = animatedPalette.background,
            surface = animatedPalette.raised,
            error = animatedPalette.negative,
            onPrimary = animatedPalette.accentContent,
            onSecondary = animatedPalette.accentContent,
            onBackground = animatedPalette.text,
            onSurface = animatedPalette.text,
            onError = animatedPalette.negativeContent,
        )
    }

private fun tandemTypography(family: FontFamily): Typography {
    val typography = Typography(defaultFontFamily = family)
    return typography.copy(body1 = typography.body1.copy(lineHeight = TandemTypography.textLineHeight))
}
