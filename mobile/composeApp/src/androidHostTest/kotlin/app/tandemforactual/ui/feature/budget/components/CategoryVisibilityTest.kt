package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.shell.hiddenBudgetMenuItems
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.record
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
class CategoryVisibilityTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val state = AppState().apply { selectedBudgetId = "budget-1" }
    private val food = LiveCategoryGroupSummary("food", "Food", emptyList())

    private fun showGroupDialog(
        session: TandemMobileSession,
        onHidden: () -> Unit = {},
    ): CategoryGroupScreenState {
        lateinit var screen: CategoryGroupScreenState
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                screen = rememberCategoryGroupScreenState("budget-1", food.id, food.name)
                EditCategoryGroupDialog(state, session, food, listOf(food), screen, rememberCoroutineScope(), onHidden)
            }
        }
        composeTestRule.runOnIdle { screen.showGroupDialog = true }
        return screen
    }

    @Test
    fun hidingAGroupAsksFirstThenQueuesItOfflineAndLeavesTheDialog() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        var hidden = 0
        val screen = showGroupDialog(session) { hidden++ }
        composeTestRule.onNodeWithText("Hide group").performClick()
        composeTestRule.onNodeWithText("Hide Food?").assertExists()
        composeTestRule.runOnIdle { assertEquals(emptyMap(), session.budgetQueue.categoryGroupVisibilityOverridesFor("budget-1")) }

        composeTestRule.onAllNodesWithText("Hide").onLast().performClick()
        composeTestRule.waitUntil(5_000) { hidden == 1 }
        composeTestRule.runOnIdle {
            assertEquals(mapOf("food" to true), session.budgetQueue.categoryGroupVisibilityOverridesFor("budget-1"))
            assertFalse(screen.showGroupDialog)
        }
    }

    @Test
    fun cancellingTheQuestionHidesNothing() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        showGroupDialog(session)
        composeTestRule.onNodeWithText("Hide group").performClick()
        composeTestRule.onAllNodesWithText("Cancel").onLast().performClick()
        composeTestRule.runOnIdle { assertEquals(emptyMap(), session.budgetQueue.categoryGroupVisibilityOverridesFor("budget-1")) }
    }

    @Test
    fun theMenuSearchOpensTheHiddenListAndDoesNotShowAnythingItself() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        session.categoryGroupRecords =
            listOf(
                record("category-group", "food", "Food", """{"id":"food","name":"Food"}"""),
                record("category-group", "old", "Old", """{"id":"old","name":"Old","hidden":true}"""),
            )
        session.categoryRecords =
            listOf(record("category", "gym", "Gym", """{"id":"gym","name":"Gym","group":"food","hidden":true}"""))
        var opened: AppRoute? = null
        val navigation =
            AppNavigation(
                open = { opened = it },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        var items = emptyList<AppMenuItem>()
        composeTestRule.setContent { items = hiddenBudgetMenuItems(state, navigation, session) }
        composeTestRule.runOnIdle {
            assertEquals(listOf("Gym", "Old"), items.map { (it.label as UiText.Plain).text }.sorted())
            items.first().onClick()
            assertEquals(AppRoute.CATEGORY_GROUP, opened)
            assertTrue(state.revealHiddenBudgetItems)
            assertEquals("food", state.selectedCategoryGroupId)
            assertEquals(emptyMap(), session.budgetQueue.categoryVisibilityOverridesFor("budget-1"))
            assertEquals(emptyMap(), session.budgetQueue.categoryGroupVisibilityOverridesFor("budget-1"))
        }
    }
}
