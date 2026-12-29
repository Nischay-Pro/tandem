@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.money.OneLineAmountText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewAmountsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var amount by mutableStateOf("")
    private var scale by mutableStateOf(1f)

    @Test
    fun aLabelAndAHugeAmountNeverCollideWrapOrLeaveThePage() {
        composeTestRule.setContent {
            Page {
                YearReviewPair(
                    first = { Text("Left after spending", Modifier.testTag(LABEL), fontSize = TandemTypography.body) },
                    second = {
                        YearReviewOneLine(amount, TandemTypography.cardTitle, Color.Black, Modifier.testTag(AMOUNT))
                    },
                )
            }
        }
        everyCase {
            val page = bounds(PAGE)
            val label = bounds(LABEL)
            val figure = bounds(AMOUNT)
            assertOneLine()
            assertTrue(figure.right <= page.right, "$amount at $scale is pushed out")
            val beside = figure.top < label.bottom
            if (beside) assertTrue(figure.left - label.right >= minimumGap, "$amount at $scale crowds its label")
            if (!beside) assertTrue(figure.top >= label.bottom, "$amount at $scale overlaps its label")
        }
    }

    @Test
    fun aHugeAmountBesideArtStaysWholeOrGoesBelowIt() {
        composeTestRule.setContent {
            Page {
                YearReviewBeside(
                    figure = amount,
                    figureStyle = TextStyle(fontSize = TandemTypography.amountField),
                    artSize = ART_SIZE,
                    art = { Box(Modifier.size(ART_SIZE).testTag(LABEL)) },
                ) { space ->
                    Column(space) {
                        YearReviewOneLine(amount, TandemTypography.amountField, Color.Black, Modifier.testTag(AMOUNT))
                    }
                }
            }
        }
        everyCase {
            val art = bounds(LABEL)
            val figure = bounds(AMOUNT)
            assertOneLine()
            assertTrue(figure.right <= bounds(PAGE).right, "$amount at $scale is pushed out")
            val beside = figure.top < art.bottom
            if (beside) assertTrue(figure.left - art.right >= minimumGap, "$amount at $scale crowds the art")
        }
    }

    @Test
    fun aRevealedAmountStaysWholeOnOneLine() {
        var layout: TextLayoutResult? = null
        composeTestRule.setContent {
            Page {
                OneLineAmountText(AnnotatedString(amount), Modifier, Color.Black, TandemTypography.posterFigure, null, null) { layout = it }
            }
        }
        everyCase {
            val shown = requireNotNull(layout)
            assertEquals(1, shown.lineCount, "$amount at $scale wraps")
            assertFalse(shown.hasVisualOverflow, "$amount at $scale is cut")
        }
    }

    @Test
    fun tappingAHiddenHeroFigureRevealsItOnOneLine() {
        val state = AppState()
        state.privacyModeEnabled = true
        state.budgetDisplaySettings = RUPEES
        composeTestRule.setContent {
            Page { YearReviewAmountFigure(state, TWELVE_AND_A_HALF_CRORE) }
        }

        listOf(1f, 2f).forEach { textScale ->
            composeTestRule.runOnIdle { scale = textScale }
            composeTestRule.waitForIdle()
            val figure = composeTestRule.onNode(hasClickAction())
            val masked = figure.fetchSemanticsNode().size.height
            figure.performClick()
            composeTestRule.waitForIdle()
            val revealed = figure.fetchSemanticsNode().size.height
            assertTrue(revealed <= masked + 1, "revealed wraps at $scale: $revealed over $masked")
            figure.performClick()
        }
    }

    @Test
    fun tappingAHiddenTicketAmountRevealsItOnOneLine() {
        val state = AppState()
        state.privacyModeEnabled = true
        composeTestRule.setContent {
            Page { YearReviewTicketAmount(state, "₹12,50,00,000.00") }
        }

        listOf(1f, 2f).forEach { textScale ->
            composeTestRule.runOnIdle { scale = textScale }
            composeTestRule.waitForIdle()
            val figure = composeTestRule.onNode(hasClickAction())
            val masked = figure.fetchSemanticsNode().size.height
            figure.performClick()
            composeTestRule.waitForIdle()
            val revealed = figure.fetchSemanticsNode().size.height
            assertTrue(revealed <= masked + 1, "revealed wraps at $scale: $revealed over $masked")
            figure.performClick()
        }
    }

    @Test
    fun longAmountsStayOnOneLineOnceHidingIsTurnedOff() {
        val state = AppState()
        state.privacyModeEnabled = true
        state.budgetDisplaySettings = RUPEES
        composeTestRule.setContent {
            Page {
                Column {
                    YearReviewAmountFigure(state, TWELVE_AND_A_HALF_CRORE * 1_000, Modifier.testTag(AMOUNT))
                    Box(Modifier.testTag(LABEL)) { YearReviewTicketAmount(state, "₹12,50,00,00,00,000.00") }
                }
            }
        }

        listOf(1f, 2f).forEach { textScale ->
            composeTestRule.runOnIdle {
                scale = textScale
                state.privacyModeEnabled = true
            }
            composeTestRule.waitForIdle()
            val masked = listOf(bounds(AMOUNT).height, bounds(LABEL).height)
            composeTestRule.runOnIdle { state.privacyModeEnabled = false }
            composeTestRule.waitForIdle()
            val shown = listOf(bounds(AMOUNT).height, bounds(LABEL).height)
            shown.zip(masked).forEach { (now, before) ->
                assertTrue(now <= before + 1, "shown wraps at $textScale: $now over $before")
            }
        }
    }

    @Test
    fun enterRevealsAndHidesAFocusedHiddenFigure() {
        val full = hiddenHeroFigure(InputMode.Keyboard)
        val figure = composeTestRule.onNode(hasClickAction())
        figure.requestFocus()

        figure.performKeyInput { pressKey(Key.Enter) }
        figure.assertContentDescriptionEquals(full).assertIsFocused()

        figure.performKeyInput { pressKey(Key.Enter) }
        figure.assertIsFocused()
        composeTestRule.onNodeWithContentDescription(full).assertDoesNotExist()
    }

    @Test
    fun aHoveredFigureStaysRevealedWhileThePointerMovesOverIt() {
        val full = hiddenHeroFigure(InputMode.Touch)
        val figure = composeTestRule.onNode(hasClickAction())
        val mask = figure.fetchSemanticsNode().size

        figure.performMouseInput { moveTo(Offset(1f, 1f)) }
        figure.assertContentDescriptionEquals(full)
        listOf(
            Offset(mask.width - 1f, 1f),
            Offset(mask.width - 1f, mask.height - 1f),
            Offset(1f, mask.height - 1f),
        ).forEach { at ->
            figure.performMouseInput { moveTo(at) }
            figure.assertContentDescriptionEquals(full)
        }
    }

    /** A hidden hero figure on the page, and the amount it says once revealed. */
    private fun hiddenHeroFigure(mode: InputMode): String {
        val state = AppState()
        state.privacyModeEnabled = true
        state.budgetDisplaySettings = RUPEES
        composeTestRule.setContent {
            val input = LocalInputModeManager.current
            SideEffect { input.requestInputMode(mode) }
            Page { YearReviewAmountFigure(state, TWELVE_AND_A_HALF_CRORE) }
        }
        composeTestRule.waitForIdle()
        return state.formatCurrency(TWELVE_AND_A_HALF_CRORE)
    }

    @Test
    fun shortWordsStayOnOneLine() {
        amount = "1.00"
        composeTestRule.setContent {
            Page {
                YearReviewPair(
                    first = { Text("Left", Modifier.testTag(LABEL)) },
                    second = { Text(amount, Modifier.testTag(AMOUNT)) },
                )
            }
        }
        composeTestRule.onNodeWithText("1.00").assertExists()
        assertEquals(bounds(LABEL).top, bounds(AMOUNT).top)
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(PAGE_WIDTH).testTag(PAGE)) { content() }
            }
        }
    }

    private fun everyCase(check: () -> Unit) {
        listOf(1f, 2f).forEach { textScale ->
            AMOUNTS.forEach { value ->
                composeTestRule.runOnIdle {
                    scale = textScale
                    amount = value
                }
                composeTestRule.waitForIdle()
                check()
            }
        }
    }

    private fun bounds(tag: String) = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun assertOneLine() {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule
            .onNodeWithTag(AMOUNT, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount, "$amount at $scale wraps")
        assertFalse(layouts.single().hasVisualOverflow, "$amount at $scale is cut")
    }

    private val minimumGap get() = with(composeTestRule.density) { 16.dp.toPx() } - 1f

    private companion object {
        const val PAGE = "page"
        const val LABEL = "label"
        const val AMOUNT = "amount"
        val PAGE_WIDTH = 312.dp
        val ART_SIZE = 64.dp
        const val TWELVE_AND_A_HALF_CRORE = 12_500_000_000L
        val RUPEES =
            BudgetDisplaySettings(
                currencyCode = "INR",
                currencySymbol = "₹",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot-in",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
        val AMOUNTS =
            listOf(
                "2,000,000.00",
                "₹1,25,00,000.00",
                "₹10,00,00,000.00",
                "12,345,678,901.00",
                "12.345.678.901,00 €",
                "¥12,345,678,901",
            )
    }
}
