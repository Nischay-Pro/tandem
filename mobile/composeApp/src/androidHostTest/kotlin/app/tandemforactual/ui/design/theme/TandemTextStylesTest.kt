package app.tandemforactual.ui.design.theme

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemTextStylesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rolesPairSizeWeightAndLineHeightOverTheThemeFont() {
        lateinit var styles: Map<String, TextStyle>
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                styles =
                    mapOf(
                        "pageTitle" to TandemTextStyles.pageTitle,
                        "sectionTitle" to TandemTextStyles.sectionTitle,
                        "cardTitle" to TandemTextStyles.cardTitle,
                        "title" to TandemTextStyles.title,
                        "rowTitle" to TandemTextStyles.rowTitle,
                        "body" to TandemTextStyles.body,
                        "compactBody" to TandemTextStyles.compactBody,
                        "label" to TandemTextStyles.label,
                        "caption" to TandemTextStyles.caption,
                    )
            }
        }
        composeTestRule.waitForIdle()

        val expected =
            mapOf(
                "pageTitle" to (TandemTypography.pageTitle to FontWeight.Bold),
                "sectionTitle" to (TandemTypography.sectionTitle to FontWeight.SemiBold),
                "cardTitle" to (TandemTypography.cardTitle to FontWeight.SemiBold),
                "title" to (TandemTypography.body to FontWeight.SemiBold),
                "rowTitle" to (TandemTypography.body to FontWeight.Medium),
                "body" to (TandemTypography.body to FontWeight.Normal),
                "compactBody" to (TandemTypography.compactBody to FontWeight.Normal),
                "label" to (TandemTypography.label to FontWeight.SemiBold),
                "caption" to (TandemTypography.caption to FontWeight.Normal),
            )
        expected.forEach { (role, sizeAndWeight) ->
            val style = styles.getValue(role)
            assertEquals(sizeAndWeight.first, style.fontSize, role)
            assertEquals(sizeAndWeight.second, style.fontWeight, role)
            assertNotNull(style.fontFamily, role)
        }
        assertEquals(TandemTypography.headingLineHeight, styles.getValue("pageTitle").lineHeight)
        assertEquals(TandemTypography.bodyLineHeight, styles.getValue("body").lineHeight)
    }

    @Test
    fun iconSizesStepUpEvenly() {
        assertEquals(TandemIconSize.medium - TandemIconSize.small, TandemIconSize.large - TandemIconSize.medium)
    }
}
