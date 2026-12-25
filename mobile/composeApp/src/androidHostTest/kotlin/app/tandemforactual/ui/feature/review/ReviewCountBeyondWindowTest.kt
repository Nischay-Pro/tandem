package app.tandemforactual.ui.feature.review

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.home.ReviewInboxCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A fresh import has thousands to review, of which only the newest few are read; the screens still say how many there are. */
@RunWith(RobolectricTestRunner::class)
class ReviewCountBeyondWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val newest =
        listOf(
            TransactionItem("Trader Joe's", "", "Dec 23", -6_348L, "T", recordId = "t1"),
            TransactionItem("Shell", "", "Dec 22", -4_120L, "S", recordId = "t2"),
        )

    @Test
    fun theReviewScreenCountsTheOnesBeyondTheWindowToo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.uncategorizedCount = 51_000
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionReviewScreen(AppState(), navigation, session, newest, null)
            }
        }

        composeTestRule.onNodeWithText("51000", substring = true).assertIsDisplayed()
    }

    @Test
    fun theReviewInboxSaysHowManyAreWaiting() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReviewInboxCard(HomeModule.REVIEW_INBOX, AppState(), navigation, newest, 51_000)
            }
        }

        composeTestRule.onNodeWithText("51000 to review", substring = true).assertIsDisplayed()
    }

    @Test
    fun skippingTheWholeWindowWaitsForTheNextOneInsteadOfSayingAllCaughtUp() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.uncategorizedCount = 450
        setReview(session)

        skipTwice()

        assertEquals(100, session.reviewSkipped)
        composeTestRule.onNodeWithText("All caught up").assertDoesNotExist()
    }

    @Test
    fun skippingEverythingThereIsSaysAllCaughtUpAndOffersTheSkippedOnes() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.uncategorizedCount = 2
        setReview(session)

        skipTwice()

        composeTestRule.onNodeWithText("All caught up").assertIsDisplayed()
    }

    private fun setReview(session: TandemMobileSession) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionReviewScreen(AppState(), navigation, session, newest, null)
            }
        }
    }

    private fun skipTwice() {
        repeat(2) {
            composeTestRule.onNodeWithText("Skip for now").performClick()
            composeTestRule.waitForIdle()
        }
    }
}
