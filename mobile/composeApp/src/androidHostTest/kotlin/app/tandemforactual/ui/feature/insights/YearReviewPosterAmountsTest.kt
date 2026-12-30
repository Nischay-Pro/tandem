package app.tandemforactual.ui.feature.insights

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ColorVisionMode
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.tandemScenery
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w480dp-h900dp-xhdpi")
class YearReviewPosterAmountsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class Case(
        val settings: BudgetDisplaySettings,
        val moneyIn: Long,
        val spent: Long,
        val counts: Boolean = true,
    )

    private val cases =
        listOf(
            Case(settings("USD", "$"), 765_400, 543_200),
            Case(settings("USD", "$"), 123_456_700, 7_654),
            Case(settings("USD", "$"), 9_876_543_200, 9_876_543_100, counts = false),
            Case(settings("USD", "$"), 1_234_567_890_100, 1_234_567_890_100),
            Case(settings("USD", "$"), 200_000_000, 200_000_000),
            Case(settings("USD", "$"), 100_000, 987_654_300),
            Case(settings("INR", "₹", "comma-dot-in"), 1_234_567_800, 1_111_111_100),
            Case(settings("INR", "₹", "comma-dot-in"), 1_250_000_000, 1_100_000_000),
            Case(settings("INR", "₹", "comma-dot-in"), 10_000_000_000, 9_500_000_000),
            Case(settings("INR", "₹", "comma-dot-in"), 30_000_000_000, 20_000_000_000, counts = false),
            Case(settings("INR", "₹", "comma-dot-in"), 30_000_000_000_000, 29_000_000_000_000),
            Case(settings("CHF", "CHF"), 9_876_543_200, 1_234_567_800),
            Case(settings("SEK", "kr", position = "after"), 9_876_543_200, 1_234_567_800),
            Case(settings("JPY", "¥", digits = 0), 9_876_543_200, 1_234_567_800),
        )

    @Test
    fun amountsKeepTheirRoomAndStayOnThePicture() {
        var case by mutableStateOf(cases.first())
        val state = AppState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                state.budgetDisplaySettings = case.settings
                Box(Modifier.width(PICTURE_WIDTH).testTag(TAG)) {
                    YearReviewPoster(state, report(case), includeAmounts = true)
                }
            }
        }

        cases.forEach { next ->
            case = next
            composeTestRule.waitForIdle()
            val picture = composeTestRule.onNodeWithTag(TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val unit = picture.width / PICTURE_WIDTH.value
            val words = composeTestRule.onAllNodes(hasAnyAncestor(hasTestTag(TAG)) and hasWords, useUnmergedTree = true)
            val nodes = words.fetchSemanticsNodes()
            assertTrue(nodes.size >= LEAST_WORDS, "${nodes.size} texts on the picture")
            nodes.forEach { node ->
                val at = node.wholeBounds()
                assertTrue(at.isWithin(picture), "${node.config[SemanticsProperties.Text]} at $at is off $picture")
            }
            val left = next.moneyIn - next.spent
            listOf(next.moneyIn, next.spent, if (left < 0) -left else left).forEach {
                val amount = yearReviewWholeAmount(it, next.settings)
                bounds(amount)
                assertWhole(amount)
            }
            val moneyIn = bounds(yearReviewWholeAmount(next.moneyIn, next.settings)).first()
            val spent = bounds(yearReviewWholeAmount(next.spent, next.settings)).last()
            if (moneyIn.top == spent.top) assertTrue(spent.left - moneyIn.right >= LEAST_GAP * unit, "$moneyIn $spent")
        }
    }

    @Test
    fun theEdgeCheckCanFail() {
        val picture = Rect(0f, 0f, 100f, 100f)

        assertTrue(Rect(0f, 0f, 100f, 100f).isWithin(picture))
        listOf(
            Rect(-1f, 1f, 50f, 50f),
            Rect(1f, -1f, 50f, 50f),
            Rect(50f, 50f, 101f, 99f),
            Rect(50f, 50f, 99f, 101f),
        ).forEach { assertFalse(it.isWithin(picture), "$it") }
    }

    @Test
    fun theCutCheckCanFail() {
        composeTestRule.setContent {
            Text("1,234,567.89", Modifier.width(20.dp), softWrap = false, maxLines = 1)
        }

        assertFailsWith<AssertionError> { assertWhole("1,234,567.89") }
    }

    @Test
    fun theMoonIsWholeAndClearOfTheYear() {
        var withAmounts by mutableStateOf(true)
        val state = AppState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                state.budgetDisplaySettings = cases.first().settings
                Box(Modifier.width(PICTURE_WIDTH).testTag(TAG)) {
                    YearReviewPoster(state, report(cases.first()), withAmounts)
                }
            }
        }

        listOf(true, false).forEach {
            withAmounts = it
            composeTestRule.waitForIdle()
            val picture = composeTestRule.onNodeWithTag(TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val year = composeTestRule.onNodeWithText("2026", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val unit = picture.width / PICTURE_WIDTH.value
            val moon = yearReviewPosterMoon(it)
            val center = Offset(picture.left + picture.width * moon.across, picture.top + moon.down.value * unit)
            val halo = Rect(center, moon.halo.value * unit)

            assertTrue(halo.top - picture.top >= TOP_ROOM.value * unit, "$halo is cut at the top of $picture")
            assertTrue(halo.right <= picture.right, "$halo is cut at the side of $picture")
            assertTrue(!halo.overlaps(year), "$halo is on the year at $year")
        }
    }

    /** Writes the two large rupee pictures to build/year-review-posters, to be looked at. */
    @Test
    @Config(qualifiers = "w480dp-h900dp-xxhdpi")
    fun largeRupeePicturesAreWrittenForReview() {
        val pictures =
            mapOf(
                "inr-1-25-crore" to Case(settings("INR", "₹", "comma-dot-in"), 1_250_000_000, 1_100_000_000),
                "inr-10-crore" to Case(settings("INR", "₹", "comma-dot-in"), 10_000_000_000, 9_500_000_000),
            )
        var case by mutableStateOf(pictures.values.first())
        val state = AppState()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                state.budgetDisplaySettings = case.settings
                Box(Modifier.width(PICTURE_WIDTH).testTag(TAG)) {
                    YearReviewPoster(state, report(case), includeAmounts = true)
                }
            }
        }
        val folder = File("build/year-review-posters").apply { mkdirs() }

        pictures.forEach { (name, next) ->
            case = next
            composeTestRule.waitForIdle()
            val picture = composeTestRule.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
            val file = File(folder, "$name.png")
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }

            assertTrue(file.length() > 0, file.absolutePath)
        }
    }

    @Test
    fun indianRupeesAreGroupedAsTheBudgetAsks() {
        val text = yearReviewWholeAmount(1_250_000_000, settings("INR", "₹", "comma-dot-in"))

        assertTrue("1,25,00,000" in text && "₹" in text, text)
    }

    @Test
    fun whatIsLeftAddsUpAfterRounding() {
        val lines = yearReviewPosterLines(report(Case(settings("USD", "$"), 1_050, 449)), includeAmounts = true)

        assertEquals(listOf(1_100L, 400L, 700L), lines.take(3).map { it.value })
    }

    @Test
    fun amountColoursReadOnBothNightSkies() {
        val dark = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, AccentChoice.ACTUAL_PURPLE)
        listOf(TandemSeason.WINTER_NIGHT, TandemSeason.SUMMER_NIGHT).forEach { season ->
            val scenery = tandemScenery(season, dark)
            ColorVisionMode.entries.forEach { mode ->
                val inks = yearReviewPosterInks(mode, scenery)
                listOf(inks.moneyIn, inks.spent, inks.left, inks.over, TandemBicycle.lineOnDark).forEach { ink ->
                    listOf(scenery.skyTop, scenery.skyMiddle, scenery.skyHorizon).forEach {
                        assertTrue(wcagContrastRatio(ink, it) >= 4.5f, "$season $mode $ink on $it")
                    }
                }
                assertEquals(3, setOf(inks.moneyIn, inks.spent, inks.left).size)
            }
        }
    }

    /** Where a node is in pixels, without the clipping that would hide that it ran off. */
    private fun SemanticsNode.wholeBounds(): Rect =
        layoutInfo.coordinates.findRootCoordinates().localBoundingBoxOf(layoutInfo.coordinates, clipBounds = false)

    private fun Rect.isWithin(outer: Rect): Boolean =
        left >= outer.left && top >= outer.top && right <= outer.right && bottom <= outer.bottom

    /** Node bounds don't show glyphs clipped inside them; the text's own layout does. */
    private fun assertWhole(text: String) {
        val nodes = composeTestRule.onAllNodesWithText(text, useUnmergedTree = true)
        repeat(nodes.fetchSemanticsNodes().size) { index ->
            val layouts = mutableListOf<TextLayoutResult>()
            nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(1, layouts.single().lineCount, "$text wraps")
            // hasVisualOverflow is always true here: the layout this action rebuilds is as wide as its constraints.
            val layout = layouts.single()
            assertTrue(layout.multiParagraph.maxIntrinsicWidth <= layout.size.width + 1, "$text is cut")
            assertFalse(layout.didOverflowHeight, "$text is cut")
        }
    }

    private fun bounds(text: String): List<Rect> {
        val nodes = composeTestRule.onAllNodesWithText(text, useUnmergedTree = true)
        val count = nodes.fetchSemanticsNodes().size
        assertTrue(count > 0, "$text is missing")
        return List(count) { nodes[it].fetchSemanticsNode().wholeBounds() }
    }

    private fun settings(
        code: String,
        symbol: String,
        format: String = "comma-dot",
        position: String = "before",
        digits: Int = 2,
    ) = BudgetDisplaySettings(
        currencyCode = code,
        currencySymbol = symbol,
        currencyFractionDigits = digits,
        numberFormat = format,
        hideFraction = false,
        currencySymbolPosition = position,
        currencySpaceBetweenAmountAndSymbol = position == "after",
    )

    private fun report(case: Case) =
        YearReviewFigures(
            year = 2026,
            throughDate = "2026-12-31",
            incomeMinor = case.moneyIn,
            spendingMinor = case.spent,
            purchaseCount = if (case.counts) 380 else 0,
            purchaseDayCount = 239,
            months = emptyList(),
            categories = emptyList(),
            allCategorySpending = emptyList(),
            categoryPurchaseCounts = emptyList(),
            debtBalanceReductionMinor = null,
            payees = emptyList(),
            largestPurchases = emptyList(),
            smallestPurchase = null,
            mostExpensiveDay = null,
            leastExpensiveDay = null,
            weekdayPurchaseCounts = emptyList(),
            busiestDay = null,
            previousYear = null,
            netWorthChangeMinor = null,
            accountClassChanges = emptyList(),
            unconvertedTransactionCurrencies = emptySet(),
            missingRateCurrencies = emptySet(),
        )

    private companion object {
        const val TAG = "picture"
        const val PNG_QUALITY = 100
        val PICTURE_WIDTH = 400.dp
        const val LEAST_GAP = 23.5f

        /** The year, the title, three amounts with their labels and the footer. */
        const val LEAST_WORDS = 11
        val hasWords = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        val TOP_ROOM = 8.dp
    }
}
