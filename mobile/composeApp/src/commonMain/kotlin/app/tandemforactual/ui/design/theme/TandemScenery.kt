package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp as lerpFloat

/** The skies of one year's ride; the last two stand in for winter in the south. */
internal enum class TandemSeason {
    WINTER_DAWN,
    SPRING_MORNING,
    SUMMER_NOON,
    AUTUMN_DUSK,
    WINTER_NIGHT,
    MILD_WINTER,
    SUMMER_NIGHT,
}

/** The colours of an illustrated landscape, and how much of each thing is in its air. Weights are 0..1. */
internal data class TandemScenery(
    val skyTop: Color,
    val skyMiddle: Color,
    val skyHorizon: Color,
    val sun: Color,
    /** Hills from the farthest to the nearest. */
    val farHill: Color,
    val middleHill: Color,
    val nearHill: Color,
    val frontHill: Color,
    val foliage: Color,
    val foliageAlt: Color,
    val trunk: Color,
    val road: Color,
    val roadLine: Color,
    val cloud: Color,
    val snowflake: Color,
    val window: Color,
    /** Whether text over this sky has to be light. */
    val dark: Boolean,
    val sunX: Float,
    val sunY: Float,
    val moon: Float = 0f,
    val stars: Float = 0f,
    val snow: Float = 0f,
    val petals: Float = 0f,
    val leaves: Float = 0f,
    val clouds: Float = 0f,
    val birds: Float = 0f,
    val windows: Float = 0f,
    val pines: Float = 0f,
)

internal fun TandemScenery.blend(
    other: TandemScenery,
    fraction: Float,
): TandemScenery {
    if (fraction <= 0f) return this
    if (fraction >= 1f) return other

    fun mix(
        from: Color,
        to: Color,
    ) = lerp(from, to, fraction)

    fun mix(
        from: Float,
        to: Float,
    ) = lerpFloat(from, to, fraction)

    return TandemScenery(
        skyTop = mix(skyTop, other.skyTop),
        skyMiddle = mix(skyMiddle, other.skyMiddle),
        skyHorizon = mix(skyHorizon, other.skyHorizon),
        sun = mix(sun, other.sun),
        farHill = mix(farHill, other.farHill),
        middleHill = mix(middleHill, other.middleHill),
        nearHill = mix(nearHill, other.nearHill),
        frontHill = mix(frontHill, other.frontHill),
        foliage = mix(foliage, other.foliage),
        foliageAlt = mix(foliageAlt, other.foliageAlt),
        trunk = mix(trunk, other.trunk),
        road = mix(road, other.road),
        roadLine = mix(roadLine, other.roadLine),
        cloud = mix(cloud, other.cloud),
        snowflake = mix(snowflake, other.snowflake),
        window = mix(window, other.window),
        dark = if (fraction < 0.5f) dark else other.dark,
        sunX = mix(sunX, other.sunX),
        sunY = mix(sunY, other.sunY),
        moon = mix(moon, other.moon),
        stars = mix(stars, other.stars),
        snow = mix(snow, other.snow),
        petals = mix(petals, other.petals),
        leaves = mix(leaves, other.leaves),
        clouds = mix(clouds, other.clouds),
        birds = mix(birds, other.birds),
        windows = mix(windows, other.windows),
        pines = mix(pines, other.pines),
    )
}

/** The scenery of [season]. High contrast flattens it to the palette's own flat colours. */
internal fun tandemScenery(
    season: TandemSeason,
    palette: TandemPalette,
): TandemScenery {
    val darkTheme = palette.background.luminanceIsLow()
    val scenery =
        when (season) {
            TandemSeason.WINTER_DAWN -> themed(darkTheme, winterDawnLight, winterDawnDark)
            TandemSeason.SPRING_MORNING -> themed(darkTheme, springLight, springDark)
            TandemSeason.SUMMER_NOON -> themed(darkTheme, summerLight, summerDark)
            TandemSeason.AUTUMN_DUSK -> themed(darkTheme, autumnLight, autumnDark)
            TandemSeason.WINTER_NIGHT -> winterNight
            TandemSeason.MILD_WINTER -> themed(darkTheme, mildWinterLight, mildWinterDark)
            TandemSeason.SUMMER_NIGHT -> summerNight
        }
    return if (palette.highContrast) scenery.flattened(palette, darkTheme) else scenery
}

private fun themed(
    dark: Boolean,
    light: TandemScenery,
    night: TandemScenery,
): TandemScenery = if (dark) night else light

/** The light and the shade that illustrations are tinted with. */
internal val sceneryLight = Color.White
internal val sceneryShade = Color.Black

/** White or black, whichever reads better on [background]. */
internal fun inkOn(background: Color): Color =
    if (wcagContrastRatio(background, sceneryLight) > wcagContrastRatio(background, sceneryShade)) sceneryLight else sceneryShade

private fun Color.luminanceIsLow(): Boolean = inkOn(this) == sceneryLight

private fun TandemScenery.flattened(
    palette: TandemPalette,
    darkTheme: Boolean,
): TandemScenery =
    copy(
        skyTop = palette.background,
        skyMiddle = palette.background,
        skyHorizon = palette.background,
        sun = palette.raised,
        farHill = palette.background,
        middleHill = palette.raised,
        nearHill = palette.raised,
        frontHill = palette.surface,
        foliage = palette.outline,
        foliageAlt = palette.border,
        trunk = palette.outline,
        road = palette.outline,
        roadLine = palette.surface,
        cloud = palette.raised,
        snowflake = palette.outline,
        window = palette.outline,
        dark = darkTheme,
        stars = 0f,
        snow = 0f,
        petals = 0f,
        leaves = 0f,
    )

