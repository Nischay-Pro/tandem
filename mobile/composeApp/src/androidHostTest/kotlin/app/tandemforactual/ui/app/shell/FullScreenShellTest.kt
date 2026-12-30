@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.platform.AppPresence
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.WorkspaceLayout
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FullScreenShellTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val home = AppRouteEntry(AppRoute.HOME, 1)
    private val review = AppRouteEntry(AppRoute.YEAR_REVIEW, 2)
    private val form = AppRouteEntry(AppRoute.NEW_TRANSACTION, 3)

    @Test
    fun theShellStaysOnTheTabUnderYearInReview() {
        assertEquals(home, listOf(home, review).entryUnderFullScreen(review))
        assertEquals(home, listOf(home, review, form).entryUnderFullScreen(review))
    }

    @Test
    fun otherPagesAreTheShellsOwn() {
        assertNull(listOf(home, form).entryUnderFullScreen(home))
        AppRoute.entries.filter { it != AppRoute.YEAR_REVIEW }.forEach {
            val page = AppRouteEntry(it, 4)
            assertNull(listOf(home, page).entryUnderFullScreen(page))
        }
    }

    @Test
    fun theBottomBarStaysBehindTheNewTransactionSheetAndUnderYearInReview() {
        val sheet = shell(home, form)
        val story = shell(home, review)

        composeTestRule.setContent {
            sheet.Check()
            story.Check()
        }
        composeTestRule.waitForIdle()

        assertTrue(sheet.barShown)
        assertNull(sheet.fullScreen)
        assertTrue(story.barShown)
        assertEquals(review, story.fullScreen)
        assertEquals(home, story.shellEntry)
    }

    private fun shell(vararg entries: AppRouteEntry) = Shell(entries.toList())

    private class Shell(
        private val entries: List<AppRouteEntry>,
    ) {
        var barShown = false
        var fullScreen: AppRouteEntry? = null
        var shellEntry: AppRouteEntry? = null

        @Composable
        fun Check() {
            val shell =
                AppShellState(
                    remember { entries.toMutableStateList() },
                    remember { mutableStateOf(10L) },
                    remember { mutableStateOf("") },
                    remember { mutableStateOf(false) },
                )
            val state = remember { AppState() }
            val ctx =
                ShellContext(
                    testShellEnvironment(),
                    state,
                    shell,
                    BudgetScopedShellState(),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    ShellNavigator(shell, state, rememberCoroutineScope(), true),
                    rememberSaveableStateHolder(),
                    LocalUriHandler.current,
                    TandemHaptics(LocalHapticFeedback.current, enabled = false),
                )
            val chrome =
                ShellChromeState(ctx, currentWindowSizeInfo(), MainCloudStatus.OFFLINE, remember { mutableStateOf(0L) })
            val tab = AppRoute.HOME
            barShown = chrome.bottomBarShown(ShellLayout(tab, tab, WorkspaceLayout.SINGLE, false, emptyList(), false, false))
            fullScreen = ctx.fullScreenEntry
            shellEntry = ctx.shellRouteEntry
        }
    }
}

internal fun testShellEnvironment(database: TandemDatabase? = null) =
    ShellEnvironment(
        deviceName = "test",
        database = database,
        deviceCredentialStore = null,
        nowEpochMillis = { 0L },
        allowInsecurePrivateNetwork = false,
        onBackgroundSyncSettingsChanged = null,
        onSystemAppearanceChanged = null,
        onRequestNotificationPermission = null,
        onOpenNotificationSettings = null,
        notificationPermissionEnabled = null,
        onToggleNotificationPermission = null,
        onStartupComplete = null,
        appResumeEvents = emptyFlow(),
        presence = AppPresence(),
        networkRestoredEvents = emptyFlow(),
        deviceAuthenticator = null,
        encryptedBudgetVault = null,
        currentNetwork = MutableStateFlow(null),
        crashReports = null,
        onShareText = null,
        windowHinge = MutableStateFlow(null),
        screenshotScript = null,
        actualBudgetFiles = null,
        planningKeyStore = null,
        postLocalAlert = null,
    )
