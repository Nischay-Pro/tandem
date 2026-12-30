package app.tandemforactual.ui.feature.insights

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Draws the Fun facts page with each place's own facts to build/year-review-facts. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewLocalFactsRenderTest(
    private val case: Case,
    private val scale: Float,
    private val dark: Boolean,
) {
    /** A place and its year: what the page must say, what it must not, and the explanations to open. */
    data class Case(
        val name: String,
        val region: String,
        val currency: String,
        val symbol: String,
        val spendingMinor: Long,
        val expected: List<String>,
        val absent: List<String> = emptyList(),
        val explanations: List<Explanation> = emptyList(),
        val amountsHidden: Boolean = false,
        val format: String = "comma-dot",
        val digits: Int = 2,
        val incomeMinor: Long = spendingMinor * 2,
        val coffees: Int = 0,
        /** Where Fun facts stands; a hard year has no places page before it. */
        val page: Int = YearReviewPageKind.FACTS.ordinal,
    ) {
        override fun toString() = name
    }

    data class Explanation(
        val title: String,
        val text: String,
    )

    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val screen =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers("en-r${case.region}-w411dp-h923dp-xhdpi")
                RuntimeEnvironment.setFontScale(scale)
            }
        }

    @get:Rule(order = 2)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private var drawing by mutableIntStateOf(0)

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun drawsTheFacts() {
        assertEquals(case.region, platformDeviceRegion())
        showPage()
        val pictures = mutableListOf<Bitmap>()
        val said = mutableSetOf<String>()
        do {
            said += wholeTexts()
            pictures +=
                composeTestRule
                    .onRoot()
                    .captureToImage()
                    .asAndroidBitmap()
        } while (pictures.size <= MOST_VIEWS && showMore())
        save(pictures)

        case.expected.forEach { words -> assertTrue(said.any { words in it }, "$words is not said: $said") }
        case.absent.forEach { words -> assertTrue(said.none { words in it }, "$words is said: $said") }
        case.explanations.forEach(::assertExplanation)
    }

    private fun showPage() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget"
                privacyModeEnabled = case.amountsHidden
                budgetDisplaySettings =
                    BudgetDisplaySettings(
                        currencyCode = case.currency,
                        currencySymbol = case.symbol,
                        currencyFractionDigits = case.digits,
                        numberFormat = case.format,
                        hideFraction = false,
                        currencySymbolPosition = "before",
                        currencySpaceBetweenAmountAndSymbol = false,
                    )
            }
        val report = report()
        composeTestRule.setContent {
            TandemTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                key(drawing) {
                    val actions = YearReviewStoryActions(case.page, {}, {}, {}, {})
                    YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    /** No coffee count, so that the coins and the combo are both among the three facts. */
    private fun report(): YearReviewFigures {
        val categories =
            listOf(
                YearReviewCategory("rent", "Rent", case.spendingMinor / 2),
                YearReviewCategory("groceries", "Groceries", case.spendingMinor / 6),
                YearReviewCategory("dining", "Dining out", DINING_MINOR),
            )
        return yearReviewLayoutReport().copy(
            incomeMinor = case.incomeMinor,
            spendingMinor = case.spendingMinor,
            categories = categories,
            allCategorySpending = categories,
            categoryPurchaseCounts =
                listOf(YearReviewCategoryPurchaseCount("coffee", "Coffee", case.coffees)).filter { it.purchaseCount > 0 },
            debtBalanceReductionMinor = DEBT_MINOR.takeIf { case.amountsHidden },
        )
    }

    /** The sheet is a window of its own, which no picture of the page shows, so only its words are checked. */
    private fun assertExplanation(explanation: Explanation) {
        composeTestRule.runOnIdle { drawing++ }
        composeTestRule.waitForIdle()
        val button = hasContentDescription(explanation.title)
        var views = 0
        while (composeTestRule.onAllNodes(button).fetchSemanticsNodes().isEmpty() && views++ < MOST_VIEWS) showMore()
        composeTestRule.onAllNodes(button)[0].performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        assertTrue(wholeTexts().any { explanation.text in it }, "${explanation.text} is not on the sheet")
    }

    /** The texts in view, each of them uncut. */
    private fun wholeTexts(): List<String> {
        val texts = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        return composeTestRule
            .onAllNodes(texts, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.width > 0f }
            .map { node ->
                val words = node.config[SemanticsProperties.Text].joinToString()
                val shown = node.boundsInRoot
                assertTrue(
                    shown.height >= node.size.height - 1f && shown.width >= node.size.width - 1f,
                    "$words is cut: $shown of ${node.size}",
                )
                words
            }
    }

    private fun showMore(): Boolean {
        val cues = composeTestRule.onAllNodes(hasContentDescription("Show more"))
        val count = cues.fetchSemanticsNodes().size
        for (index in count - 1 downTo 0) cues[index].performClick()
        composeTestRule.waitForIdle()
        return count > 0
    }

    /** The views side by side. */
    private fun save(pictures: List<Bitmap>) {
        val width = pictures.sumOf { it.width + MARGIN }
        val sheet = Bitmap.createBitmap(width, pictures.maxOf { it.height }, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.MAGENTA)
        var left = 0
        pictures.forEach {
            canvas.drawBitmap(it, left.toFloat(), 0f, null)
            left += it.width + MARGIN
        }
        val name = "${case.name}-${(scale * PERCENT).toInt()}-${if (dark) "dark" else "light"}.png"
        val file = File(File("build/year-review-facts").apply { mkdirs() }, name)
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, PERCENT, it) }
        assertTrue(file.length() > 0, file.absolutePath)
    }

    companion object {
        private const val MOST_VIEWS = 8
        private const val MARGIN = 8
        private const val PERCENT = 100
        private const val DINING_MINOR = 214_850L
        private const val DEBT_MINOR = 309_987L
        private const val HOT_DOGS = "Costco hot dog combos your Dining out spending could buy, at $1.50 each."

        private val US =
            Case(
                "us-usd",
                "US",
                "USD",
                "$",
                3_841_260,
                expected = listOf("Fun facts", "Your spending in quarter coins, in one pile.", HOT_DOGS),
                explanations =
                    listOf(
                        Explanation("About this figure", "Based on the official weight of the coin."),
                        Explanation("About this price", "The price of the hot dog combo at Costco in the US."),
                    ),
            )

        private val HARD_YEAR =
            Case(
                "us-hard-year",
                "US",
                "USD",
                "$",
                3_841_260,
                expected = listOf("Fun facts"),
                absent = listOf("coins", "hot dog"),
                incomeMinor = 3_602_500,
                coffees = 70,
                page = YearReviewPageKind.FACTS.ordinal - 1,
            )

        private val CASES =
            listOf(
                US,
                HARD_YEAR,
                Case(
                    "ca-cad",
                    "CA",
                    "CAD",
                    "$",
                    4_100_000,
                    expected = listOf("Your spending as loonie coins, stacked.", HOT_DOGS),
                ),
                Case(
                    "eurozone-eur",
                    "PT",
                    "EUR",
                    "€",
                    2_430_000,
                    expected = listOf("Your spending as €1 coins, stacked.", "Taller than a blue whale is long"),
                    absent = listOf("hot dog", "football goal"),
                ),
                Case(
                    "in-inr",
                    "IN",
                    "INR",
                    "₹",
                    142_000_000,
                    expected = listOf("Your spending in ₹1 coins, in one pile."),
                    absent = listOf("hot dog"),
                    format = "comma-dot-in",
                ),
                Case(
                    "gb-gbp",
                    "GB",
                    "GBP",
                    "£",
                    2_460_000,
                    expected = listOf("Your spending as £1 coins, stacked.", "Taller than the Kelpies"),
                    absent = listOf("hot dog"),
                ),
                Case(
                    "jp-jpy",
                    "JP",
                    "JPY",
                    "¥",
                    360_000_000,
                    expected = listOf("Your spending in ¥100 coins, in one pile."),
                    absent = listOf("hot dog"),
                    digits = 0,
                ),
                Case(
                    "fr-landmark",
                    "FR",
                    "EUR",
                    "€",
                    3_148_000,
                    expected = listOf("Taller than the Pont du Gard"),
                ),
                Case(
                    "us-hidden",
                    "US",
                    "USD",
                    "$",
                    3_841_260,
                    expected = listOf("Fun facts"),
                    absent = listOf("coins", "hot dog", "3,099"),
                    amountsHidden = true,
                ),
            )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} at {1} dark {2}")
        fun cases(): List<Array<Any>> =
            CASES.flatMap { case -> listOf(1f, 2f).map { arrayOf<Any>(case, it, false) } } +
                listOf(arrayOf<Any>(US, 1f, true), arrayOf<Any>(HARD_YEAR, 1f, true))
    }
}
