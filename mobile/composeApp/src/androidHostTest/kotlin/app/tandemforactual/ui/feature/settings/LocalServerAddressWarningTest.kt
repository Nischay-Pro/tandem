package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalServerAddressWarningTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val state = AppState()

    @AfterTest
    fun close() = database.close()

    private fun save(address: String) {
        val session = TandemMobileSession(TandemApiClient(allowInsecurePrivateNetwork = true), database, { 1_000L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                LocalServerAddressScreen(state, session, navigation)
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(address)
        composeTestRule.onNodeWithText("Save and check").performClick()
    }

    private fun awaitText(text: String) {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun anHttpAddressIsSavedOnlyAfterTheWarningIsAccepted() {
        save("http://192.168.1.10:5006")
        awaitText("Use an unencrypted address?")
        awaitText("people nearby could read your sign-in")
        awaitText("A device made to imitate it could still receive your sign-in.")
        awaitText("An https:// address with a certificate avoids this.")
        composeTestRule.onNodeWithText("Use anyway").performClick()
        composeTestRule.waitUntil(5_000) { state.localServerUrl == "http://192.168.1.10:5006" }
        composeTestRule.onAllNodesWithText("Use an unencrypted address?").assertCountEquals(0)
    }

    @Test
    fun cancellingTheWarningSavesNothing() {
        save("http://192.168.1.10:5006")
        awaitText("Use an unencrypted address?")
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Use an unencrypted address?").assertCountEquals(0)
        assertEquals("", state.localServerUrl)
    }

    @Test
    fun anHttpsAddressIsSavedWithoutTheWarning() {
        save("https://192.168.1.10:5006")
        composeTestRule.waitUntil(5_000) { state.localServerUrl == "https://192.168.1.10:5006" }
        composeTestRule.onAllNodesWithText("Use an unencrypted address?").assertCountEquals(0)
    }
}
