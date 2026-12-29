@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

internal enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    PURE_BLACK,
}

internal enum class ColorVisionMode {
    DEFAULT,
    RED_GREEN,
    BLUE_YELLOW,
    COMPLETE,
}

internal val TANDEM_BADGE_OUTLINE_WIDTH = 1.dp

private val actualPurpleAccentLight = Color(0xFF7047E8)
private val actualPurpleAccentDark = Color(0xFFB9A8FF)

private val clarityAccentLight = Color(0xFF176B4B)
private val clarityAccentDark = Color(0xFF76DDA6)

private val warmAccentLight = Color(0xFFA84D2A)
private val warmAccentDark = Color(0xFFFFB98B)

private val tealAccentLight = Color(0xFF006C70)
private val tealAccentDark = Color(0xFF54D7CE)

private val blueAccentLight = Color(0xFF0055A4)
private val blueAccentDark = Color(0xFF85C1FF)

private val violetAccentLight = Color(0xFF6941A5)
private val violetAccentDark = Color(0xFFC6AAFF)

private val amberAccentLight = Color(0xFF8A4C00)
private val amberAccentDark = Color(0xFFFFD08A)

private val roseAccentLight = Color(0xFFB22650)
private val roseAccentDark = Color(0xFFFFABC1)

/** The colours of one scene of the illustrated landscape, each list in the order its name reads. */
internal class TandemSceneryColors(
    val sky: List<Color>,
    val hills: List<Color>,
    val plants: List<Color>,
    val road: List<Color>,
    val air: List<Color>,
)

internal val tandemSceneryWinterDawnLight =
    TandemSceneryColors(
        sky = listOf(Color(0xFFCBD6F4), Color(0xFFEADCEE), Color(0xFFFFD8C0), Color(0xFFFFB27D)),
        hills = listOf(Color(0xFFD9D6EC), Color(0xFFB7BEE0), Color(0xFFD9E2F4), Color(0xFFF2F5FD)),
        plants = listOf(Color(0xFF4F7276), Color(0xFF779AA0), Color(0xFF6A5666)),
        road = listOf(Color(0xFF8D89A8), Color(0xFFFFFFFF)),
        air = listOf(Color(0xCCFFFFFF), Color(0xFFFFFFFF), Color(0xFFFFC56E)),
    )

internal val tandemScenerySpringLight =
    TandemSceneryColors(
        sky = listOf(Color(0xFFC0E2F8), Color(0xFFDDF1F3), Color(0xFFF6F8E2), Color(0xFFFFD66B)),
        hills = listOf(Color(0xFFCBE7DC), Color(0xFFA6D6B4), Color(0xFF86C58B), Color(0xFF65AC6B)),
        plants = listOf(Color(0xFFF2A3C2), Color(0xFF4F9158), Color(0xFF75564A)),
        road = listOf(Color(0xFFCDB899), Color(0xFFFFF8E8)),
        air = listOf(Color(0xE6FFFFFF), Color(0xFFF7B9D0), Color(0xFFFFC56E)),
    )

internal val tandemScenerySummerLight =
    TandemSceneryColors(
        sky = listOf(Color(0xFFA6D6F5), Color(0xFFCFEAFB), Color(0xFFFFF2D2), Color(0xFFFFC83D)),
        hills = listOf(Color(0xFFBFE0D2), Color(0xFF94CC93), Color(0xFFC3C766), Color(0xFF5B9E52)),
        plants = listOf(Color(0xFF3B8448), Color(0xFF6CA947), Color(0xFF6E5138)),
        road = listOf(Color(0xFFD9C398), Color(0xFFFFF6DF)),
        air = listOf(Color(0xF2FFFFFF), Color(0xFFFFFFFF), Color(0xFFFFC56E)),
    )

