@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad

private const val DECIMAL_KEY_NAME = "Decimal separator"

/** Opens the number field named [label] (the [index]th such one) and presses [keys] on its keypad, as a person would. */
internal fun ComposeContentTestRule.pressNumber(
    label: String,
    keys: String,
    index: Int = 0,
) {
    val field = onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[index]
    try {
        field.performScrollTo()
    } catch (_: AssertionError) {
        // A field outside a scrolling page, such as in a dialog, is already in view.
    }
    field.performClick()
    keys.forEach { key ->
        val name =
            when (key) {
                '.' -> DECIMAL_KEY_NAME
                '+' -> "Plus"
                else -> key.toString()
            }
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

/** [content] under a number keypad with its slot, as a screen with number fields has. */
@Composable
internal fun WithNumberKeypad(
    settings: BudgetDisplaySettings?,
    content: @Composable () -> Unit,
) {
    ProvideNumberKeypad(settings.numberSeparators()) {
        Column {
            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
            NumberKeypadSlot()
        }
    }
}

/** Opens the last number field named [label], the one on top when a dialog repeats a field of the page behind it, and presses [keys]. */
internal fun ComposeContentTestRule.pressTopNumber(
    label: String,
    keys: String,
) = pressNumber(label, keys, onAllNodes(hasContentDescription(label, substring = true) and hasClickAction()).fetchSemanticsNodes().size - 1)

/** Every vertical scroll area on screen as "value/maximum at bounds", so a failure says whether a page could scroll at all. */
internal fun ComposeContentTestRule.scrollSummary(): String =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .joinToString("; ", "scroll areas [", "]") { node ->
            val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
            "${range.value()}/${range.maxValue()} at ${node.boundsInRoot}"
        }
