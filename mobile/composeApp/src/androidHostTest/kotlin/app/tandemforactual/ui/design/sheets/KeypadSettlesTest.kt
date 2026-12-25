@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.KeypadPortal
import app.tandemforactual.ui.design.templates.KeypadPortalHost
import app.tandemforactual.ui.design.templates.LocalKeypadPortal
import app.tandemforactual.ui.design.templates.NumberFieldSpec
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.NumberKind
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val HEIGHTS = (200..500 step 20).toList()
private const val PORTRAIT_WIDTH = 360
private const val LANDSCAPE_WIDTH = 800
private const val NARROW_LANDSCAPE_WIDTH = 640
private const val PANE_WIDTH = 480
private const val SETTLE_FRAMES = 20

private fun Modifier.counted(onMeasure: () -> Unit): Modifier =
    layout { measurable, constraints ->
        onMeasure()
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/** A sheet with a keypad open settles in every short window: after a few frames nothing recomposes or measures any more. */
@RunWith(RobolectricTestRunner::class)
class KeypadSettlesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var composed = 0
    private var measured = 0

    @OptIn(ExperimentalComposeUiApi::class)
    private fun assertSettlesAtEveryHeight(
        width: Int,
        portal: Boolean = false,
    ) {
        composeTestRule.mainClock.autoAdvance = false
        var height by mutableIntStateOf(HEIGHTS.first())
        var amount by mutableStateOf<String?>(null)
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                key(height) {
                    val info =
                        object : WindowInfo {
                            override val isWindowFocused = true
                            override val containerSize = IntSize((width * density).toInt(), (height * density).toInt())
                        }
                    val keypadPortal = remember { KeypadPortal() }
                    CompositionLocalProvider(LocalWindowInfo provides info, LocalKeypadPortal provides keypadPortal.takeIf { portal }) {
                        Box(Modifier.size(width.dp, height.dp)) {
                            if (portal) KeypadPortalHost(keypadPortal) { Text("Accounts") }
                            ProvideNumberKeypad(DecimalSeparators('.', ',')) { keypad ->
                                SideEffect { keypad.open("amount") }
                                SheetCard(
                                    modifier = Modifier.counted { measured++ },
                                    actions = {
                                        SideEffect { composed++ }
                                        NumberKeypadSlot()
                                        listOf("First button", "Second button").forEach {
                                            Box(Modifier.fillMaxWidth().height(56.dp)) { Text(it) }
                                        }
                                    },
                                ) {
                                    FormNumberField("amount", "Amount", NumberFieldSpec(NumberKind.MONEY, 2), amount, { amount = it })
                                }
                            }
                        }
                    }
                }
            }
        }
        HEIGHTS.forEach { next ->
            val before = measured
            height = next
            Snapshot.sendApplyNotifications()
            repeat(SETTLE_FRAMES) { composeTestRule.mainClock.advanceTimeByFrame() }
            if (next != HEIGHTS.first()) assertTrue(measured > before, "the sheet is laid out again at $width x $next")
            val (composedThen, measuredThen) = composed to measured
            repeat(SETTLE_FRAMES) { composeTestRule.mainClock.advanceTimeByFrame() }
            assertEquals(composedThen to measuredThen, composed to measured, "settled at $width x $next")
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun aPortraitSheetSettlesAtEveryShortHeight() = assertSettlesAtEveryHeight(PORTRAIT_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp", fontScale = 2f)
    fun aPortraitSheetSettlesAtEveryShortHeightAtBigText() = assertSettlesAtEveryHeight(PORTRAIT_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp")
    fun aLandscapeSheetSettlesAtEveryShortHeight() = assertSettlesAtEveryHeight(LANDSCAPE_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp", fontScale = 2f)
    fun aLandscapeSheetSettlesAtEveryShortHeightAtBigText() = assertSettlesAtEveryHeight(LANDSCAPE_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp")
    fun aNarrowLandscapeSheetWithTheKeypadBesideItSettlesAtEveryShortHeight() = assertSettlesAtEveryHeight(NARROW_LANDSCAPE_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp", fontScale = 2f)
    fun aNarrowLandscapeSheetWithTheKeypadBesideItSettlesAtBigText() = assertSettlesAtEveryHeight(NARROW_LANDSCAPE_WIDTH)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp")
    fun aDetailPaneWithTheKeypadInTheListPanesPlaceSettlesAtEveryShortHeight() = assertSettlesAtEveryHeight(PANE_WIDTH, portal = true)

    @Test
    @Config(qualifiers = "en-rUS-w800dp-h640dp", fontScale = 2f)
    fun aDetailPaneWithTheKeypadInTheListPanesPlaceSettlesAtBigText() = assertSettlesAtEveryHeight(PANE_WIDTH, portal = true)
}
