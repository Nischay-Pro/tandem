@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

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

internal object TandemTypography {
    val indicator = 9.sp
    val micro = 10.sp
    val caption = 11.sp
    val label = 12.sp
    val compactBody = 13.sp
    val body = 14.sp
    val action = 15.sp
    val periodTitle = 17.sp
    val cardTitle = 18.sp
    val sectionTitle = 20.sp
    val keypadNumber = 22.sp
    val pageTitle = 24.sp
    val heroTitle = 28.sp
    val setupBrandWordmark = 21.sp
    val welcomeWordmark = 48.sp
    val welcomeWordmarkLineHeight = 52.sp
    val setupHeadline = 32.sp
    val amount = 32.sp
    val amountField = 40.sp
    val microLineHeight = 13.sp
    val tightLineHeight = 14.sp
    val compactLineHeight = 17.sp
    val textLineHeight = 1.4.em
    val bodyLineHeight = 20.sp
    val actionLineHeight = 22.sp
    val largeInputLineHeight = 38.sp
    val headingLineHeight = 29.sp
    val setupHeadlineLineHeight = 38.sp
    val amountLineHeight = 36.sp
    val amountFieldLineHeight = 48.sp
    val captionLetterSpacing = 0.2.sp
    val eyebrowLetterSpacing = 1.sp
    val splashLetterSpacing = 3.sp
}

internal object TandemShapes {
    val small = 6.dp
    val control = 12.dp
    val medium = 16.dp
    val large = 20.dp
    val capsule = 28.dp
    val pill = 999.dp
}

internal object TandemIconSize {
    val small = 16.dp
    val medium = 20.dp
    val large = 24.dp
}

internal val TandemBrandPurple = Color(0xFF805AD5)

/** QR code colours: dark modules on a light ground in every theme, since scanners read that most reliably. */
internal object TandemQrColors {
    val modules = Color(0xFF000000)
    val background = Color(0xFFFFFFFF)
}

internal object TandemSpacing {
    val xxSmall = 2.dp
    val extraSmall = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val extraLarge = 24.dp
    val screen = 20.dp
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

internal data class TandemPalette(
    val background: Color,
    val surface: Color,
    val raised: Color,
    /** Low contrast separators and decorative card edges. */
    val border: Color,
    /** Higher contrast boundaries for controls where the edge carries meaning. */
    val outline: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentContent: Color,
    val accentSurface: Color,
    val positive: Color,
    val syncing: Color,
    val warning: Color,
    /** A dot for something waiting. Not for text: it only has to stand out against what's behind it. */
    val attention: Color,
    val negative: Color,
    val negativeContent: Color,
    /** Accepting a choice, such as swiping a transaction in review to categorize it. */
    val approve: Color,
    val approveContent: Color,
    /** Turning one down, such as swiping a transaction in review to skip it. */
    val decline: Color,
    val declineContent: Color,
    /** The dimmed backdrop behind sheets and dialogs, drawn at its own alpha. */
    val scrim: Color,
    val categories: List<Color>,
    val highContrast: Boolean = false,
)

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
