@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRouteEntry

/** Clears the message an earlier change left each time a transaction form opens, but not on the way back from its pickers. */
@Composable
internal fun TransactionFormMessageEffect(
    backStack: List<AppRouteEntry>,
    mobileSession: TandemMobileSession,
) {
    val form = backStack.lastOrNull { it.route.isTransactionForm() }
    LaunchedEffect(form) {
        if (form != null) mobileSession.reportTransactionWriteMessage(null)
    }
}
