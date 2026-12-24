package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormActions
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormBody
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormFooter
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val WINDOW_HEIGHT = 923
private const val SMALL_WINDOW_HEIGHT = 520
private const val MINIMUM_KEYS = 12
private const val DOUBLE_TEXT = 2f

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h923dp")
class ScheduleFormKeypadFitsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var keypad: NumberKeypadState

    private fun show(fontScale: Float) {
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = IS_OPERATOR))
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    val session = TandemMobileSession(TandemApiClient(), null, { 0L })
                    ProvideNumberKeypad(DecimalSeparators('.', ',')) { shared ->
                        keypad = shared
                        Column(Modifier.fillMaxSize()) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                ScheduleFormBody(
                                    AppState(),
                                    session,
                                    draft,
                                    ScheduleFormOptions(emptyList(), emptyList(), emptyList()),
                                    shared,
                                )
                            }
                            ScheduleFormFooter(false, ScheduleFormActions("Save schedule") {}, shared) {}
                        }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        composeTestRule.waitForIdle()
    }

    private fun assertEveryKeyInsideTheWindow(windowHeight: Int = WINDOW_HEIGHT) {
        val pad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        val keys = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        val count = keys.fetchSemanticsNodes().size
        assertTrue(count >= MINIMUM_KEYS, "the keypad has its keys, found $count")
        repeat(count) { index ->
            val key = keys[index].getUnclippedBoundsInRoot()
            assertTrue(key.top >= pad.top && key.bottom <= pad.bottom, "key $index $key lies inside the keypad $pad")
            assertTrue(key.top >= 0.dp && key.bottom <= windowHeight.dp, "key $index $key lies inside the window")
        }
    }

    @Test
    fun everyKeyLiesInsideTheWindowInTheScheduleForm() {
        show(1f)
        assertEveryKeyInsideTheWindow()
    }

    @Test
    fun everyKeyLiesInsideTheWindowAtDoubleTextSize() {
        show(DOUBLE_TEXT)
        assertEveryKeyInsideTheWindow()
    }

    private fun assertFormStillUsable() {
        assertEveryKeyInsideTheWindow(SMALL_WINDOW_HEIGHT)
        val pad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        val amount = composeTestRule.onAllNodesWithText("Amount")[0].getUnclippedBoundsInRoot()
        assertTrue(amount.top >= 0.dp && amount.bottom <= pad.top, "the amount label $amount is visible above the keypad $pad")
        listOf("Save schedule", "Cancel").forEach { label ->
            val button = composeTestRule.onAllNodes(hasContentDescription(label) or hasText(label))[0].getUnclippedBoundsInRoot()
            assertTrue(button.top >= 0.dp && button.bottom <= SMALL_WINDOW_HEIGHT.dp, "$label $button lies inside the window")
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h520dp")
    fun theFormStaysUsableInTheSmallestWindow() {
        show(1f)
        assertFormStillUsable()
    }

    @Test
    @Config(qualifiers = "w320dp-h520dp")
    fun theFormStaysUsableInTheSmallestWindowAtDoubleTextSize() {
        show(DOUBLE_TEXT)
        assertFormStillUsable()
    }
}
