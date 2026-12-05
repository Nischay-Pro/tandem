@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.tagsMatching
import app.tandemforactual.ui.core.tags.completeNoteTag
import app.tandemforactual.ui.core.tags.noteTagWordAt
import app.tandemforactual.ui.core.tags.tagColor
import app.tandemforactual.ui.design.inputs.TagPill
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit

/** A notes field that offers the budget's saved tags while a `#tag` is being typed, as Actual's notes field does. */
@Composable
internal fun TagNotesField(
    label: String,
    notes: String,
    onNotesChange: (String) -> Unit,
    tags: List<BudgetTag>,
    options: TextFieldOptions,
) {
    var field by remember { mutableStateOf(TextFieldValue(notes, TextRange(notes.length))) }
    if (field.text != notes) field = TextFieldValue(notes, TextRange(notes.length))
    var focused by remember { mutableStateOf(false) }
    val word = noteTagWordAt(field)
    val suggestions = if (word == null || !focused) emptyList() else tags.tagsMatching(word.query).take(MAX_SUGGESTIONS)
    var shown by remember { mutableStateOf(suggestions) }
    if (suggestions.isNotEmpty() && suggestions != shown) shown = suggestions
    Column {
        TextFieldCard(
            label,
            field,
            {
                field = it
                if (it.text != notes) onNotesChange(it.text)
            },
            options.copy(
                onFocusedChange = {
                    focused = it
                    options.onFocusedChange?.invoke(it)
                },
            ),
        )
        AnimatedVisibility(
            visible = suggestions.isNotEmpty(),
            enter = tandemRevealEnter(tandemReduceMotion),
            exit = tandemRevealExit(tandemReduceMotion),
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = TandemSpacing.small),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shown.forEach { tag ->
                    TagPill(tag.name, tagColor(tag.color), hidden = tag.hidden) {
                        val current = noteTagWordAt(field) ?: return@TagPill
                        field = completeNoteTag(field, current, tag.name)
                        onNotesChange(field.text)
                    }
                }
            }
        }
    }
}

private const val MAX_SUGGESTIONS = 12
