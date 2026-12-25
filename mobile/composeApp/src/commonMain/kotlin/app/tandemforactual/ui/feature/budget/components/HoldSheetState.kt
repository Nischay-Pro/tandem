package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.feature.budget.suggestedHoldAmount

/** Visibility and amount of the hold-for-next-month sheet. */
@Stable
internal class HoldSheetState(
    showDialog: MutableState<Boolean>,
    mounted: MutableState<Boolean>,
    amountMinor: MutableState<Long>,
    keypadOpened: MutableState<Boolean> = mutableStateOf(false),
) {
    var showDialog by showDialog
    var mounted by mounted
    var amountMinor by amountMinor
    private var keypadOpened by keypadOpened

    /** True once for each opening of the sheet, so a keypad the person closed stays closed. */
    fun opensKeypad(): Boolean = !keypadOpened.also { keypadOpened = true }

    fun open(readyToAssignMinor: Long) {
        keypadOpened = false
        amountMinor = suggestedHoldAmount(readyToAssignMinor)
        showDialog = true
        mounted = true
    }
}

@Composable
internal fun rememberHoldSheetState(
    budgetId: String,
    monthId: String,
    readyToAssignMinor: Long,
): HoldSheetState {
    val showDialog = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val mounted = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val amountMinor = rememberSaveable(budgetId, monthId) { mutableStateOf(readyToAssignMinor.coerceAtLeast(0)) }
    val keypadOpened = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    return remember(showDialog, mounted, amountMinor, keypadOpened) { HoldSheetState(showDialog, mounted, amountMinor, keypadOpened) }
}