internal val tandemSceneryAutumnLight =
    TandemSceneryColors(
        sky = listOf(Color(0xFFE9C7E0), Color(0xFFF9D5BC), Color(0xFFFFE0A6), Color(0xFFFF8A45)),
        hills = listOf(Color(0xFFEBC0AC), Color(0xFFDB9871), Color(0xFFC97B49), Color(0xFFA75F39)),
        plants = listOf(Color(0xFFD65A27), Color(0xFFECA638), Color(0xFF65402F)),
        road = listOf(Color(0xFFEACB9E), Color(0xFFFFF1DA)),
        air = listOf(Color(0x99FFF1E8), Color(0xFFD9662B), Color(0xFFFFC56E)),
    )

internal val tandemSceneryWinterDawnDark =
    TandemSceneryColors(
        sky = listOf(Color(0xFF15132D), Color(0xFF33254B), Color(0xFF74465F), Color(0xFFD97F62)),
        hills = listOf(Color(0xFF453760), Color(0xFF352C52), Color(0xFF4B4872), Color(0xFF605F8A)),
        plants = listOf(Color(0xFF1F3B46), Color(0xFF34545E), Color(0xFF241C2C)),
        road = listOf(Color(0xFF2A2744), Color(0xFF9895BC)),
        air = listOf(Color(0x33C9B8E0), Color(0xFFDCE4FF), Color(0xFFFFC56E)),
    )

internal val tandemScenerySpringDark =
    TandemSceneryColors(
        sky = listOf(Color(0xFF0B2032), Color(0xFF163A4A), Color(0xFF2F5B55), Color(0xFFCBAA5C)),
        hills = listOf(Color(0xFF23494A), Color(0xFF1D3F38), Color(0xFF214B37), Color(0xFF193B2B)),
        plants = listOf(Color(0xFF8C5873), Color(0xFF2F6241), Color(0xFF2B211D)),
        road = listOf(Color(0xFF4F4636), Color(0xFFA89C80)),
        air = listOf(Color(0x2EBFDCE8), Color(0xFFD98FAF), Color(0xFFFFC56E)),
    )

internal val tandemScenerySummerDark =
    TandemSceneryColors(
        sky = listOf(Color(0xFF0A193A), Color(0xFF14325C), Color(0xFF2D5877), Color(0xFFD8B354)),
        hills = listOf(Color(0xFF21455E), Color(0xFF1B4047), Color(0xFF3A4A2A), Color(0xFF1C3A27)),
        plants = listOf(Color(0xFF24603A), Color(0xFF3E6A2E), Color(0xFF2A2018)),
        road = listOf(Color(0xFF574A30), Color(0xFFB8A878)),
        air = listOf(Color(0x2EC4DCF5), Color(0xFFFFFFFF), Color(0xFFFFC56E)),
    )

internal val tandemSceneryAutumnDark =
    TandemSceneryColors(
        sky = listOf(Color(0xFF1E1231), Color(0xFF45203D), Color(0xFF803F30), Color(0xFFE0713A)),
        hills = listOf(Color(0xFF572C39), Color(0xFF46222A), Color(0xFF592F20), Color(0xFF3D1F17)),
        plants = listOf(Color(0xFF9C4320), Color(0xFFA87427), Color(0xFF241410)),
        road = listOf(Color(0xFF6B4A38), Color(0xFFC09A74)),
        air = listOf(Color(0x29FFC8B0), Color(0xFFCF6A2E), Color(0xFFFFC56E)),
    )

internal val tandemSceneryWinterNight =
    TandemSceneryColors(
        sky = listOf(Color(0xFF070B24), Color(0xFF131E48), Color(0xFF2D3C6C), Color(0xFFF6EFD6)),
        hills = listOf(Color(0xFF27345F), Color(0xFF1C2850), Color(0xFF34456F), Color(0xFF4A5B87)),
        plants = listOf(Color(0xFF12293A), Color(0xFF2B475C), Color(0xFF151326)),
        road = listOf(Color(0xFF1B2144), Color(0xFF8D99C4)),
        air = listOf(Color(0x1FB8C4F0), Color(0xFFEAF0FF), Color(0xFFFFD27A)),
    )

