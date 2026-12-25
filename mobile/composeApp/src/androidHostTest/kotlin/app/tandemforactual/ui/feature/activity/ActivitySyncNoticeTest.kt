package app.tandemforactual.ui.feature.activity

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivitySyncNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var pending = 0
    private var review = 0

    private fun show(
        waiting: Int,
        needsReview: Int = 0,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivitySyncNotice(waiting, needsReview, onPending = { pending++ }, onReview = { review++ })
            }
        }
    }

    @Test
    fun aWaitingBudgetChangeIsCountedWithoutAnyTransaction() {
        show(waiting = 3)

        composeTestRule.onNodeWithText("3 changes waiting to sync").performClick()
        assertEquals(1 to 0, pending to review)
    }

    @Test
    fun oneChangeUsesTheSingularText() {
        show(waiting = 1)

        composeTestRule.onNodeWithText("1 change waiting to sync").assertExists()
    }

    @Test
    fun changesNeedingReviewOpenTheSyncCenter() {
        show(waiting = 2, needsReview = 1)

        composeTestRule.onNodeWithText("1 change needs review").performClick()
        assertEquals(0 to 1, pending to review)
    }

    @Test
    fun nothingWaitingShowsNoNotice() {
        show(waiting = 0)

        composeTestRule.onNodeWithText("0 changes waiting to sync").assertDoesNotExist()
    }
}
