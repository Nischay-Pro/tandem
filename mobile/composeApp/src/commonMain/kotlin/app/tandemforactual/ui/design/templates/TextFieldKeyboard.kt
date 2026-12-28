package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization

private val SUBMIT_ACTIONS = setOf(ImeAction.Done, ImeAction.Go, ImeAction.Search)

/** The keyboard for a field: a secret one without suggestions, and a Done key when Enter submits the form. */
internal fun textFieldKeyboardOptions(options: TextFieldOptions): KeyboardOptions {
    val base =
        options.keyboardOptions ?: if (options.isSecret) {
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = options.secretKeyboardType,
            )
        } else {
            KeyboardOptions.Default
        }
    return if (options.onSubmit != null && options.keyboardOptions == null) base.copy(imeAction = ImeAction.Done) else base
}

internal fun textFieldKeyboardActionHandler(
    options: TextFieldOptions,
    imeAction: ImeAction,
    flushPending: () -> Unit,
): KeyboardActionHandler? {
    val submit = options.onSubmit
    return when {
        submit != null && imeAction in SUBMIT_ACTIONS -> {
            KeyboardActionHandler {
                flushPending()
                submit()
            }
        }

        submit != null -> {
            null
        }

        else -> {
            options.keyboardActions?.let { actions ->
                keyboardActionFor(actions, imeAction)?.let { callback ->
                    KeyboardActionHandler { performDefaultAction ->
                        flushPending()
                        val scope =
                            object : KeyboardActionScope {
                                override fun defaultKeyboardAction(imeAction: ImeAction) = performDefaultAction()
                            }
                        with(scope) { callback() }
                    }
                }
            }
        }
    }
}

private fun keyboardActionFor(
    actions: KeyboardActions,
    imeAction: ImeAction,
): (KeyboardActionScope.() -> Unit)? =
    when (imeAction) {
        ImeAction.Done -> actions.onDone
        ImeAction.Go -> actions.onGo
        ImeAction.Search -> actions.onSearch
        ImeAction.Send -> actions.onSend
        ImeAction.Next -> actions.onNext
        ImeAction.Previous -> actions.onPrevious
        else -> null
    }
