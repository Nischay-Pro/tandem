package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

private val FlagSaver =
    Saver<MutableState<Boolean>, Any>(
        save = { listOf(it.value) },
        restore = { saved -> readSaved(saved) { mutableStateOf(bool()) } },
    )

private val TextSaver =
    Saver<MutableState<String>, Any>(
        save = { listOf(it.value) },
        restore = { saved -> readSaved(saved) { mutableStateOf(string()) } },
    )

private val NullableTextSaver =
    Saver<MutableState<String?>, Any>(
        save = { listOf(it.value) },
        restore = { saved -> readSaved(saved) { mutableStateOf(nullableString()) } },
    )

/** A yes/no that outlives the app's process, only for [budgetId]. */
@Composable
internal fun rememberBudgetFlag(
    budgetId: String,
    vararg inputs: Any?,
    init: () -> Boolean = { false },
): MutableState<Boolean> = rememberSaveable(*inputs, saver = FlagSaver.forBudget(budgetId)) { mutableStateOf(init()) }

/** Typed text that outlives the app's process, only for [budgetId]. */
@Composable
internal fun rememberBudgetText(
    budgetId: String,
    vararg inputs: Any?,
    init: () -> String = { "" },
): MutableState<String> = rememberSaveable(*inputs, saver = TextSaver.forBudget(budgetId)) { mutableStateOf(init()) }

/** A chosen id, or none, that outlives the app's process, only for [budgetId]. */
@Composable
internal fun rememberBudgetChoice(
    budgetId: String,
    vararg inputs: Any?,
    init: () -> String? = { null },
): MutableState<String?> = rememberSaveable(*inputs, saver = NullableTextSaver.forBudget(budgetId)) { mutableStateOf(init()) }
