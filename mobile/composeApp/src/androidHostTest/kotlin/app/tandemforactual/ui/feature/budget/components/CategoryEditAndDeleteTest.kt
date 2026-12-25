package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CategoryEditAndDeleteTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val gym = LiveCategorySummary("gym", "Gym", assignedMinor = 0, activityMinor = 0, balanceMinor = 0)
    private val state = AppState().apply { selectedBudgetId = "budget-1" }
    private val navigation =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )
    private var category by mutableStateOf<LiveCategorySummary?>(gym)
    private lateinit var sheets: CategoryDetailSheetState

    @Composable
    private fun sheetState(): CategoryDetailSheetState =
        rememberCategoryDetailSheetState("budget-1", "gym", "2026-12", "fun").also { sheets = it }

    @Test
    fun theDestinationIsStillAskedForOnceTheWaitingBudgetSyncsWithTheDialogOpen() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        val amount =
            QueuedBudgetReorder(
                budgetId = "budget-1",
                scopeId = "budget-2026-12",
                kind = BudgetReorderKind.SET_CATEGORY_AMOUNT,
                itemId = "gym",
                targetId = null,
                desiredOrder = emptyList(),
                encryptionPassword = null,
                payloadJson = """{"month":"2026-12","amountMinor":500}""",
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = sheetState()
                CategoryDeleteFlow(state, navigation, session, category, emptyList(), false, shown, rememberCoroutineScope())
            }
        }
        composeTestRule.runOnIdle { sheets.showDeleteDialog = true }
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Delete Gym?")).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Move transactions to").assertDoesNotExist()

        composeTestRule.runOnIdle { session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState().enqueue(amount) }
        composeTestRule.onNodeWithText("Move transactions to").assertExists()

        composeTestRule.runOnIdle { session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState() }
        composeTestRule.onNodeWithText("Move transactions to").assertExists()
    }

    @Test
    fun anEditRestoredBeforeTheBudgetLoadsStillAsksBeforeItIsDropped() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = sheetState()
                EditCategorySheet(
                    visible = shown.showEditDialog && category != null,
                    state = state,
                    mobileSession = session,
                    liveBudgetMonth = null,
                    category = category,
                    selectedGroup = null,
                    currentIncomeType = false,
                    sheets = shown,
                    scope = rememberCoroutineScope(),
                    onHidden = {},
                )
            }
        }
        composeTestRule.runOnIdle {
            sheets.editName = "Gym"
            sheets.showEditDialog = true
        }
        composeTestRule.runOnIdle { sheets.editName = "Pool" }
        composeTestRule.runOnIdle { category = null }
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.runOnIdle { category = gym }

        composeTestRule.onNodeWithContentDescription("Close").performClick()

        composeTestRule.onNodeWithText("Discard changes?").assertExists()
        composeTestRule.runOnIdle { assertTrue(sheets.showEditDialog) }
    }

    @Test
    fun hidingAsksFirstThenQueuesTheHideOfflineAndClosesTheSheet() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        var hidden = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = sheetState()
                EditCategorySheet(
                    visible = shown.showEditDialog,
                    state = state,
                    mobileSession = session,
                    liveBudgetMonth = null,
                    category = category,
                    selectedGroup = null,
                    currentIncomeType = false,
                    sheets = shown,
                    scope = rememberCoroutineScope(),
                    onHidden = { hidden++ },
                )
            }
        }
        composeTestRule.runOnIdle { sheets.showEditDialog = true }
        composeTestRule.onNodeWithText("Hide").performClick()
        composeTestRule.onNodeWithText("Hide Gym?").assertExists()
        composeTestRule.runOnIdle { assertEquals(emptyMap(), session.budgetQueue.categoryVisibilityOverridesFor("budget-1")) }

        composeTestRule.onAllNodesWithText("Hide").onLast().performClick()
        composeTestRule.waitUntil(5_000) { hidden == 1 }
        composeTestRule.runOnIdle {
            assertEquals(mapOf("gym" to true), session.budgetQueue.categoryVisibilityOverridesFor("budget-1"))
            assertFalse(sheets.showEditDialog)
        }
    }
}
