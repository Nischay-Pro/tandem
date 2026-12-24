@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.layout

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ExperienceSettings
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.homeLayout
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.BudgetGroupCard
import app.tandemforactual.ui.feature.budget.components.BudgetGroupListContext
import app.tandemforactual.ui.feature.budget.components.BudgetReorderActions
import app.tandemforactual.ui.feature.budget.components.rememberBudgetReorderState
import app.tandemforactual.ui.feature.home.HomeLayoutScreen
import app.tandemforactual.ui.feature.home.title
import app.tandemforactual.ui.feature.reports.BudgetedSpentValueBar
import app.tandemforactual.ui.feature.reports.ReportDataBundle
import app.tandemforactual.ui.feature.sync.ConflictCompareTable
import app.tandemforactual.ui.feature.sync.ConflictFieldComparison
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Screens at the largest text size on a narrow, tall phone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h923dp")
class LargeTextScreensTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun showLarge(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
            }
        }
    }

    @Test
    fun aGroupHeaderPutsItsFiguresUnderTheNameAndStaysSmall() {
        val state = AppState().apply { budgetDisplaySettings = usd }
        val rent = LiveCategorySummary("rent", "Rent", 100_000L, -40_000L, 60_000L)
        val bills = LiveCategoryGroupSummary("bills", "Bills", listOf(rent))
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        showLarge {
            val reorder = rememberBudgetReorderState("budget", "2026-12")
            val actions = BudgetReorderActions(state, session, rememberCoroutineScope(), listOf(bills), reorder)
            val context = BudgetGroupListContext(state, navigation, session, reorder, actions, true, false, false)
            LazyColumn(Modifier) { item { BudgetGroupCard(bills, "bills", true, false, 0, listOf(bills), context) } }
        }
        val name = composeTestRule.onNodeWithText("Bills", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val total = composeTestRule.onNodeWithText("$600.00", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(total.top >= name.bottom, "name $name total $total")
        assertTrue(composeTestRule.onRoot().getUnclippedBoundsInRoot().height <= 923.dp / 4)
    }

    @Test
    fun theConflictTableListsEachFieldWithItsValuesUnderTheLabel() {
        showLarge {
            ConflictCompareTable(
                listOf(
                    ConflictFieldComparison("Account", "Checking", "Savings"),
                    ConflictFieldComparison("Amount", "$12.00", "$15.00"),
                ),
                "Actual",
            )
        }
        for ((label, mine) in listOf("Account" to "Checking", "Amount" to "$12.00")) {
            val head = composeTestRule.onNodeWithText(label).getUnclippedBoundsInRoot()
            val value = composeTestRule.onNodeWithText(mine).getUnclippedBoundsInRoot()
            assertTrue(value.top >= head.bottom, "$label $head $mine $value")
        }
    }

    @Test
    fun aReportsBarKeepsItsLabelOnOneLineWithItsFigure() {
        val data = ReportDataBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), usd)
        showLarge { BudgetedSpentValueBar("Budgeted", 60_000L, 100_000L, Color.Blue, data) }
        val label = composeTestRule.onNodeWithText("Budgeted").getUnclippedBoundsInRoot()
        val figure = composeTestRule.onNodeWithText("$600.00", substring = true).getUnclippedBoundsInRoot()
        assertTrue(label.height < 60.dp, "label $label")
        assertTrue(figure.left >= label.right || figure.top >= label.bottom, "label $label figure $figure")
    }

    @Test
    fun personalizeHomeRowsPutTheirControlsUnderTheLabel() {
        val state = AppState()
        showLarge { HomeLayoutScreen(state, navigation) }
        val first = homeLayout(ExperienceSettings()).first().module
        val title = runBlocking { getString(first.title()) }
        val label = composeTestRule.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val toggle = composeTestRule.onAllNodes(isToggleable()).onFirst().getUnclippedBoundsInRoot()
        assertTrue(toggle.bottom - label.bottom >= 20.dp, "label $label row $toggle")
    }
}
