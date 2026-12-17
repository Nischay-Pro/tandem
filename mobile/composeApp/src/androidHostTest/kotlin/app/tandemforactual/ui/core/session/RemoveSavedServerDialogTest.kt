package app.tandemforactual.ui.core.session

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.SavedServerSections
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RemoveSavedServerDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun removingAServerFinishesAfterTheDialogCloses() {
        val rig = SavedServerRig(newDatabase())
        runBlocking { rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()) }
        assertEquals(listOf(SECOND_SERVER), rig.session.savedServers.map { it.serverUrl })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SavedServerSections(rig.session) { _, _ -> }
            }
        }

        composeTestRule.onNodeWithText("Remove server").performClick()
        composeTestRule.onNodeWithText("Remove").performClick()

        composeTestRule.onNodeWithText("Remove second.example.test?").assertDoesNotExist()
        composeTestRule.waitUntil(5_000) { rig.session.savedServers.isEmpty() }
    }
}
