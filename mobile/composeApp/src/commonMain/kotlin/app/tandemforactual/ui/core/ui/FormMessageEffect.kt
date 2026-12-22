@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.session.TandemMobileSession

/** Clears the message an earlier change left each time a [form] that saves a transaction opens; null while none is open. */
@Composable
internal fun FormMessageEffect(
    form: Any?,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(form) {
        if (form != null) mobileSession.reportTransactionWriteMessage(null)
    }
}
