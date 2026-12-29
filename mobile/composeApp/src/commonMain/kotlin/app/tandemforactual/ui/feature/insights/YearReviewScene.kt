@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.tandemforactual.ui.design.theme.LocalTandemPalette
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.design.theme.inkOn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemScenery
import app.tandemforactual.ui.design.theme.wcagContrastRatio

/** The mood of a page in Year in review. */
internal enum class YearReviewTone { BOLD, ACCENT, POSITIVE, WARM, CALM }

/** The colours of one page. Everything drawn on the page uses these, not the palette. */
internal data class YearReviewSceneColors(
    val background: Color,
    val content: Color,
    val secondary: Color,
    val highlight: Color,
    val hill: Color,
    val distantHill: Color,
    /** A raised surface on this page, such as a ticket or a tile. */
    val card: Color,
    val road: Color,
    val roadLine: Color,
    /** The season the page is in, for drawing its plants. */
    val scenery: TandemScenery,
)

internal val LocalYearReviewScene = compositionLocalOf<YearReviewSceneColors?> { null }

internal val yearReviewScene: YearReviewSceneColors
    @Composable
    get() =
        LocalYearReviewScene.current
            ?: yearReviewSceneColors(
                tandemPalette,
                YearReviewTone.CALM,
                tandemScenery(TandemSeason.SUMMER_NOON, tandemPalette),
            )

/** Everything a page's text may sit on. */
internal fun TandemScenery.textBackgrounds(palette: TandemPalette): List<Color> =
    listOf(skyTop, skyMiddle, skyHorizon, farHill, palette.surface)

/** [palette] has to be the light or dark one [scenery] asks for. */
internal fun yearReviewSceneColors(
    palette: TandemPalette,
    tone: YearReviewTone,
    scenery: TandemScenery,
): YearReviewSceneColors {
    val backgrounds = scenery.textBackgrounds(palette)
    val tint =
        when (tone) {
            YearReviewTone.POSITIVE -> palette.positive
            YearReviewTone.WARM -> palette.attention
            else -> palette.accent
        }
    return YearReviewSceneColors(
        background = scenery.skyMiddle,
        content = readableOn(palette.text, backgrounds, palette.text),
        secondary = readableOn(lerp(palette.muted, palette.text, SECONDARY_STRENGTH), backgrounds, palette.text),
        highlight = readableOn(tint, backgrounds, palette.text),
        hill = scenery.nearHill,
        distantHill = scenery.farHill,
        card = palette.surface,
        road = scenery.road,
        roadLine = scenery.roadLine,
        scenery = scenery,
    )
}

/** The palette shared parts see on a page, so their text stays readable over its sky. */
internal fun yearReviewPagePalette(
    palette: TandemPalette,
    colors: YearReviewSceneColors,
    scenery: TandemScenery,
): TandemPalette {
    val backgrounds = scenery.textBackgrounds(palette)

    fun readable(color: Color) = readableOn(color, backgrounds, palette.text)
    return palette.copy(
        background = colors.background,
        text = colors.content,
        muted = colors.secondary,
        accent = readable(palette.accent),
        positive = readable(palette.positive),
        negative = readable(palette.negative),
        warning = readable(palette.warning),
    )
}

/** Surfaces tinted by the sky instead of the app's flat ones, with the main button as bright as the text. */
@Composable
internal fun YearReviewGlass(content: @Composable () -> Unit) {
    val scene = yearReviewScene
    val palette = tandemPalette
    val glass = lerp(scene.background, scene.content, GLASS)
    val edge = lerp(glass, scene.content, GLASS_EDGE)
    CompositionLocalProvider(
        LocalTandemPalette provides
            palette.copy(
                surface = glass,
                raised = glass,
                accentSurface = lerp(glass, scene.content, GLASS),
                outline = edge,
                border = edge,
                muted = readableOn(scene.secondary, listOf(glass), scene.content),
                accent = scene.content,
                accentContent = scene.background,
            ),
        LocalYearReviewScene provides scene.copy(card = glass),
        content = content,
    )
}

/** [color], moved toward [toward] only as far as it takes to read on all [backgrounds]. */
internal fun readableOn(
    color: Color,
    backgrounds: List<Color>,
    toward: Color,
): Color {
    fun reads(candidate: Color) = backgrounds.all { wcagContrastRatio(candidate, it) >= TEXT_CONTRAST }
    val extreme = inkOn(backgrounds.first())
    return (0..CONTRAST_STEPS)
        .asSequence()
        .map { lerp(color, toward, it / CONTRAST_STEPS.toFloat()) }
        .plus((1..CONTRAST_STEPS).asSequence().map { lerp(toward, extreme, it / CONTRAST_STEPS.toFloat()) })
        .firstOrNull(::reads) ?: extreme
}

private const val TEXT_CONTRAST = 4.5f
private const val CONTRAST_STEPS = 10
private const val SECONDARY_STRENGTH = 0.35f
private const val GLASS = 0.12f
private const val GLASS_EDGE = 0.25f
