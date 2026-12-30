package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class YearReviewShareSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = assertPictureWholeAndControlsReachable(textScale = 1f)

    @Test
    @Config(qualifiers = PHONE)
    fun phoneWithLargeText() = assertPictureWholeAndControlsReachable(textScale = 2f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun landscape() = assertPictureWholeAndControlsReachable(textScale = 1f)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun landscapeWithLargeText() = assertPictureWholeAndControlsReachable(textScale = 2f)

    @Test
    @Config(qualifiers = FLIP_COVER)
    fun flipCover() = assertPictureWholeAndControlsReachable(textScale = 1f)

    @Test
    @Config(qualifiers = FLIP_COVER)
    fun flipCoverWithLargeText() = assertPictureWholeAndControlsReachable(textScale = 2f)

    @Test
    @Config(qualifiers = UNFOLDED)
    fun unfolded() = assertPictureWholeAndControlsReachable(textScale = 1f)

    @Test
    @Config(qualifiers = UNFOLDED)
    fun unfoldedWithLargeText() = assertPictureWholeAndControlsReachable(textScale = 2f)

    private fun assertPictureWholeAndControlsReachable(textScale: Float) {
        RuntimeEnvironment.setFontScale(textScale)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                YearReviewShareSheet(AppState(), report(), onDismiss = {})
            }
        }
        composeTestRule.waitForIdle()

        val picture = composeTestRule.onNodeWithText("My year of budgeting", substring = true)
        picture.assertIsDisplayed()
        val bounds = picture.fetchSemanticsNode().boundsInRoot
        assertEquals(PICTURE_SHAPE, bounds.width / bounds.height, SHAPE_TOLERANCE)
        assertTrue(bounds.width >= SMALLEST_PICTURE, "the picture is tiny: $bounds")

        listOf("Christmas", "Share picture", "Share link").forEach {
            val control = composeTestRule.onNodeWithText(it)
            if (runCatching { control.assertIsDisplayed() }.isFailure) control.performScrollTo()
            control.assertIsDisplayed()
        }
    }

    private fun report() =
        YearReviewFigures(
            year = 2026,
            throughDate = "2026-12-31",
            incomeMinor = 0,
            spendingMinor = 0,
            purchaseCount = 380,
            purchaseDayCount = 239,
            months = emptyList(),
            categories = emptyList(),
            allCategorySpending = emptyList(),
            categoryPurchaseCounts = emptyList(),
            debtBalanceReductionMinor = null,
            payees = emptyList(),
            largestPurchases = emptyList(),
            smallestPurchase = null,
            mostExpensiveDay = null,
            leastExpensiveDay = null,
            weekdayPurchaseCounts = emptyList(),
            busiestDay = null,
            previousYear = null,
            netWorthChangeMinor = null,
            accountClassChanges = emptyList(),
            unconvertedTransactionCurrencies = emptySet(),
            missingRateCurrencies = emptySet(),
        )

    private companion object {
        const val PHONE = "w411dp-h891dp-xxhdpi"
        const val LANDSCAPE = "w915dp-h411dp-land-xxhdpi"
        const val FLIP_COVER = "w361dp-h399dp-xxhdpi"
        const val UNFOLDED = "w852dp-h883dp-xhdpi"
        const val SMALLEST_PICTURE = 120f
        const val PICTURE_SHAPE = 400f / 560f
        const val SHAPE_TOLERANCE = 0.02f
    }
}
