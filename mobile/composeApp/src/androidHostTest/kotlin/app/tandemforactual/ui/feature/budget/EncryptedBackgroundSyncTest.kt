package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EncryptedBackgroundSyncTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class FlakyStore(
        var value: String?,
        private val canWrite: Boolean,
        private val canClear: Boolean,
    ) : DeviceCredentialStore {
        override fun read(): String? = value

        override fun write(value: String) {
            check(canWrite)
            this.value = value
        }

        override fun clear() {
            check(canClear)
            value = null
        }
    }

    private fun show(
        store: DeviceCredentialStore,
        backgroundSyncEnabled: Boolean,
        widgetAmounts: Boolean = false,
    ): AppState {
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedBudgetEncrypted = true
                encryptedPassword = "secret"
                this.backgroundSyncEnabled = backgroundSyncEnabled
                encryptedWidgetAmounts = widgetAmounts
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalBackgroundBudgetKeyStore provides store) {
                    Column { EncryptedBackgroundSyncToggle(state) }
                }
            }
        }
        return state
    }

    @Test
    fun turningOffStaysOnWhenTheSavedPasswordCannotBeRemoved() {
        val store = FlakyStore("budget-1\nsecret", canWrite = true, canClear = false)
        val state = show(store, backgroundSyncEnabled = true)

        composeTestRule.onNodeWithText("Schedule background sync").performClick()

        composeTestRule.onNodeWithText("Couldn’t remove the saved password from this device, so this stays on. Try again.").assertExists()
        assertTrue(state.backgroundSyncEnabled)
        assertEquals("budget-1\nsecret", store.value)
    }

    @Test
    fun allowingSaysSoWhenThePasswordCannotBeSaved() {
        val state = show(FlakyStore(null, canWrite = false, canClear = true), backgroundSyncEnabled = false)

        composeTestRule.onNodeWithText("Schedule background sync").performClick()
        composeTestRule.onNodeWithText("Allow on this device").performClick()

        composeTestRule.onNodeWithText("Couldn’t save the password on this device, so this stays off. Try again.").assertExists()
        assertFalse(state.backgroundSyncEnabled)
    }

    @Test
    fun allowingKeepsThePasswordAndTurnsBackgroundSyncOn() {
        val store = FlakyStore(null, canWrite = true, canClear = true)
        val state = show(store, backgroundSyncEnabled = false)

        composeTestRule.onNodeWithText("Schedule background sync").performClick()
        composeTestRule.onNodeWithText("Keep it off").assertExists()
        composeTestRule.onNodeWithText("Allow on this device").performClick()

        assertTrue(state.backgroundSyncEnabled)
        assertEquals("budget-1\nsecret", store.value)
    }

    @Test
    fun widgetAmountsAreHiddenWithoutAKeptPassword() {
        show(FlakyStore(null, canWrite = true, canClear = true), backgroundSyncEnabled = false)

        composeTestRule.onNodeWithText("Show amounts in widgets").assertDoesNotExist()
    }

    @Test
    fun widgetAmountsStayOffUntilTurnedOnAfterAllowing() {
        val state = show(FlakyStore(null, canWrite = true, canClear = true), backgroundSyncEnabled = false)

        composeTestRule.onNodeWithText("Schedule background sync").performClick()
        composeTestRule.onNodeWithText("Allow on this device").performClick()

        assertFalse(state.encryptedWidgetAmounts)
        composeTestRule.onNodeWithText("Show amounts in widgets").performClick()
        assertTrue(state.encryptedWidgetAmounts)
    }

    @Test
    fun forgettingThePasswordTurnsWidgetAmountsOff() {
        val state =
            show(FlakyStore("budget-1\nsecret", canWrite = true, canClear = true), backgroundSyncEnabled = true, widgetAmounts = true)

        composeTestRule.onNodeWithText("Schedule background sync").performClick()

        assertFalse(state.encryptedWidgetAmounts)
        composeTestRule.onNodeWithText("Show amounts in widgets").assertDoesNotExist()
    }
}