private val winterDawnLight =
    sceneryOf(
        tandemSceneryWinterDawnLight,
        dark = false,
        sunX = 0.78f,
        sunY = 0.42f,
        snow = 0.6f,
        clouds = 0.4f,
        windows = 0.3f,
        pines = 1f,
    )

private val springLight =
    sceneryOf(
        tandemScenerySpringLight,
        dark = false,
        sunX = 0.82f,
        sunY = 0.24f,
        petals = 0.8f,
        clouds = 1f,
        birds = 1f,
    )

private val summerLight =
    sceneryOf(
        tandemScenerySummerLight,
        dark = false,
        sunX = 0.84f,
        sunY = 0.14f,
        clouds = 0.7f,
        birds = 1f,
    )

private val autumnLight =
    sceneryOf(
        tandemSceneryAutumnLight,
        dark = false,
        sunX = 0.77f,
        sunY = 0.4f,
        leaves = 1f,
        clouds = 0.5f,
        birds = 0.6f,
    )

private val winterDawnDark =
    winterDawnLight.painted(tandemSceneryWinterDawnDark).copy(
        dark = true,
        stars = 0.3f,
    )

private val springDark =
    springLight.painted(tandemScenerySpringDark).copy(
        dark = true,
    )

private val summerDark =
    summerLight.painted(tandemScenerySummerDark).copy(
        dark = true,
    )

private val autumnDark =
    autumnLight.painted(tandemSceneryAutumnDark).copy(
        dark = true,
    )

private val winterNight =
    sceneryOf(
        tandemSceneryWinterNight,
        dark = true,
        sunX = 0.82f,
        sunY = 0.2f,
        moon = 1f,
        stars = 1f,
        snow = 0.8f,
        clouds = 0.15f,
        windows = 1f,
        pines = 1f,
    )

private val mildWinterLight = winterDawnLight.thawed(springLight)

private val mildWinterDark = winterDawnDark.thawed(springDark)

/** A summer night: the winter night's sky, moon, stars and lit windows over green hills. */
private val summerNight =
    winterNight.copy(
        skyMiddle = lerp(winterNight.skyMiddle, summerDark.skyMiddle, NIGHT_WARMTH),
        skyHorizon = lerp(winterNight.skyHorizon, autumnDark.skyHorizon, NIGHT_WARMTH),
        farHill = lerp(winterNight.farHill, summerDark.farHill, FAR_GREEN),
        middleHill = lerp(winterNight.middleHill, summerDark.middleHill, NEAR_GREEN),
        nearHill = lerp(winterNight.nearHill, summerDark.nearHill, NEAR_GREEN),
        frontHill = lerp(winterNight.frontHill, summerDark.frontHill, NEAR_GREEN),
        foliage = summerDark.foliage,
        foliageAlt = summerDark.foliageAlt,
        trunk = summerDark.trunk,
        snow = 0f,
        pines = 0f,
    )

/** A winter without snow: the same cold sky over hills that stay green-grey. */
private fun TandemScenery.thawed(green: TandemScenery): TandemScenery =
    copy(
        farHill = lerp(farHill, green.farHill, FAR_GREEN),
        middleHill = lerp(middleHill, green.middleHill, MILD_GREEN),
        nearHill = lerp(nearHill, green.nearHill, MILD_GREEN),
        frontHill = lerp(frontHill, green.frontHill, MILD_GREEN),
        snow = 0f,
    )

private const val NIGHT_WARMTH = 0.35f
private const val FAR_GREEN = 0.3f
private const val MILD_GREEN = 0.55f
private const val NEAR_GREEN = 0.75f

private fun sceneryOf(
    colors: TandemSceneryColors,
    dark: Boolean,
    sunX: Float,
    sunY: Float,
    moon: Float = 0f,
    stars: Float = 0f,
    snow: Float = 0f,
    petals: Float = 0f,
    leaves: Float = 0f,
    clouds: Float = 0f,
    birds: Float = 0f,
    windows: Float = 0f,
    pines: Float = 0f,
): TandemScenery {
    val (skyTop, skyMiddle, skyHorizon, sun) = colors.sky
    val (farHill, middleHill, nearHill, frontHill) = colors.hills
    val (foliage, foliageAlt, trunk) = colors.plants
    val (road, roadLine) = colors.road
    val (cloud, snowflake, window) = colors.air
    return TandemScenery(
        skyTop = skyTop,
        skyMiddle = skyMiddle,
        skyHorizon = skyHorizon,
        sun = sun,
        farHill = farHill,
        middleHill = middleHill,
        nearHill = nearHill,
        frontHill = frontHill,
        foliage = foliage,
        foliageAlt = foliageAlt,
        trunk = trunk,
        road = road,
        roadLine = roadLine,
        cloud = cloud,
        snowflake = snowflake,
        window = window,
        dark = dark,
        sunX = sunX,
        sunY = sunY,
        moon = moon,
        stars = stars,
        snow = snow,
        petals = petals,
        leaves = leaves,
        clouds = clouds,
        birds = birds,
        windows = windows,
        pines = pines,
    )
}

/** The same season in other colours. */
private fun TandemScenery.painted(colors: TandemSceneryColors): TandemScenery =
    sceneryOf(colors, dark, sunX, sunY, moon, stars, snow, petals, leaves, clouds, birds, windows, pines)

internal var tandemSystemBarsDarkOverride by mutableStateOf<Boolean?>(null)
