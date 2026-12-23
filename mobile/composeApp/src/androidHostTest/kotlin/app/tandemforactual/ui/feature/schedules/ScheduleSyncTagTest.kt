package app.tandemforactual.ui.feature.schedules

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.ui.mostUrgentSyncStatus
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleSyncTagTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aWaitingChangeShowsASmallTagUnderTheAmount() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AmountWithSyncTag("-25.00", ListRowOptions(), QUEUED_STATUS)
            }
        }

        composeTestRule.onNodeWithText("-25.00").assertExists()
        composeTestRule.onNodeWithText("Waiting").assertExists()
    }

    @Test
    fun theTagShowsTheChangeThatNeedsAttentionMost() {
        assertNull(mostUrgentSyncStatus(emptyList()))
        assertEquals(QUEUED_STATUS, mostUrgentSyncStatus(listOf(QUEUED_STATUS)))
        assertEquals(UNCERTAIN_STATUS, mostUrgentSyncStatus(listOf(QUEUED_STATUS, UNCERTAIN_STATUS)))
        assertEquals(REJECTED_STATUS, mostUrgentSyncStatus(listOf(UNCERTAIN_STATUS, REJECTED_STATUS, QUEUED_STATUS)))
        assertEquals(CONFLICT_STATUS, mostUrgentSyncStatus(listOf(CONFLICT_STATUS, QUEUED_STATUS)))
    }
}
