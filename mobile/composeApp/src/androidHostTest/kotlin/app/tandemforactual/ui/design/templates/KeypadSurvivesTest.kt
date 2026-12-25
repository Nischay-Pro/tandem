@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val AMOUNT = NumberFieldSpec(NumberKind.MONEY, 2)

/** A form keeps what was typed when its window crosses a size where the keypad moves, and Back closes the keypad before the sheet. */
@RunWith(RobolectricTestRunner::class)
class KeypadSurvivesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun keypadShown() = composeTestRule.onAllNodesWithTag(AMOUNT_KEYPAD_TAG).fetchSemanticsNodes().any { it.size.height > 0 }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun aFormKeepsItsStateWhenTheWindowCrossesBothSizesWhileTyping() {
        var width by mutableIntStateOf(360)
        var height by mutableIntStateOf(700)
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            val info =
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize = IntSize((width * density).toInt(), (height * density).toInt())
                }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalWindowInfo provides info) {
                    Box(Modifier.size(width.dp, height.dp)) {
                        ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                            KeypadBesideWhenShort(Modifier.size(width.dp, height.dp)) {
                                Column {
                                    var taps by remember { mutableIntStateOf(0) }
                                    var amount by remember { mutableStateOf<String?>(null) }
                                    Text("Taps $taps", Modifier.clickable { taps++ })
                                    FormNumberField("amount", "Amount", AMOUNT, amount, { amount = it })
                                    NumberKeypadSlot()
                                }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("Taps 0").performClick()
        composeTestRule.pressNumber("Amount", "42")
        val typed = composeTestRule.numberFieldText("Amount")
        listOf(360 to 400, 800 to 400, 640 to 400, 800 to 700, 360 to 700).forEach { (nextWidth, nextHeight) ->
            composeTestRule.runOnIdle {
                width = nextWidth
                height = nextHeight
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Taps 1").assertExists()
            assertEquals(typed, composeTestRule.numberFieldText("Amount"), "the amount at $nextWidth x $nextHeight")
            assertEquals(true, keypadShown(), "the keypad stays open at $nextWidth x $nextHeight")
        }
    }

    @Test
    fun backClosesTheKeypadFirstAndThenTheSheet() {
        var dismissRequests = 0
        lateinit var back: androidx.activity.OnBackPressedDispatcher
        composeTestRule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(
                    visible = true,
                    onDismissRequest = { dismissRequests++ },
                    onDismissed = {},
                    fullScreen = true,
                    inWindow = true,
                ) {
                    ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                        var amount by remember { mutableStateOf<String?>(null) }
                        Column {
                            FormNumberField("amount", "Amount", AMOUNT, amount, { amount = it })
                            NumberKeypadSlot()
                        }
                    }
                }
            }
        }
        composeTestRule.pressNumber("Amount", "4")
        composeTestRule.runOnIdle { back.onBackPressed() }
        composeTestRule.waitForIdle()
        assertEquals(0, dismissRequests, "the first Back closes only the keypad")
        composeTestRule.onAllNodesWithTag(AMOUNT_KEYPAD_TAG).assertCountEquals(0)
        composeTestRule.runOnIdle { back.onBackPressed() }
        composeTestRule.waitForIdle()
        assertEquals(1, dismissRequests, "the second Back closes the sheet")
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun assertKeysAreWideEnoughAtTheSmallestBesideWindow() {
        val width = 530
        val height = 360
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            val info =
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize = IntSize((width * density).toInt(), (height * density).toInt())
                }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalWindowInfo provides info) {
                    Box(Modifier.size(width.dp, height.dp)) {
                        ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                            SheetCard(
                                actions = {
                                    NumberKeypadSlot()
                                    Text("Save")
                                },
                            ) {
                                var amount by remember { mutableStateOf<String?>(null) }
                                FormNumberField("amount", "Amount", AMOUNT, amount, { amount = it })
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.pressNumber("Amount", "1")
        "0123456789".forEach { digit ->
            val bounds =
                composeTestRule
                    .onNode(
                        hasText(digit.toString()) and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)),
                    ).getUnclippedBoundsInRoot()
            assertTrue(bounds.width >= 48.dp && bounds.height >= 48.dp, "the $digit key is ${bounds.width} x ${bounds.height}")
        }
        assertEquals(280.dp, keypadSideWidth(530.dp))
        assertEquals(null, keypadSideWidth(529.dp))
    }

    @Test
    @Config(qualifiers = "en-rUS-w530dp-h360dp")
    fun everyKeyIsAtLeast48DpWideInTheCardAtTheSmallestBesideWindow() = assertKeysAreWideEnoughAtTheSmallestBesideWindow()

    @Test
    @Config(qualifiers = "en-rUS-w530dp-h360dp", fontScale = 2f)
    fun everyKeyIsAtLeast48DpWideInTheCardAtTheSmallestBesideWindowAtBigText() = assertKeysAreWideEnoughAtTheSmallestBesideWindow()

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    @Config(qualifiers = "en-rUS-w530dp-h360dp", fontScale = 2f)
    fun theKeypadInTheNarrowestListPaneKeepsEveryKey48DpWide() {
        val width = 280
        val height = 360
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            val info =
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize = IntSize((width * density).toInt(), (height * density).toInt())
                }
            val portal = remember { KeypadPortal() }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalWindowInfo provides info, LocalKeypadPortal provides portal) {
                    Box(Modifier.size(width.dp, height.dp)) {
                        KeypadPortalHost(portal) { Text("Accounts") }
                        ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                            SheetCard(actions = { NumberKeypadSlot() }) {
                                var amount by remember { mutableStateOf<String?>(null) }
                                FormNumberField("amount", "Amount", AMOUNT, amount, { amount = it })
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.pressNumber("Amount", "1")
        "0123456789".forEach { digit ->
            val bounds =
                composeTestRule
                    .onNode(hasText(digit.toString()) and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
                    .getUnclippedBoundsInRoot()
            assertTrue(bounds.width >= 48.dp && bounds.height >= 48.dp, "the $digit key is ${bounds.width} x ${bounds.height}")
        }
    }
}
