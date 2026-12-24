package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleFormDiscardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var discarded = 0

    private fun draft() = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = IS_OPERATOR))

    private fun show(draft: ScheduleEditDraft) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val close = rememberDiscardChangesGuard(draft.hasChanges) { discarded += 1 }
                Column { BasicText("Close form", Modifier.clickable(onClick = close)) }
            }
        }
    }

    @Test
    fun anUntouchedFormClosesWithoutAsking() {
        val form = draft()
        assertFalse(form.hasChanges)
        show(form)
        composeTestRule.onNodeWithText("Close form").performClick()
        assertEquals(1, discarded)
        composeTestRule.onNodeWithText("Discard changes?").assertDoesNotExist()
    }

    @Test
    fun aChangedFormAsksBeforeClosing() {
        val form = draft()
        form.nameDraft = "Rent"
        assertTrue(form.hasChanges)
        show(form)
        composeTestRule.onNodeWithText("Close form").performClick()
        assertEquals(0, discarded)
        composeTestRule.onNodeWithText("Discard changes?").assertExists()
    }

    @Test
    fun anAmountJustTypedCountsAsAChange() {
        val form = draft()
        form.amountDraft = "0.15"
        assertTrue(form.hasChanges)
    }
}
