package app.tandemforactual.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

private const val DECIMAL_KEY_NAME = "Decimal separator"

/** Opens the number field named [label] (the [index]th such one) and presses [keys] on its keypad, as a person would. */
internal fun ComposeContentTestRule.pressNumber(
    label: String,
    keys: String,
    index: Int = 0,
) {
    onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[index].performScrollTo().performClick()
    keys.forEach { key ->
        val name = if (key == '.') DECIMAL_KEY_NAME else key.toString()
        onNode(hasContentDescription(name) and hasClickAction()).performClick()
    }
}

/** What the number field named [label] (the [index]th such one) says it holds, "Label: value". */
internal fun ComposeContentTestRule.numberFieldText(
    label: String,
    index: Int = 0,
): String =
    onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[index]
        .fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription]
        .first()
