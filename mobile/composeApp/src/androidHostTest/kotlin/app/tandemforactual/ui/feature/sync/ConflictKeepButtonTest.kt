package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class ConflictKeepButtonTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var choice by mutableStateOf<Boolean?>(null)
    private var kept: Boolean? = null

    private fun show(deleting: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ConflictKeepButton("op-1", deleting, choice, enabled = choice != null) { kept = it }
            }
        }
    }

    @Test
    fun nothingIsChosenAtFirstSoTheButtonWaits() {
        show(deleting = false)
        composeTestRule.onNodeWithText("Choose the version to keep.").assertExists()
        composeTestRule.onNodeWithText("Keep this version").assertIsNotEnabled()
    }

    @Test
    fun keepingThisDeviceAsksBeforeReplacingActual() {
        show(deleting = false)
        choice = true
        composeTestRule.onNodeWithText("Keep this version").assertIsEnabled().performClick()
        composeTestRule.onNodeWithText("Replace Actual’s version?").assertExists()
        assertNull(kept)
        composeTestRule.onNodeWithText("Replace").performClick()
        assertEquals(true, kept)
    }

    @Test
    fun keepingADeletionSaysSoAndAsksFirst() {
        show(deleting = true)
        choice = true
        composeTestRule.onNodeWithText("Keeping this removes the transaction from Actual.").assertExists()
        composeTestRule.onNodeWithText("Delete transaction").performClick()
        composeTestRule.onNodeWithText("Delete transaction?").assertExists()
        composeTestRule.onNodeWithText("Keep reviewing").performClick()
        composeTestRule.onNodeWithText("Delete transaction?").assertDoesNotExist()
        assertNull(kept)
    }

    @Test
    fun keepingActualStillAsksBeforeDiscardingTheEdit() {
        show(deleting = true)
        choice = false
        composeTestRule.onNodeWithText("Keep this version").performClick()
        composeTestRule.onNodeWithText("Discard your edit?").assertExists()
        composeTestRule.onNodeWithText("Discard edit").performClick()
        assertEquals(false, kept)
    }
}