/** Decorative art keeps its natural colours in every theme. */
internal object TandemIllustrationColors {
    val ceramic = Color(0xFF3D8FD1)
    val ceramicLight = Color(0xFFA8D4F2)
    val ceramicShade = Color(0xFF2A6AA3)
    val coffee = Color(0xFF6F4324)
    val tea = Color(0xFFD9852B)
    val steam = Color(0xFF9EAABA)
    val kraft = Color(0xFFD19A5B)
    val kraftLight = Color(0xFFE8BE85)
    val kraftShade = Color(0xFFA9743C)
    val red = Color(0xFFE0524A)
    val redShade = Color(0xFFB03A38)
    val green = Color(0xFF4E9E4A)
    val wall = Color(0xFFFFDC9C)
    val wallShade = Color(0xFFE0AE62)
    val wood = Color(0xFF8A5A34)
    val glass = Color(0xFF7CC4E8)
    val cream = Color(0xFFFFF1CF)
    val metal = Color(0xFF5B6575)
    val blank = Color(0xFFD5DCE6)
    val gold = Color(0xFFF5BC2C)
    val goldShade = Color(0xFFAD750B)
    val goldShine = Color(0xFFFFE08A)
    val bun = Color(0xFFEBAA4A)
    val bunLight = Color(0xFFF9D089)
    val bunShade = Color(0xFFB87324)
    val sausage = Color(0xFFDB5A52)
    val sausageShade = Color(0xFFA83B39)
    val sausageShine = Color(0xFFF4A093)
    val mustard = Color(0xFFFFD428)
}

/** The bicycle and its riders, the same in every season. */
internal object TandemBicycle {
    val lineOnLight = Color(0xFF241F38)
    val lineOnDark = Color(0xFFF4F1FF)
    val scarf = Color(0xFFE5484D)
    val basket = Color(0xFFB0773F)
    val bread = Color(0xFFF2C37B)
    val greens = Color(0xFF5B9E52)
    val face = Color(0xFFD99A72)
}

internal enum class AccentChoice(
    val lightColor: Color,
    val darkColor: Color,
) {
    ACTUAL_PURPLE(actualPurpleAccentLight, actualPurpleAccentDark),
    CLARITY(clarityAccentLight, clarityAccentDark),
    WARM(warmAccentLight, warmAccentDark),
    TEAL(tealAccentLight, tealAccentDark),
    BLUE(blueAccentLight, blueAccentDark),
    VIOLET(violetAccentLight, violetAccentDark),
    AMBER(amberAccentLight, amberAccentDark),
    ROSE(roseAccentLight, roseAccentDark),
}

internal fun AccentChoice.colorFor(isDark: Boolean): Color = if (isDark) darkColor else lightColor

internal val TandemBrandPurple = Color(0xFF805AD5)

/** QR code colours: dark modules on a light ground in every theme, since scanners read that most reliably. */
internal object TandemQrColors {
    val modules = Color(0xFF000000)
    val background = Color(0xFFFFFFFF)
}

internal object TandemLayout {
    val readableContentWidth = 720.dp
    val setupContentWidth = 560.dp
    val railWidth = 80.dp
    val listPaneWidth = 360.dp
    val wideListPaneWidth = 420.dp
    val minDetailPaneWidth = 340.dp
    val editorDialogWidth = 560.dp
    val editorDialogMaxHeight = 880.dp
    val minMainPaneWidth = 400.dp
    val listRowMinHeight = 64.dp
    val compactListRowMinHeight = 56.dp
    val listRowHorizontalInset = TandemSpacing.large
    val listRowVerticalInset = TandemSpacing.small
    val compactListRowVerticalInset = TandemSpacing.extraSmall + TandemSpacing.xxSmall
    val listRowGap = TandemSpacing.medium
    val insetDividerStart = 64.dp
    val listRowLeadingSize = 44.dp
    val rowBadgeSize = 18.dp
    val rowDotSize = 14.dp
    val compactListRowLeadingSize = 36.dp
    val listRowIconSize = 30.dp
    val compactListRowIconSize = 24.dp
    val listRowLogoSize = 32.dp
    val compactListRowLogoSize = 28.dp
    val listRowFlagSize = 26.dp
    val compactListRowFlagSize = 22.dp
    val radioSize = TandemIconSize.medium
    val radioRingWidth = 2.dp
    val radioDotSize = 10.dp
    val dashboardContentWidth = 1_360.dp
    val dashboardMinColumnWidth = 320.dp
}

