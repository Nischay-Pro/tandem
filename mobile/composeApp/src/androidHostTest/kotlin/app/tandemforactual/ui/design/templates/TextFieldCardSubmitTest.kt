package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextFieldCardSubmitTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theKeyboardsDoneKeySubmitsAndAFocusedFieldTakesFocus() {
        var submitted = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TextFieldCard("Password", "secret", {}, TextFieldOptions(isSecret = true, onSubmit = { submitted++ }, autoFocus = true))
                TextFieldCard("Notes", "", {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Password").assertIsFocused().performImeAction()
        composeTestRule.onNodeWithContentDescription("Notes").assertIsNotFocused()

        assertEquals(1, submitted)
    }

    @Test
    fun submittingAddsADoneKeyUnlessTheFieldChoseItsOwnKeyboard() {
        val secret = textFieldKeyboardOptions(TextFieldOptions(isSecret = true, onSubmit = {}))
        assertEquals(ImeAction.Done, secret.imeAction)
        assertEquals(KeyboardType.Password, secret.keyboardType)
        assertEquals(KeyboardOptions.Default, textFieldKeyboardOptions(TextFieldOptions()))
        val own = KeyboardOptions(keyboardType = KeyboardType.Uri)
        assertEquals(own, textFieldKeyboardOptions(TextFieldOptions(keyboardOptions = own, onSubmit = {})))
    }

    @Test
    fun theRevealButtonNamesTheSecretItShows() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TextFieldCard("Backup passphrase", "secret", {}, TextFieldOptions(isSecret = true))
            }
        }

        composeTestRule.onNodeWithContentDescription("Show Backup passphrase").performClick()
        composeTestRule.onNodeWithContentDescription("Hide Backup passphrase").assertExists()
    }
}
