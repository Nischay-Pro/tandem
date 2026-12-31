@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ShowMoreToggle
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_templates_more_messages
import org.jetbrains.compose.resources.pluralStringResource

private const val FOLDED_PROBLEMS = 4

/** What is wrong with the templates, as Actual lists it; past [FOLDED_PROBLEMS] the rest folds behind "Show more". */
@Composable
internal fun GoalTemplateProblems(messages: List<String>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val more = messages.size - FOLDED_PROBLEMS
    val shown = if (expanded) messages else messages.take(FOLDED_PROBLEMS)
    val rest =
        if (more > 0 && !expanded) "\n\n" + pluralStringResource(Res.plurals.budget_templates_more_messages, more, more) else ""
    Column {
        InlineMessage(shown.joinToString("\n\n") + rest, InlineMessageKind.WARNING)
        if (more > 0) {
            ShowMoreToggle(expanded) { expanded = !expanded }
        }
    }
}
