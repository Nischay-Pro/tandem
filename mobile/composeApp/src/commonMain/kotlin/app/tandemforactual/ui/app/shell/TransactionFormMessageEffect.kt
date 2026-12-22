@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.isTransactionForm
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.ui.FormMessageEffect

/** Clears the message an earlier change left each time a transaction form or a shared bill payment opens, but not on the way back from its pickers. */
@Composable
internal fun TransactionFormMessageEffect(
    backStack: List<AppRouteEntry>,
    mobileSession: TandemMobileSession,
) {
    val form = backStack.lastOrNull { it.route.isTransactionForm() || it.route == AppRoute.SHARED_BILL_PAYMENT }
    FormMessageEffect(form, mobileSession)
}