internal val LocalTandemPalette =
    staticCompositionLocalOf { tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.ACTUAL_PURPLE) }

private data class TandemStatusColors(
    val positive: Color,
    val syncing: Color,
    val warning: Color,
    val attention: Color,
    val negative: Color,
    val approve: Color,
    val decline: Color,
)

private val attentionDark = Color(0xFFFF9F43)
private val attentionLight = Color(0xFFCC5500)

private val darkStatusColors =
    TandemStatusColors(
        positive = Color(0xFF4FD1C5),
        syncing = Color(0xFF8AB4F8),
        warning = Color(0xFFF5CE6E),
        attention = attentionDark,
        negative = Color(0xFFFF8A65),
        approve = Color(0xFF3FB950),
        decline = Color(0xFFFF7B72),
    )

private val lightStatusColors =
    TandemStatusColors(
        positive = Color(0xFF00696E),
        syncing = Color(0xFF2F57C4),
        warning = Color(0xFF704800),
        attention = attentionLight,
        negative = Color(0xFFC42B1C),
        approve = Color(0xFF1A7F37),
        decline = Color(0xFFCF222E),
    )

private val redGreenDarkStatusColors =
    TandemStatusColors(
        positive = Color(0xFF56B4E9),
        syncing = Color(0xFFCC99FF),
        warning = Color(0xFFF0E442),
        attention = attentionDark,
        negative = Color(0xFFFF8C42),
        approve = Color(0xFF4DBEEE),
        decline = Color(0xFFFF8038),
    )

private val redGreenLightStatusColors =
    TandemStatusColors(
        positive = Color(0xFF00669E),
        syncing = Color(0xFF6E44B8),
        warning = Color(0xFF7A5800),
        attention = attentionLight,
        negative = Color(0xFFB33A00),
        approve = Color(0xFF005F9E),
        decline = Color(0xFFB83200),
    )

private val blueYellowDarkStatusColors =
    TandemStatusColors(
        positive = Color(0xFF3ED5C4),
        syncing = Color(0xFFB4A0FF),
        warning = Color(0xFFFFD0A0),
        attention = attentionDark,
        negative = Color(0xFFFF6B7A),
        approve = Color(0xFF33C9B8),
        decline = Color(0xFFFF7A88),
    )

private val blueYellowLightStatusColors =
    TandemStatusColors(
        positive = Color(0xFF006F6F),
        syncing = Color(0xFF4F4A6A),
        warning = Color(0xFF8A4B38),
        attention = attentionLight,
        negative = Color(0xFFC41E3A),
        approve = Color(0xFF006666),
        decline = Color(0xFFB81D38),
    )

private val completeDarkStatusColors =
    TandemStatusColors(
        positive = Color(0xFFEBEEF2),
        syncing = Color(0xFFB8C0CC),
        warning = Color(0xFFFFFFFF),
        attention = Color(0xFFFFFFFF),
        negative = Color(0xFF9FA7B3),
        approve = Color(0xFFF1F5F9),
        decline = Color(0xFFA2ACB9),
    )

private val completeLightStatusColors =
    TandemStatusColors(
        positive = Color(0xFF0F172A),
        syncing = Color(0xFF3E4856),
        warning = Color(0xFF262F3D),
        attention = Color(0xFF262F3D),
        negative = Color(0xFF59606C),
        approve = Color(0xFF0F172A),
        decline = Color(0xFF556275),
    )

private val darkCategoryColors =
    listOf(
        Color(0xFFA491FE),
        Color(0xFF7CC24A),
        Color(0xFFF16BCA),
        Color(0xFFE0A02E),
        Color(0xFF519EFD),
        Color(0xFFC9A77C),
        Color(0xFFD178F7),
        Color(0xFF6EB3B2),
    )

