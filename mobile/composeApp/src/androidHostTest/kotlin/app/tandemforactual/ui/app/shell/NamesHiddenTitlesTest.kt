package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.app.appHeaderTitle
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.reports.CategorySpendingPoint
import app.tandemforactual.ui.feature.reports.ReportDataBundle
import app.tandemforactual.ui.feature.reports.reportChartPoints
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NamesHiddenTitlesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val checking = LiveAccountSummary("a1", "Chase Checking", 120_000L, AccountKind.BANK, offBudget = false)

    private val content = mutableStateOf<@Composable () -> Unit>({})
    private var started = false

    private fun show(body: @Composable () -> Unit) {
        content.value = body
        if (!started) {
            started = true
            composeTestRule.setContent { content.value() }
        }
        composeTestRule.waitForIdle()
    }

    private fun <T> composed(
        maskNames: Boolean,
        body: @Composable () -> T,
    ): T {
        val results = mutableListOf<T>()
        show { CompositionLocalProvider(LocalMaskNames provides maskNames) { results += body() } }
        return results.last()
    }

    private fun accountTitle(maskNames: Boolean): String {
        val state = AppState().apply { selectedAccountId = "a1" }
        return composed(maskNames) { appHeaderTitle(AppRoute.ACCOUNT_DETAIL, state, listOf(checking), null, null) }
    }

    @Test
    fun theAccountPageTitleHidesTheAccountNameWhileNamesAreHidden() {
        assertEquals(MASKED_NAME, accountTitle(maskNames = true))
    }

    @Test
    fun theAccountPageTitleNamesTheAccountWhileNamesAreShown() {
        assertEquals("Chase Checking", accountTitle(maskNames = false))
    }

    private val month =
        LiveBudgetMonthSummary(
            null,
            null,
            null,
            null,
            listOf(LiveCategoryGroupSummary("g1", "Everyday", listOf(LiveCategorySummary("c1", "Groceries", 0, 0, 0)))),
        )

    private fun budgetTitle(
        route: AppRoute,
        maskNames: Boolean,
    ): String {
        val state =
            AppState().apply {
                selectedCategoryGroupId = "g1"
                selectedCategoryId = "c1"
            }
        return composed(maskNames) { appHeaderTitle(route, state, emptyList(), month, null) }
    }

    @Test
    fun theCategoryAndGroupPageTitlesHideTheirNamesWhileNamesAreHidden() {
        assertEquals(MASKED_NAME, budgetTitle(AppRoute.CATEGORY_DETAIL, maskNames = true))
        assertEquals(MASKED_NAME, budgetTitle(AppRoute.CATEGORY_GROUP, maskNames = true))
    }

    @Test
    fun theCategoryAndGroupPageTitlesNameThemWhileNamesAreShown() {
        assertEquals("Groceries", budgetTitle(AppRoute.CATEGORY_DETAIL, maskNames = false))
        assertEquals("Everyday", budgetTitle(AppRoute.CATEGORY_GROUP, maskNames = false))
    }

    private fun showQuickJump(
        maskNames: Boolean,
        item: QuickJumpItem,
        showNames: Boolean = false,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalMaskNames provides maskNames,
                ) { QuickJumpRow(item, highlighted = false, showNames = showNames) {} }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun quickJumpHidesAnAccountNameWhileNamesAreHidden() {
        showQuickJump(true, QuickJumpItem("Chase Checking", QuickJumpKind.ACCOUNT, QuickJumpTarget.Screen(AppRoute.ACCOUNT_DETAIL)))

        composeTestRule.onAllNodesWithText("Chase Checking", useUnmergedTree = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(MASKED_NAME, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun quickJumpShowsAnAccountNameFoundByTypingItWhileNamesAreHidden() {
        showQuickJump(true, QuickJumpItem("Chase Checking", QuickJumpKind.ACCOUNT, QuickJumpTarget.Screen(AppRoute.ACCOUNT_DETAIL)), true)

        composeTestRule.onAllNodesWithText("Chase Checking", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun quickJumpKeepsAScreenTitleWhileNamesAreHidden() {
        showQuickJump(true, QuickJumpItem("Settings", QuickJumpKind.SCREEN, QuickJumpTarget.Screen(AppRoute.SETTINGS)))

        composeTestRule.onAllNodesWithText("Settings", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theSpokenCategoryChartPointsHideTheCategoryWhileNamesAreHidden() {
        val data =
            ReportDataBundle(
                listOf(CategorySpendingPoint("c1", "Groceries", 5_000L)),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                null,
            )

        val hidden = composed(maskNames = true) { reportChartPoints(ReportKind.SPENDING_BY_CATEGORY, data).map { it.resolve() } }

        assertFalse(hidden.any { "Groceries" in it })
        assertTrue(hidden.single().startsWith(MASKED_NAME))
    }
}
