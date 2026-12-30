@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.app.sampleScreenContext
import app.tandemforactual.ui.app.sampleState
import app.tandemforactual.ui.app.screenRegistry
import app.tandemforactual.ui.app.settledTexts
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.activity.ActivityScreen
import app.tandemforactual.ui.feature.activity.barInset
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.measuringSelectionBar
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SelectionBarInsetTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun theRoomLeftUnderAListIsTheBarsHeightAtNormalTextSize() = roomMatchesTheBar(fontScale = 1f, windowHeight = 640)

    @Test
    fun theRoomLeftUnderAListIsTheBarsHeightAtDoubleTextSize() = roomMatchesTheBar(fontScale = 2f, windowHeight = 640)

    @Test
    fun theRoomLeftUnderAListIsTheBarsHeightInAShortWindow() = roomMatchesTheBar(fontScale = 2f, windowHeight = 300)

    @Test
    fun theLastActivityRowClearsTheBarAtNormalTextSize() = lastRowClearsTheBar(fontScale = 1f) { ActivityList(it) }

    @Test
    fun theLastActivityRowClearsTheBarAtDoubleTextSize() = lastRowClearsTheBar(fontScale = 2f) { ActivityList(it) }

    @Test
    fun theLastSearchResultClearsTheBarAtNormalTextSize() = lastRowClearsTheBar(fontScale = 1f) { SearchList(it) }

    @Test
    fun theLastSearchResultClearsTheBarAtDoubleTextSize() = lastRowClearsTheBar(fontScale = 2f) { SearchList(it) }

    @Test
    fun theLastRegisterRowClearsTheBarAtNormalTextSize() = lastRowClearsTheBar(fontScale = 1f) { AccountRegister(it) }

    @Test
    fun theLastRegisterRowClearsTheBarAtDoubleTextSize() = lastRowClearsTheBar(fontScale = 2f) { AccountRegister(it) }

    /** Selects a row, scrolls to the end and checks the last row sits just above the bar, however tall the bar is. */
    private fun lastRowClearsTheBar(
        fontScale: Float,
        list: @Composable (TandemMobileSession) -> Unit,
    ) {
        val database = databases.open()
        runBlocking { listedRows().forEach { database.budgetRecordDao().put(storedRecord(it)) } }
        val session =
            databases.track(TandemMobileSession(TandemApiClient(), database, { 0L })).apply {
                activity.searchWindow.items = listedRows()
                payeeRecords = listOf(named("payee", GROCER_ID, FIRST_PAYEE), named("payee", BAKERY_ID, LAST_PAYEE))
                categoryRecords = listOf(named("category", CATEGORY_ID, CATEGORY))
            }
        var density: Density? = null
        var view: View? = null
        composeTestRule.setContent {
            val base = LocalDensity.current
            view = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                density = LocalDensity.current
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { list(session) }
            }
        }
        waitForRow(FIRST_PAYEE)
        waitForRow(LAST_PAYEE)
        val bottomBefore = lastRowBottom()
        selectARow()
        val closeTopWithoutNavigationBar = closeTop()
        showNavigationBar(checkNotNull(view), checkNotNull(density))
        assertTrue(closeTop() < closeTopWithoutNavigationBar, "The selection bar took no notice of the navigation bar")
        waitForRow(LAST_PAYEE)
        val bottomSelecting = lastRowBottom()

        val pixels = checkNotNull(density)
        val barTop = closeTop() - with(pixels) { TandemSpacing.medium.toPx() }
        val windowBottom =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        assertTrue(bottomSelecting <= barTop, "The last row ends at $bottomSelecting, under the bar at $barTop")
        val raised = with(pixels) { (bottomBefore - bottomSelecting).toDp() }
        val bar = with(pixels) { (windowBottom - barTop).toDp() }
        assertTrue(abs((raised - bar).value) <= SPACING_SLACK.value, "The list gave $raised of room to a bar of $bar")
    }

    private fun closeTop(): Float =
        composeTestRule
            .onNodeWithContentDescription(CANCEL_SELECTION)
            .fetchSemanticsNode()
            .boundsInRoot.top

    private fun lastRowBottom(): Float {
        scrollToEnd()
        return rows(LAST_PAYEE)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot.bottom
    }

    /** A navigation bar makes the selection bar taller, which a fixed height under a list would miss. */
    private fun showNavigationBar(
        view: View,
        density: Density,
    ) {
        val height = with(density) { NAVIGATION_BAR.roundToPx() }
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, height))
                    .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    /** Long-presses until the bar stays, since a list that is still loading ends a selection. */
    private fun selectARow() {
        repeat(2) {
            composeTestRule.waitUntil(WAIT_MILLIS) {
                isSelecting().also { if (!it) rows(FIRST_PAYEE).onLast().performTouchInput { longClick() } }
            }
            composeTestRule.settledTexts { listOf(isSelecting().toString()) }
        }
    }

    private fun isSelecting() = composeTestRule.onAllNodesWithContentDescription(CANCEL_SELECTION).fetchSemanticsNodes().isNotEmpty()

    /** The list's own rows showing [payee], told apart from anything else naming it by their category. */
    private fun rows(payee: String) =
        composeTestRule.onAllNodes(hasText(payee, substring = true) and hasText(CATEGORY, substring = true) and hasClickAction())

    private fun scrollToEnd() {
        composeTestRule
            .onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, FAR) }
        composeTestRule.waitForIdle()
    }

    /** Scrolls down until a row showing [payee] is laid out, since results can start below the fold. */
    private fun waitForRow(payee: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            val found = rows(payee).fetchSemanticsNodes().isNotEmpty()
            if (!found) scrollToEnd()
            found
        }
    }

    @Composable
    private fun ActivityList(session: TandemMobileSession) {
        ActivityScreen(
            state = sampleState().apply { selectedBudgetId = BUDGET_ID },
            mobileSession = session,
            navigation =
                AppNavigation(
                    open = {},
                    reset = {},
                    replaceTop = {},
                    newTransaction = {},
                    selectTab = {},
                    back = {},
                    backToList = {},
                ),
            windowTransactions = remember { listedRows() },
            onActivitySelectionTotalChanged = {},
            isRefreshing = false,
            onSyncNow = {},
        )
    }

    @Composable
    private fun SearchList(session: TandemMobileSession) {
        val state = remember { sampleState().apply { selectedBudgetId = BUDGET_ID } }
        screenRegistry.getValue(AppRoute.ACTIVITY_SEARCH)(sampleScreenContext(AppRoute.ACTIVITY_SEARCH, state, session))
    }

    /** One account's own transactions, which search lists from memory rather than from the database's pages. */
    @Composable
    private fun AccountRegister(session: TandemMobileSession) {
        val state =
            remember {
                sampleState().apply {
                    selectedBudgetId = BUDGET_ID
                    activitySearchFilters = listOf(ActivitySearchFilter(ActivitySearchField.ACCOUNT, "checking", "Checking".asUiText()))
                }
            }
        screenRegistry.getValue(AppRoute.ACTIVITY_SEARCH)(sampleScreenContext(AppRoute.ACTIVITY_SEARCH, state, session))
    }

    private fun named(
        type: String,
        id: String,
        name: String,
    ) = record(type, id, name, """{"id":"$id","name":"$name"}""").copy(budgetId = BUDGET_ID)

    /** Enough rows to scroll, with the one that ends the list told apart by its payee and dated a day before the rest. */
    private fun listedRows(): List<TransactionItem> =
        List(ROWS) { index ->
            val last = index == ROWS - 1
            TransactionItem(
                if (last) LAST_PAYEE else FIRST_PAYEE,
                CATEGORY,
                if (last) "Wednesday 25 November" else "Thursday 26 November",
                -1_250,
                "",
                recordId = "row-$index",
                dateIso = if (last) "2026-11-25" else "2026-11-26",
            )
        }

    /** The row's transaction as the device holds it; a selection keeps only transactions it can find. */
    private fun storedRecord(row: TransactionItem): BudgetRecordEntity {
        val id = checkNotNull(row.recordId)
        val payee = if (row.payee == LAST_PAYEE) BAKERY_ID else GROCER_ID
        val body =
            """{"id":"$id","account":"checking","payee":"$payee","category":"$CATEGORY_ID",""" +
                """"amount":${row.amountMinorUnits},"date":"${row.dateIso}"}"""
        return record("transaction", id, json = body).copy(
            budgetId = BUDGET_ID,
            localJson = body,
            recordDate = row.dateIso,
            accountId = "checking",
            payeeId = payee,
            categoryId = CATEGORY_ID,
            amountMinor = row.amountMinorUnits,
        )
    }

    private fun roomMatchesTheBar(
        fontScale: Float,
        windowHeight: Int,
    ) {
        val selection = ActivitySelectionState()
        selection.startSelecting("t1")
        var inset = 0.dp
        var density: Density? = null
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                density = LocalDensity.current
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    inset = selection.barInset()
                    Box(Modifier.width(360.dp).height(windowHeight.dp)) {
                        TransactionSelectionFloatingBar(
                            selectedCount = 3,
                            allSelected = false,
                            canDelete = true,
                            onToggleAll = {},
                            onDelete = {},
                            onClose = {},
                            onEdit = {},
                            modifier = Modifier.measuringSelectionBar(selection).testTag("bar"),
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val barNode = composeTestRule.onNodeWithTag("bar").fetchSemanticsNode()
        val barPixels = barNode.size.height
        val barHeight = with(checkNotNull(density)) { barPixels.toDp() }

        assertEquals(barPixels, selection.barHeightPx)
        assertEquals(barHeight, inset)
    }

    private companion object {
        const val BUDGET_ID = "budget"
        const val ROWS = 28
        const val FIRST_PAYEE = "Green Grocer"
        const val LAST_PAYEE = "Corner Bakery"
        const val CATEGORY = "Groceries"
        const val CATEGORY_ID = "groceries"
        const val GROCER_ID = "grocer"
        const val BAKERY_ID = "bakery"
        const val CANCEL_SELECTION = "Cancel selection"
        const val WAIT_MILLIS = 10_000L
        const val FAR = 100_000f
        val SPACING_SLACK = 8.dp
        val NAVIGATION_BAR = 48.dp
    }
}