private val lightCategoryColors =
    listOf(
        Color(0xFF7853E1),
        Color(0xFF478809),
        Color(0xFFBC3099),
        Color(0xFF9E6A00),
        Color(0xFF2474CF),
        Color(0xFF8A6A4A),
        Color(0xFFA041C5),
        Color(0xFF3F8F8F),
    )

private val redGreenDarkCategoryColors =
    listOf(
        Color(0xFF56B4E9),
        Color(0xFFE69F00),
        Color(0xFFCC79A7),
        Color(0xFFF0E442),
        Color(0xFF7AA2F7),
        Color(0xFFD55E00),
        Color(0xFFA991F7),
        Color(0xFF67D4CF),
    )

private val redGreenLightCategoryColors =
    listOf(
        Color(0xFF0072B2),
        Color(0xFFB86E00),
        Color(0xFFA63A7C),
        Color(0xFF7A6A00),
        Color(0xFF3B5FC0),
        Color(0xFFC04500),
        Color(0xFF6B4BB5),
        Color(0xFF007A78),
    )

private val blueYellowDarkCategoryColors =
    listOf(
        Color(0xFF3ED5C4),
        Color(0xFFFF6B7A),
        Color(0xFFC4C4C4),
        Color(0xFFE68A6E),
        Color(0xFF5CC4A8),
        Color(0xFFFF8FB1),
        Color(0xFF9EC4D4),
        Color(0xFFB86B82),
    )

private val blueYellowLightCategoryColors =
    listOf(
        Color(0xFF007373),
        Color(0xFFC42E4C),
        Color(0xFF595959),
        Color(0xFFB54A2A),
        Color(0xFF2A8570),
        Color(0xFFAD2C6A),
        Color(0xFF4A6F82),
        Color(0xFF8F3D56),
    )

private val completeDarkCategoryColors =
    listOf(
        Color(0xFFF9FAFB),
        Color(0xFF8B93A0),
        Color(0xFFE5E7EB),
        Color(0xFF7D8591),
        Color(0xFFCBD5E1),
        Color(0xFF98A0AD),
        Color(0xFFBEC6D2),
        Color(0xFF848C98),
    )

private val completeLightCategoryColors =
    listOf(
        Color(0xFF0F172A),
        Color(0xFF808792),
        Color(0xFF262E3A),
        Color(0xFF828994),
        Color(0xFF414A58),
        Color(0xFF747B86),
        Color(0xFF58616E),
        Color(0xFF2F3744),
    )

internal val LocalReduceMotion = staticCompositionLocalOf { false }

private const val WCAG_LUMINANCE_FLARE = 0.05f

internal fun wcagContrastRatio(
    foreground: Color,
    background: Color,
): Float {
    val (lighter, darker) = listOf(foreground.luminance(), background.luminance()).sortedDescending()
    return (lighter + WCAG_LUMINANCE_FLARE) / (darker + WCAG_LUMINANCE_FLARE)
}

internal fun isDarkTheme(
    mode: ThemeMode,
    systemIsDark: Boolean,
): Boolean = mode == ThemeMode.DARK || mode == ThemeMode.PURE_BLACK || (mode == ThemeMode.SYSTEM && systemIsDark)

private val statusColorsByVision =
    mapOf(
        ColorVisionMode.DEFAULT to (lightStatusColors to darkStatusColors),
        ColorVisionMode.RED_GREEN to (redGreenLightStatusColors to redGreenDarkStatusColors),
        ColorVisionMode.BLUE_YELLOW to (blueYellowLightStatusColors to blueYellowDarkStatusColors),
        ColorVisionMode.COMPLETE to (completeLightStatusColors to completeDarkStatusColors),
    )

private val categoryColorsByVision =
    mapOf(
        ColorVisionMode.DEFAULT to (lightCategoryColors to darkCategoryColors),
        ColorVisionMode.RED_GREEN to (redGreenLightCategoryColors to redGreenDarkCategoryColors),
        ColorVisionMode.BLUE_YELLOW to (blueYellowLightCategoryColors to blueYellowDarkCategoryColors),
        ColorVisionMode.COMPLETE to (completeLightCategoryColors to completeDarkCategoryColors),
    )

