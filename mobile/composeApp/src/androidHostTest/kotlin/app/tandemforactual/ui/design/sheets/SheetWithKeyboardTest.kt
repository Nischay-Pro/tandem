package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.SHEET_CARD_BODY_TAG
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KEYBOARD_PX = 400

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w923dp-h411dp-land")
class SheetWithKeyboardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showNoteSheet() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalKeyboardInsetOverride provides KEYBOARD_PX) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    TandemTaskSheet(visible = true, onDismissRequest = {}, onDismissed = {}) {
                        SheetCard(
                            header = { TandemModalHeader("Month note", onClose = {}) },
                            actions = { TandemActionButton("Save", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = {}) },
                        ) {
                            TextFieldCard("Note", "Rent due on the 3rd", {})
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theLineBeingTypedStaysInViewWithTheKeyboardUp() {
        showNoteSheet()

        composeTestRule.onNodeWithText("Rent due on the 3rd").assertIsDisplayed()
    }

    @Test
    fun theActionsScrollWithTheBodyWhileTheKeyboardCrampsTheWindow() {
        showNoteSheet()

        composeTestRule.onNodeWithText("Save").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Save").assertIsInBody()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertIsInBody() {
        composeTestRule.onNode(hasText("Save") and hasAnyAncestor(hasTestTag(SHEET_CARD_BODY_TAG))).assertIsDisplayed()
    }
}
