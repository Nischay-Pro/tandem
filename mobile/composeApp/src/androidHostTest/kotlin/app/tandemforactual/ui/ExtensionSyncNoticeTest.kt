package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.app.shell.extensionSyncNotice
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.TopNoticeHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.SetupExtensionSyncCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExtensionSyncNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var openedRoute: AppRoute? = null

    private val navigation =
        AppNavigation(
            open = { openedRoute = it },
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun showNotice(state: AppState) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = SERVER !in state.extensionSyncAnswered
                TopNoticeHost(if (shown) extensionSyncNotice(state, navigation, "$SERVER/") else null)
            }
        }
    }

    @Test
    fun setUpOpensSyncPreferencesAndSettlesTheServer() {
        val state = AppState()
        showNotice(state)
        composeTestRule.onNodeWithText("Tandem Extension Sync found on your server").assertExists()
        composeTestRule.onNodeWithText("Set it up to sync planning details across your devices.").assertExists()
        composeTestRule.onNodeWithText("Set up").performClick()
        assertEquals(AppRoute.SYNC_PREFERENCES, openedRoute)
        assertEquals(setOf(SERVER), state.extensionSyncAnswered)
        assertEquals(PlanningSyncBackend.GATEWAY, state.planningSyncBackend)
        composeTestRule.onNodeWithText("Tandem Extension Sync found on your server").assertDoesNotExist()
    }

    @Test
    fun notNowDismissesWithoutOpeningAnything() {
        val state = AppState()
        showNotice(state)
        composeTestRule.onNodeWithText("Not now").performClick()
        assertNull(openedRoute)
        assertEquals(setOf(SERVER), state.extensionSyncAnswered)
        composeTestRule.onNodeWithText("Tandem Extension Sync found on your server").assertDoesNotExist()
    }

    @Test
    fun setupAnswersChooseTheBackend() {
        var answer: PlanningSyncBackend? = null
        var offered by mutableStateOf(true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SetupExtensionSyncCard(offered) {
                    answer = it
                    offered = false
                }
            }
        }
        composeTestRule.onNodeWithText("Turn on").performClick()
        assertEquals(PlanningSyncBackend.GATEWAY, answer)
        composeTestRule.onNodeWithText("Turn on").assertDoesNotExist()
        offered = true
        composeTestRule.onNodeWithText("Skip").performClick()
        assertEquals(PlanningSyncBackend.OFF, answer)
    }

    @Test
    fun setupShowsNothingWithoutTheService() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SetupExtensionSyncCard(offered = false) {}
            }
        }
        composeTestRule.onNodeWithText("Tandem Extension Sync found on your server").assertDoesNotExist()
    }

    private companion object {
        const val SERVER = "https://budget.example"
    }
}