internal fun tandemPaletteFor(
    mode: ThemeMode,
    systemIsDark: Boolean,
    accent: AccentChoice,
    colorVision: ColorVisionMode = ColorVisionMode.DEFAULT,
    highContrast: Boolean = false,
): TandemPalette {
    val dark = isDarkTheme(mode, systemIsDark)
    val black = mode == ThemeMode.PURE_BLACK
    val baseSurfaces = tandemSurfaceColors(accent, dark).let { if (black) it.onPureBlack() else it }
    val surfaces = if (highContrast) baseSurfaces.withHighContrast(dark) else baseSurfaces
    val contrastForeground = if (dark) Color.White else Color.Black
    val baseAccent = accent.colorFor(dark)
    val selectedAccent = if (highContrast) contrastForeground.copy(alpha = 0.55f).compositeOver(baseAccent) else baseAccent
    val accentSurfaceAlpha =
        if (highContrast && dark) {
            0.08f
        } else if (dark) {
            0.16f
        } else {
            0.10f
        }
    val statusPair = statusColorsByVision.getValue(colorVision)
    val status = if (dark) statusPair.second else statusPair.first
    val categoryPair = categoryColorsByVision.getValue(colorVision)
    val categories = if (dark) categoryPair.second else categoryPair.first
    return TandemPalette(
        background = surfaces.background,
        surface = surfaces.surface,
        raised = surfaces.raised,
        border = surfaces.border,
        outline = surfaces.outline,
        text = surfaces.text,
        muted = surfaces.muted,
        accent = selectedAccent,
        accentContent = if (highContrast) (if (dark) Color.Black else Color.White) else readableContentOn(selectedAccent),
        accentSurface = selectedAccent.copy(alpha = accentSurfaceAlpha).compositeOver(surfaces.surface),
        positive = status.positive,
        syncing = status.syncing,
        warning = status.warning,
        attention = status.attention,
        negative = status.negative,
        negativeContent = readableContentOn(status.negative),
        approve = status.approve,
        approveContent = readableContentOn(status.approve),
        decline = status.decline,
        declineContent = readableContentOn(status.decline),
        scrim = Color.Black,
        categories = categories,
        highContrast = highContrast,
    )
}

private fun readableContentOn(background: Color): Color {
    val darkContent = Color(0xFF111827)
    val lightContent = Color.White
    return if (wcagContrastRatio(darkContent, background) >= wcagContrastRatio(lightContent, background)) darkContent else lightContent
}

private val highContrastPage = Color(0xFFE1E3EB)
private val highContrastTile = Color(0xFFD6DAE5)
private val highContrastCardDark = Color(0xFF191B22)
private val highContrastTileDark = Color(0xFF343743)
private val highContrastMutedDark = Color(0xFFE0E0E0)
private val highContrastMutedLight = Color(0xFF303030)
private val highContrastBoundaryDark = Color(0xFFB5B5B5)
private val highContrastBoundaryLight = Color(0xFF494949)

private data class TandemSurfaceColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val border: Color,
    val outline: Color,
    val text: Color,
    val muted: Color,
) {
    /** Keep page, card and icon fills visually distinct even without a saturated accent. */
    fun withHighContrast(dark: Boolean): TandemSurfaceColors =
        copy(
            background = if (dark) Color.Black else highContrastPage,
            surface = if (dark) highContrastCardDark else Color.White,
            raised = if (dark) highContrastTileDark else highContrastTile,
            text = if (dark) Color.White else Color.Black,
            muted = if (dark) highContrastMutedDark else highContrastMutedLight,
            border = if (dark) highContrastBoundaryDark else highContrastBoundaryLight,
            outline = if (dark) highContrastBoundaryDark else highContrastBoundaryLight,
        )
}

