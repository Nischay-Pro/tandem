package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Selects a number field's whole value when it gains focus, as Actual's amount inputs do, so typing replaces a
 * prefilled amount instead of adding to it. The tap that focused the field would collapse the selection, so the first
 * cursor-only change after focus is ignored.
 */
@Stable
internal class SelectAllOnFocus {
    private var selection by mutableStateOf<TextRange?>(null)
    private var composition by mutableStateOf<TextRange?>(null)
    private var selectingAll = false

    /** The field's value for [text], keeping the cursor or selection within it. */
    fun value(text: String): TextFieldValue =
        TextFieldValue(
            text,
            selection?.let { TextRange(it.start.coerceAtMost(text.length), it.end.coerceAtMost(text.length)) }
                ?: TextRange(text.length),
            composition?.takeIf { it.max <= text.length },
        )

    fun focusChanged(
        focused: Boolean,
        text: String,
    ) {
        selectingAll = focused && text.isNotEmpty()
        composition = null
        if (selectingAll) selection = TextRange(0, text.length)
    }

    /** Takes the field's [next] value and returns its text, keeping the whole value selected through the focusing tap. */
    fun change(
        current: TextFieldValue,
        next: TextFieldValue,
    ): String {
        val focusingTap = selectingAll && next.text == current.text && next.selection.collapsed
        selectingAll = false
        if (!focusingTap) {
            selection = next.selection
            composition = next.composition
        }
        return next.text
    }
}
