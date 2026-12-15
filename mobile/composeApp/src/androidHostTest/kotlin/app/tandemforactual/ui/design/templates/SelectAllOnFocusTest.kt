package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelectAllOnFocusTest {
    @Test
    fun focusingSelectsTheWholeValueThroughTheFocusingTap() {
        val field = SelectAllOnFocus()
        assertEquals(TextRange(5), field.value("40.00").selection)

        field.focusChanged(true, "40.00")
        val selected = field.value("40.00")
        assertEquals(TextRange(0, 5), selected.selection)

        assertEquals("40.00", field.change(selected, TextFieldValue("40.00", TextRange(2))))
        assertEquals(TextRange(0, 5), field.value("40.00").selection)

        field.change(selected, TextFieldValue("40.00", TextRange(3)))
        assertEquals(TextRange(3), field.value("40.00").selection)
    }

    @Test
    fun typingReplacesTheSelectedValue() {
        val field = SelectAllOnFocus()
        field.focusChanged(true, "40.00")

        assertEquals("4", field.change(field.value("40.00"), TextFieldValue("4", TextRange(1), TextRange(0, 1))))
        val typed = field.value("4")
        assertEquals(TextRange(1), typed.selection)
        assertEquals(TextRange(0, 1), typed.composition)
        assertNull(field.value("").composition)
        assertEquals(TextRange(0), field.value("").selection)
    }

    @Test
    fun anEmptyOrBlurredFieldSelectsNothing() {
        val field = SelectAllOnFocus()
        field.focusChanged(true, "")
        field.change(field.value(""), TextFieldValue("", TextRange(0)))
        assertEquals(TextRange(0), field.value("").selection)

        val blurred = SelectAllOnFocus()
        blurred.focusChanged(false, "12")
        assertEquals(TextRange(2), blurred.value("12").selection)
    }

    @Test
    fun amountAndNumberFieldsSelectOnFocus() {
        assertTrue(TextFieldOptions(amountFractionDigits = 2).selectsAllOnFocus)
        assertTrue(TextFieldOptions(currencySymbol = "$").selectsAllOnFocus)
        assertTrue(TextFieldOptions(large = true).selectsAllOnFocus)
        assertTrue(TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)).selectsAllOnFocus)
        assertTrue(TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)).selectsAllOnFocus)
        assertFalse(TextFieldOptions().selectsAllOnFocus)
        val pin = TextFieldOptions(isSecret = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        assertFalse(pin.selectsAllOnFocus)
    }
}