private val pureBlackSurface = Color(0xFF101116)
private val pureBlackRaised = Color(0xFF1B1D25)
private val pureBlackBorder = Color(0xFF30313C)
private val pureBlackOutline = Color(0xFF6A6978)

private fun TandemSurfaceColors.onPureBlack(): TandemSurfaceColors =
    copy(
        background = Color.Black,
        surface = pureBlackSurface,
        raised = pureBlackRaised,
        border = pureBlackBorder,
        outline = pureBlackOutline,
    )

private val clarityDarkSurfaces =
    TandemSurfaceColors(
        background = Color(0xFF09180F),
        surface = Color(0xFF11251A),
        raised = Color(0xFF1A3324),
        border = Color(0xFF2D4A38),
        outline = Color(0xFF657F6D),
        text = Color(0xFFEEF8F0),
        muted = Color(0xFFB6CCBA),
    )

private val clarityLightSurfaces =
    TandemSurfaceColors(
        background = Color(0xFFF3F8F4),
        surface = Color.White,
        raised = Color(0xFFF7FBF8),
        border = Color(0xFFDCE8DF),
        outline = Color(0xFF819086),
        text = Color(0xFF19251D),
        muted = Color(0xFF526358),
    )

private val warmDarkSurfaces =
    TandemSurfaceColors(
        background = Color(0xFF1A100B),
        surface = Color(0xFF291A12),
        raised = Color(0xFF39251B),
        border = Color(0xFF543A2B),
        outline = Color(0xFF8A6F5E),
        text = Color(0xFFFFF3EA),
        muted = Color(0xFFE3C6B0),
    )

private val warmLightSurfaces =
    TandemSurfaceColors(
        background = Color(0xFFFBF5F0),
        surface = Color.White,
        raised = Color(0xFFFFF9F5),
        border = Color(0xFFEBDDD2),
        outline = Color(0xFF9A897E),
        text = Color(0xFF2E251F),
        muted = Color(0xFF69564B),
    )

private val defaultDarkSurfaces =
    TandemSurfaceColors(
        background = Color(0xFF100F19),
        surface = Color(0xFF171622),
        raised = Color(0xFF211F31),
        border = Color(0xFF39364E),
        outline = Color(0xFF6E6B81),
        text = Color(0xFFF6F3FF),
        muted = Color(0xFFC2BDD2),
    )

private val defaultLightSurfaces =
    TandemSurfaceColors(
        background = Color(0xFFF6F4FC),
        surface = Color.White,
        raised = Color(0xFFFAF9FF),
        border = Color(0xFFE2DFF0),
        outline = Color(0xFF8D899D),
        text = Color(0xFF1E1B2B),
        muted = Color(0xFF5B576D),
    )

private fun tandemSurfaceColors(
    accent: AccentChoice,
    isDark: Boolean,
): TandemSurfaceColors =
    when {
        accent == AccentChoice.CLARITY && isDark -> clarityDarkSurfaces
        accent == AccentChoice.CLARITY -> clarityLightSurfaces
        accent == AccentChoice.WARM && isDark -> warmDarkSurfaces
        accent == AccentChoice.WARM -> warmLightSurfaces
        isDark -> defaultDarkSurfaces
        else -> defaultLightSurfaces
    }

internal val tandemPalette: TandemPalette
    @Composable get() = LocalTandemPalette.current

internal val tandemReduceMotion: Boolean
    @Composable get() = LocalReduceMotion.current

@Composable
@Suppress("ktlint:standard:function-naming")
internal expect fun TandemSystemBars(isDark: Boolean)

@Composable
@Suppress("ktlint:standard:function-naming")
internal expect fun TandemBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
    onBackProgress: (progress: Float, direction: Float) -> Unit,
)

@Composable
@Suppress("ktlint:standard:function-naming")
internal expect fun SystemReduceMotionEnabled(): Boolean

internal expect fun Modifier.tandemEdgeBackGesture(
    enabled: Boolean,
    onBack: () -> Unit,
    onBackProgress: (progress: Float, direction: Float) -> Unit,
): Modifier
