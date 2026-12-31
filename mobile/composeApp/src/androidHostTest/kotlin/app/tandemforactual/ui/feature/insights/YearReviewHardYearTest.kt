package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.hiddenPurchases
import app.tandemforactual.data.planning.hidePurchase
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** After a hard year the whole story names no place and no purchase. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h923dp-mdpi")
class YearReviewHardYearTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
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
    private val good = yearReviewLayoutReport()
    private val hard = good.copy(incomeMinor = good.spendingMinor - 1_175_800)

    @Before
    fun observe(): Unit =
        runBlocking {
            database.useReaderConnection { }
            with(session.planning) { observing.observe(BUDGET) }
            withTimeout(5_000) { while (!session.planning.yearReviewLoaded(BUDGET)) delay(10) }
        }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun aGoodYearNamesItsPlacesAndItsLargestPurchase() = assertAllNamed(good)

    @Test
    fun aYearWithoutIncomeNamesThemToo() = assertAllNamed(good.copy(incomeMinor = 0))

    @Test
    fun aYearWithACurrencyWithoutARateNamesThemToo() = assertAllNamed(hard.copy(unconvertedTransactionCurrencies = setOf("EUR")))

    @Test
    fun aGoodYearWithUnknownCardDebtNamesThemToo() = assertAllNamed(good.copy(cardDebtGrew = null))

    @Test
    fun aHardYearLeavesOutThePlacesTheLargestPurchaseAndTheTopPayee() = assertNothingNamed(hard)

    @Test
    fun aYearWithMoreCardDebtLeavesThemOutToo() = assertNothingNamed(good.copy(cardDebtGrew = true))

    @Test
    fun moreCardDebtLeavesThemOutWithoutIncomeToo() = assertNothingNamed(good.copy(incomeMinor = 0, cardDebtGrew = true))

    @Test
    fun aHardYearWithoutAWeekdayHabitHasNoPurchasesPage() {
        show(hard.copy(weekdayPurchaseCounts = listOf(2, 1, 0, 0, 0, 0, 0)))

        val titles = readThrough().map { it.title }

        assertEquals(7, titles.size)
        assertEquals(emptyList(), titles.filter { it in TITLES })
    }

    @Test
    fun aHardYearOffersNoHiddenPurchaseBack() {
        hidePurchase()
        show(hard, start = YearReviewPageKind.MOMENTS)

        composeTestRule.onNodeWithText("Hide").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show hidden").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()

        composeTestRule.onNodeWithText("Turn off Year in review").assertExists()
        composeTestRule.onNodeWithText("Show hidden purchases").assertDoesNotExist()
    }

    @Test
    fun aGoodYearWithItsPurchaseHiddenIsNamedForTheDay() {
        hidePurchase()
        show(good)

        assertEquals(listOf(PLACES, BUSIEST), readThrough().map { it.title }.filter { it in TITLES })
    }

    @Test
    fun withNeitherAPurchaseNorADayThePageKeepsItsName() {
        hidePurchase()
        show(good.copy(weekdayPurchaseCounts = listOf(2, 1, 0, 0, 0, 0, 0)))

        assertEquals(listOf(PLACES, PURCHASES), readThrough().map { it.title }.filter { it in TITLES })
    }

    private fun hidePurchase() {
        runBlocking {
            checkNotNull(session.planning.planningStore(BUDGET)).hidePurchase(PURCHASE_ID)
            withTimeout(5_000) { while (PURCHASE_ID !in session.planning.hiddenPurchases(BUDGET)) delay(10) }
        }
    }

    private fun assertAllNamed(report: YearReviewFigures) {
        show(report)

        val pages = readThrough()

        assertEquals(9, pages.size)
        assertEquals(listOf(PLACES, PURCHASES), pages.map { it.title }.filter { it in TITLES })
        assertEquals(true, pages.single { it.title == PURCHASES }.namesPurchase)
        assertEquals(true, pages.last().namesTopPayee)
    }

    private fun assertNothingNamed(report: YearReviewFigures) {
        show(report)

        val pages = readThrough()

        assertEquals(8, pages.size)
        assertEquals(listOf(BUSIEST), pages.map { it.title }.filter { it in TITLES })
        assertEquals(emptyList(), pages.filter { it.namesPurchase || it.namesTopPayee })
    }

    private data class Page(
        val title: String,
        val namesPurchase: Boolean,
        val namesTopPayee: Boolean,
    )

    /** Every page from the cover on, as a screen reader walks them. */
    private fun readThrough(): List<Page> {
        val progress = composeTestRule.onNode(hasContentDescription("Chapter ", substring = true))
        val pages = mutableListOf<Page>()
        do {
            composeTestRule.waitForIdle()
            val config = progress.fetchSemanticsNode().config
            val spoken = config[SemanticsProperties.ContentDescription].single()
            assertEquals("Chapter ${pages.size + 1}", spoken.substringBefore(" of "))
            val title = spoken.substringAfter(": ")
            assertEquals(true, title !in TITLES || shows(hasText(title)), "$title is spoken but not shown")
            pages +=
                Page(
                    title = title,
                    namesPurchase = shows(hasText("Largest", substring = true)),
                    namesTopPayee = shows(hasContentDescription("Top payee", substring = true)),
                )
            val next = config.getOrNull(SemanticsActions.CustomActions).orEmpty().firstOrNull { it.label == "Next chapter" }
            next?.let { composeTestRule.runOnUiThread { it.action() } }
        } while (next != null)
        return pages
    }

    private fun shows(matcher: SemanticsMatcher) =
        composeTestRule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun show(
        report: YearReviewFigures,
        start: YearReviewPageKind = YearReviewPageKind.COVER,
    ) {
        val named = report.copy(largestPurchases = report.largestPurchases.map { it.copy(id = PURCHASE_ID) })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                YearReviewSwitchable(state, navigation, session) {
                    val actions = YearReviewStoryActions(start.ordinal, {}, {}, {}, {})
                    YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, named, actions)
                }
            }
        }
    }

    private companion object {
        const val BUDGET = "budget"
        const val PURCHASE_ID = "repair"
        const val PLACES = "Where you spent"
        const val PURCHASES = "Purchases that stood out"
        const val BUSIEST = "Busiest day"
        val TITLES = setOf(PLACES, PURCHASES, BUSIEST)
    }
}
