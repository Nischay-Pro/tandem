package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.shell.ExtensionSyncTopNotice
import app.tandemforactual.ui.app.shell.showsTopNotice
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.RecoveryKeyRequest
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.SetupExtensionSyncCard
import app.tandemforactual.ui.feature.onboarding.SetupRecoveryKeyMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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

    private val state = AppState().apply { selectedBudgetId = "budget-1" }
    private val session =
        TandemMobileSession(TandemApiClient(), null, { 0L }).apply {
            serverVersions = ServerVersions("26.11.0", "2026.12.4")
            serverVersionsServer = SERVER
        }

    private fun showNotice(
        status: PlanningSyncStatus,
        onMainScreen: Boolean = true,
    ) {
        session.planning.syncStatus = status
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ExtensionSyncTopNotice(state, session, navigation, "$SERVER/", onMainScreen)
            }
        }
    }

    @Test
    fun aDeviceThatNeedsTheRecoveryKeyIsSentToScanIt() {
        showNotice(PlanningSyncStatus.NEEDS_RECOVERY_KEY)
        composeTestRule.onNodeWithText(TITLE).assertExists()
        composeTestRule.onNodeWithText("Scan QR code").performClick()
        assertEquals(AppRoute.PLANNING_RECOVERY_KEY, openedRoute)
        assertEquals(RecoveryKeyRequest.SCAN, state.recoveryKeyRequest)
        assertEquals(setOf(KEY), state.extensionSyncAnswered)
    }

    @Test
    fun aDeviceThatNeedsTheRecoveryKeyCanTypeItInstead() {
        showNotice(PlanningSyncStatus.NEEDS_RECOVERY_KEY)
        composeTestRule.onNodeWithText("Enter recovery key").performClick()
        assertEquals(AppRoute.PLANNING_RECOVERY_KEY, openedRoute)
        assertEquals(RecoveryKeyRequest.ENTER, state.recoveryKeyRequest)
    }

    @Test
    fun theNeedsKeyNoticeShowsEvenAfterTheOfferWasAnswered() {
        state.extensionSyncAnswered = setOf(KEY)
        showNotice(PlanningSyncStatus.NEEDS_RECOVERY_KEY)
        composeTestRule.onNodeWithText(TITLE).assertExists()
        composeTestRule.onNodeWithText("Scan QR code").assertExists()
    }

    @Test
    fun theNeedsKeyNoticeStaysOffForEncryptedBudgetsAndOtherWaysToSync() {
        state.selectedBudgetEncrypted = true
        state.encryptedPassword = "secret"
        showNotice(PlanningSyncStatus.NEEDS_RECOVERY_KEY)
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
        composeTestRule.runOnIdle {
            state.selectedBudgetEncrypted = false
            state.planningSyncBackend = PlanningSyncBackend.WEBDAV
        }
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun notNowPutsTheNoticeOffForThisBudgetWithoutOpeningAnything() {
        showNotice(PlanningSyncStatus.NEEDS_RECOVERY_KEY)
        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()
        assertNull(openedRoute)
        assertEquals(setOf(KEY), state.extensionSyncAnswered)
        assertEquals(setOf("budget-1"), state.recoveryKeyNoticeSnoozed)
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun someoneAlreadySyncingIsNeverAskedAndTheServerIsSettled() {
        showNotice(PlanningSyncStatus.SYNCED)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
        assertEquals(setOf(KEY), state.extensionSyncAnswered)
    }

    @Test
    fun nothingShowsOrSettlesAwayFromTheMainScreens() {
        showNotice(PlanningSyncStatus.SYNCED, onMainScreen = false)
        composeTestRule.waitForIdle()
        assertEquals(emptySet(), state.extensionSyncAnswered)
        session.planning.syncStatus = PlanningSyncStatus.NEEDS_RECOVERY_KEY
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
    }

    @Test
    fun theNoticeStaysOffForms() {
        assertTrue(showsTopNotice(AppRoute.HOME, InterfaceMode.MINIMAL, workspaceActive = false, transactionSheetActive = false))
        assertFalse(showsTopNotice(AppRoute.HOME, InterfaceMode.MINIMAL, workspaceActive = false, transactionSheetActive = true))
        assertFalse(
            showsTopNotice(AppRoute.SYNC_PREFERENCES, InterfaceMode.MINIMAL, workspaceActive = false, transactionSheetActive = false),
        )
        assertTrue(showsTopNotice(AppRoute.SYNC_PREFERENCES, InterfaceMode.MINIMAL, workspaceActive = true, transactionSheetActive = false))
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
    fun setupShowsNothingWithoutTheServiceAndOffersScanningOrTypingTheKeyWhenNeeded() {
        var request: RecoveryKeyRequest? = null
        var needsKey by mutableStateOf(false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SetupExtensionSyncCard(offered = false) {}
                SetupRecoveryKeyMessage(needsKey) { request = it }
            }
        }
        composeTestRule.onNodeWithText(TITLE).assertDoesNotExist()
        composeTestRule.onNodeWithText("Enter recovery key").assertDoesNotExist()
        needsKey = true
        composeTestRule.onNodeWithText("Scan QR code").performClick()
        assertEquals(RecoveryKeyRequest.SCAN, request)
        composeTestRule.onNodeWithText("Enter recovery key").performClick()
        assertEquals(RecoveryKeyRequest.ENTER, request)
    }

    private companion object {
        const val SERVER = "https://budget.example"
        const val KEY = "budget.example"
        const val TITLE = "Tandem Extension Sync found on your server"
    }
}
