@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.rememberBudgetFlag

/**
 * Runs [reset] each time a sheet opens, except when the system restored it already open, so what was typed stays. Whether
 * it was open outlives the app's process.
 */
@Composable
internal fun OnOpened(
    visible: Boolean,
    budgetId: String,
    key: String,
    reset: () -> Unit,
) {
    var wasVisible by rememberBudgetFlag(budgetId, key) { visible }
    LaunchedEffect(visible) {
        if (visible && !wasVisible) reset()
        wasVisible = visible
    }
}
