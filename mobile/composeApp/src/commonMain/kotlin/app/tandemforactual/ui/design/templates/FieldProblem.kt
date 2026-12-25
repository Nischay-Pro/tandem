@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The one way a refused save names its field: the message sits under that field, the sheet scrolls to it, and it goes
 * when the field changes. Fields take part through [FormNumberField]'s `problem` or [ProblemField].
 */
@OptIn(ExperimentalFoundationApi::class)
internal class FieldProblem {
    val inView = BringIntoViewRequester()
    var fieldId by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<StringResource?>(null)
        private set
    var attempts by mutableIntStateOf(0)
        private set

    /** Marks [field] with [problem], or clears everything when there is none. */
    fun settle(
        problem: StringResource?,
        field: String?,
    ) {
        fieldId = problem?.let { field }
        message = problem
        attempts++
    }

    /** Clears the problem when it is [field]'s own; editing another field leaves it standing. */
    fun clearIf(field: String) {
        if (fieldId == field) {
            fieldId = null
            message = null
        }
    }
}

/** A [FieldProblem] that scrolls its field into view each time a save is refused; it starts over when [key] changes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberFieldProblem(key: Any? = Unit): FieldProblem {
    val problem = remember(key) { FieldProblem() }
    LaunchedEffect(problem.attempts) { if (problem.fieldId != null) problem.inView.bringIntoView() }
    return problem
}

/** [content], a field that isn't a number field, with [problem]'s message under it when it is the one at fault. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProblemField(
    problem: FieldProblem,
    id: String,
    content: @Composable (edited: () -> Unit) -> Unit,
) {
    val marked = problem.fieldId == id
    Column(if (marked) Modifier.bringIntoViewRequester(problem.inView) else Modifier) {
        content { problem.clearIf(id) }
        FieldErrorMessage(problem.message.takeIf { marked }?.let { stringResource(it) }, owner = FeedbackMessageOwner.Field(id))
    }
}
