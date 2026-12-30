@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.room3.useReaderConnection
import androidx.room3.withWriteTransaction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPage
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.searchPageCompacts
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.activity.ActivitySearchScreen
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val KEYBOARD = 200
private const val SEARCH_BUDGET = "budget-1"
private const val SEARCH = "Payee, account, category or amount"
private const val SEARCH_TIMEOUT_MS = 20_000L

@RunWith(RobolectricTestRunner::class)
class LowWindowSearchTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val headerHidden = mutableStateOf(false)

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    /** A page holding nothing but a search field. */
    @Composable
    private fun PageSearch(
        label: String,
        value: String,
        onValueChange: (String) -> Unit,
        onFocusedChange: (Boolean) -> Unit = {},
    ) {
        var focused by remember { mutableStateOf(false) }
        val field: @Composable () -> Unit = {
            TextFieldCard(label, value, onValueChange, TextFieldOptions(onFocusedChange = onFocusedChange, searchField = true))
        }
        SearchPage(searchPageCompacts(focused), { focused = it }, field) {}
    }

    private fun typeIntoPageSearch() {
        var query by mutableStateOf("")
        composeTestRule.setContent {
            var focused by remember { mutableStateOf(false) }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalSearchPageHost provides SearchPageHost(headerHidden) {},
                    LocalKeyboardInsetOverride provides if (focused) KEYBOARD else 0,
                ) {
                    PageSearch("Search payees", query, { query = it }) { focused = it }
                }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("Corner Bakery")
        composeTestRule.runOnIdle { assertEquals("Corner Bakery", query) }
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun aPageSearchCanBeTypedIntoInALandscapeWindow() = typeIntoPageSearch()

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aPageSearchCanBeTypedIntoInAShortLandscapeWindow() = typeIntoPageSearch()

    private var keyboard by mutableStateOf(0)

    /** Activity search in a window that loses the keyboard's height once [keyboard] is set, beside [beside] if given. */
    private fun showActivitySearch(
        height: Int,
        state: AppState,
        beside: (@Composable () -> Unit)? = null,
    ) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalSearchPageHost provides SearchPageHost(headerHidden) {},
                    LocalKeyboardInsetOverride provides keyboard,
                    LocalMaskNames provides state.namesHidden,
                ) {
                    Row(Modifier.fillMaxWidth().height((height - keyboard).dp)) {
                        beside?.let { Box(Modifier.weight(1f)) { it() } }
                        Box(Modifier.weight(1f)) {
                            ShellRows()
                            ActivitySearchScreen(state, session, navigation, null, {}, emptyList(), autoFocusSearch = false)
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun searchState() = AppState().apply { selectedBudgetId = SEARCH_BUDGET }

    private fun filteredState() =
        searchState().apply {
            activitySearchFilters = listOf(ActivitySearchFilter(ActivitySearchField.PAYEE_CONTAINS, "p1", "Corner Bakery".asUiText()))
        }

    private fun tapAndRaiseKeyboard(label: String) {
        composeTestRule.onNode(hasSetTextAction() and hasContentDescription(label)).performClick()
        composeTestRule.runOnIdle { keyboard = KEYBOARD }
        composeTestRule.waitForIdle()
    }

    private fun purchase(
        id: String,
        date: String,
        payeeId: String,
    ): RemoteBudgetRecord {
        val body = """{"id":"$id","amount":-1250,"account":"checking","date":${date.replace("-", "")},"payee":"$payeeId"}"""
        return cachedRecord("transaction", id, "revision-1", body)
            .copy(recordDate = date, accountId = "checking", payeeId = payeeId, amountMinor = -1_250L)
    }

    /** Six purchases at the bakery, and before them [atTheAnnex] at its annex. */
    private fun seedCornerBakery(atTheAnnex: Int = 0) {
        val purchases = (1..6).map { purchase("t$it", "2026-12-0$it", "p1") }
        val older = (1..atTheAnnex).map { purchase("a$it", "2026-11-0$it", "p2") }
        runBlocking { seedOwnedBudget(database, purchases + older) }
        session.payeeRecords = listOf(payee("p1", "Corner Bakery"), payee("p2", "Corner Bakery Annex"))
    }

    private fun payee(
        id: String,
        name: String,
    ) = BudgetRecordEntity(
        budgetId = SEARCH_BUDGET,
        recordType = "payee",
        recordId = id,
        remoteJson = """{"id":"$id","name":"$name"}""",
        remoteRevision = "revision-1",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "generation-1",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )

    /** Builds the search's rows whenever they change, as the app's shell does. */
    @Composable
    private fun ShellRows() {
        val window = session.activity.searchWindow
        LaunchedEffect(window.version) { window.items = window.rows.map { shownRow(it) } }
    }

    /** The row the app's shell builds for [record]; the screen alone builds none. */
    private fun shownRow(record: BudgetRecordEntity) =
        TransactionItem(
            "Corner Bakery",
            "Groceries",
            record.recordDate.orEmpty(),
            -1_250L,
            "",
            recordId = record.recordId,
            dateIso = record.recordDate.orEmpty(),
        )

    /** Waits for [done], running what the search has posted to the main thread, as a running app does by itself. */
    private fun waitForTheSearch(done: () -> Boolean) =
        composeTestRule.waitUntil(SEARCH_TIMEOUT_MS) {
            shadowOf(Looper.getMainLooper()).idle()
            done()
        }

    private val field = hasSetTextAction() and hasContentDescription(SEARCH)

    /** Types a search that matches every seeded transaction with the keyboard up and waits for [row] to show. */
    private fun searchTheBakery(
        height: Int,
        state: AppState = searchState(),
        row: SemanticsMatcher = bakeryRow,
    ) {
        seedCornerBakery()
        showActivitySearch(height, state)
        tapAndRaiseKeyboard(SEARCH)
        composeTestRule.onNode(field).performTextInput("Corner")
        waitForTheSearch { composeTestRule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.waitForIdle()
    }

    private val bakeryRow = hasText("Corner Bakery", substring = false) and hasClickAction()

    private fun firstRowBounds() = composeTestRule.onAllNodes(bakeryRow)[0].getUnclippedBoundsInRoot()

    private fun scrolled() =
        composeTestRule
            .onNode(hasScrollToIndexAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private fun assertFirstResultShowsAboveTheKeyboard(height: Int) {
        searchTheBakery(height)
        val row = bakeryRow

        composeTestRule.onNode(field).assertIsFocused()
        val first = composeTestRule.onAllNodes(row)[0].getUnclippedBoundsInRoot()
        assertTrue(first.bottom <= (height - KEYBOARD).dp, "the first result $first is under the keyboard")
        assertEquals(true, headerHidden.value)

        composeTestRule.onAllNodes(row)[0].performSemanticsAction(SemanticsActions.OnLongClick)
        composeTestRule.waitForIdle()
        assertEquals(false, headerHidden.value)
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun activitySearchShowsTheFirstResultAboveTheKeyboardWhileTyping() = assertFirstResultShowsAboveTheKeyboard(411)

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun activitySearchShowsTheFirstResultAboveTheKeyboardInAShortWindow() = assertFirstResultShowsAboveTheKeyboard(360)

    private fun searchInTheRoomAboveARealKeyboard(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        seedCornerBakery()
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val state = searchState()
        var view: View? = null
        composeTestRule.setContent {
            view = LocalView.current
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalSearchPageHost provides SearchPageHost(headerHidden) {}) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        ShellRows()
                        ActivitySearchScreen(state, session, navigation, null, {}, emptyList(), autoFocusSearch = false)
                    }
                }
            }
        }
        composeTestRule.onNode(field).performClick()
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 271))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(checkNotNull(view).rootView, insets)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(field).performTextInput("Corner")
        waitForTheSearch { composeTestRule.onAllNodes(bakeryRow).fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.waitForIdle()

        for (node in listOf(composeTestRule.onNode(field), composeTestRule.onAllNodes(bakeryRow)[0])) {
            val whole = node.getUnclippedBoundsInRoot()
            val seen = node.getBoundsInRoot()
            val place = "${whole.top}..${whole.bottom}, seen ${seen.top}..${seen.bottom}"
            assertTrue(whole.top >= 24.dp && whole.bottom <= 140.dp, "$place is not above the keyboard")
            assertTrue(seen.bottom - seen.top >= whole.bottom - whole.top, "$place is cut off")
        }
    }

    @Test
    @Config(qualifiers = "w924dp-h411dp")
    fun activitySearchFitsTheRoomAboveARealKeyboard() = searchInTheRoomAboveARealKeyboard(1f)

    @Test
    @Config(qualifiers = "w924dp-h411dp")
    fun activitySearchFitsThatRoomAtLargeText() = searchInTheRoomAboveARealKeyboard(1.3f)

    @Test
    @Config(qualifiers = "w924dp-h411dp")
    fun activitySearchFitsThatRoomAtHugeText() = searchInTheRoomAboveARealKeyboard(2f)

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun typingInActivitySearchSaysThatAFilterIsOn() {
        showActivitySearch(411, filteredState())
        tapAndRaiseKeyboard(SEARCH)

        assertEquals(true, headerHidden.value)
        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 filter").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save search").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun typingBesideActivitySearchLeavesItsPaneAsItWas() {
        var query by mutableStateOf("")
        showActivitySearch(411, filteredState()) {
            PageSearch("Find a payee", query, { query = it })
        }
        tapAndRaiseKeyboard("Find a payee")

        composeTestRule.onNodeWithText("Save search").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 filter").assertDoesNotExist()
        composeTestRule.onAllNodes(hasContentDescription("Back")).assertCountEquals(1)
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun hidingNamesKeepsTheFirstMatchsDateAndNoName() {
        val state =
            searchState().apply {
                privacyModeEnabled = true
                privacyMaskNames = true
            }

        searchTheBakery(411, state, hasText(MASKED_NAME) and hasClickAction())

        composeTestRule.onNodeWithText("2026-12-06 · $MASKED_NAME").assertIsDisplayed()
        composeTestRule.onAllNodes(hasText("Corner Bakery", substring = true)).assertCountEquals(0)
        composeTestRule.onAllNodes(hasText("Groceries", substring = true)).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp")
    fun theFirstMatchCarriesItsDateAndTheNextOneHasItsHeading() {
        searchTheBakery(411)

        composeTestRule.onNodeWithText("2026-12-06 · Groceries", substring = true).assertExists()
        composeTestRule.onNodeWithText("2026-12-06").assertDoesNotExist()
        composeTestRule.onNodeWithText("2026-12-05").assertExists()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aChangeToTheRowsLeavesTheListWhereItWasScrolled() {
        searchTheBakery(360)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeTestRule.waitForIdle()

        val window = session.activity.searchWindow
        composeTestRule.runOnIdle { window.items = window.items.dropLast(1) }
        composeTestRule.waitForIdle()

        assertEquals(0f, scrolled())
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aSyncedPayeeThatMatchesLeavesTheListWhereItWasScrolled() {
        searchTheBakery(360)
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        composeTestRule.waitForIdle()
        val before = scrolled()

        composeTestRule.runOnIdle { session.payeeRecords = session.payeeRecords + payee("p3", "Corner Bakery North") }
        val window = session.activity.searchWindow
        waitForTheSearch {
            window.answered
                ?.text
                ?.payeeIds
                ?.contains("p3") == true
        }
        composeTestRule.waitForIdle()

        assertEquals(before, scrolled())
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aSpaceThatChangesNoResultStillShowsTheFirstMatch() {
        searchTheBakery(360)
        val before = firstRowBounds()

        composeTestRule.onNode(field).performTextInput(" ")
        composeTestRule.waitForIdle()

        assertEquals(before, firstRowBounds())
    }

    /** Runs [check] while a transaction on the only connection keeps the next search from reading. */
    private fun whileTheDatabaseIsBusy(check: () -> Unit) {
        val release = CountDownLatch(1)
        val held = CountDownLatch(1)
        val holder =
            databases.scope().launch {
                database.withWriteTransaction {
                    held.countDown()
                    release.await(SEARCH_TIMEOUT_MS * 2, TimeUnit.MILLISECONDS)
                }
            }
        assertTrue(held.await(SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS))
        try {
            check()
        } finally {
            release.countDown()
            runBlocking { holder.join() }
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aSearchRunningOverOldRowsShowsInTheFieldAndMovesNothing() {
        searchTheBakery(360)
        val before = firstRowBounds()
        whileTheDatabaseIsBusy {
            composeTestRule.onNode(field).performTextInput("x")
            waitForTheSearch { session.activity.searchWindow.isSearching }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithContentDescription("Searching…").assertIsDisplayed()
            composeTestRule.onNodeWithText("Searching…").assertDoesNotExist()
            assertEquals(before, firstRowBounds())
        }
    }

    /** Replaces the typed search with [query] and builds the rows once [matches] of them have answered it. */
    private fun searchFor(
        query: String,
        matches: Int,
    ) {
        composeTestRule.onNode(field).performTextReplacement(query)
        buildRowsOnceAnswered(matches)
    }

    private fun buildRowsOnceAnswered(matches: Int) {
        val window = session.activity.searchWindow
        waitForTheSearch { window.rows.size == matches }
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aBroadenedSearchShowsItsNewestMatchFirst() {
        seedCornerBakery(atTheAnnex = 3)
        showActivitySearch(360, searchState())
        tapAndRaiseKeyboard(SEARCH)
        searchFor("Annex", matches = 3)

        // A search slower than a frame: the old rows are still there when the field changes.
        whileTheDatabaseIsBusy {
            composeTestRule.onNode(field).performTextReplacement("Bakery")
            waitForTheSearch { session.activity.searchWindow.isSearching }
            composeTestRule.waitForIdle()
        }
        buildRowsOnceAnswered(matches = 9)

        composeTestRule.onNodeWithText("2026-12-06 · Groceries", substring = true).assertIsDisplayed()
    }
}
