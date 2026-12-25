@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.about.LocalDataScreen
import app.tandemforactual.ui.feature.budget.BudgetPreferencesScreen
import app.tandemforactual.ui.feature.budget.SyncPreferencesScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Opens the pages Settings search leads to and looks for each result's row, or the row that stands in for a hidden one. */
@RunWith(RobolectricTestRunner::class)
class SettingsSearchDestinationsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun everyResultLeadsToARowOnItsPage() = checkPages(encrypted = false)

    @Test
    fun everyResultLeadsToARowOnItsPageWithAnEncryptedBudget() = checkPages(encrypted = true)

    private fun checkPages(encrypted: Boolean) {
        val state =
            AppState().apply {
                selectedBudgetId = BUDGET
                selectedBudgetEncrypted = encrypted
            }
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
        val entries =
            settingsIndex(SettingsSearchScope(false, true, false, true, false, encrypted))
                .filter { it.kind == SettingsResultKind.ROW && it.route in PAGES }
        var route by mutableStateOf(PAGES.first())
        var titles = emptyList<Pair<String, String?>>()
        composeTestRule.setContent {
            titles =
                entries.filter { it.route == route }.map { entry ->
                    stringResource(entry.title) to revealingRow(entry.title)?.let { stringResource(it) }
                }
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                key(route) { Page(route, state, session) }
            }
        }
        PAGES.forEach { page ->
            route = page
            composeTestRule.waitForIdle()
            assertTrue(titles.isNotEmpty(), "$page has no results")
            val missing = titles.filterNot { (title, standIn) -> shows(title) || standIn?.let(::shows) == true }
            assertEquals(emptyList(), missing.map { it.first }, "$page doesn't show")
        }
    }

    private fun shows(text: String): Boolean =
        composeTestRule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Composable
    private fun Page(
        route: AppRoute,
        state: AppState,
        session: TandemMobileSession,
    ) {
        when (route) {
            AppRoute.APPEARANCE -> AppearanceScreen(state)
            AppRoute.NOTIFICATIONS -> NotificationsScreen(state, null, null, true, {}, backgroundSyncSupported = true)
            AppRoute.SYNC_PREFERENCES -> SyncPreferencesScreen(state, session, navigation, backgroundSyncSupported = true)
            AppRoute.BUDGET_PREFERENCES -> BudgetPreferencesScreen(state, session)
            AppRoute.SECURITY_PRIVACY -> SecurityScreen(state, session)
            AppRoute.SERVER_DEVICE -> ServerDeviceScreen(state, "Device", session, navigation, {}, {})
            AppRoute.LOCAL_DATA -> LocalDataScreen(state, session, navigation)
            else -> AutomationScreen(state, session)
        }
    }

    private companion object {
        val PAGES =
            listOf(
                AppRoute.APPEARANCE,
                AppRoute.NOTIFICATIONS,
                AppRoute.SYNC_PREFERENCES,
                AppRoute.BUDGET_PREFERENCES,
                AppRoute.SECURITY_PRIVACY,
                AppRoute.SERVER_DEVICE,
                AppRoute.LOCAL_DATA,
                AppRoute.AUTOMATION,
            )
    }
}
