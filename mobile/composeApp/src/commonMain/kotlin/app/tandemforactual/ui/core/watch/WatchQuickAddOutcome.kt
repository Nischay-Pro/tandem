package app.tandemforactual.ui.core.watch

import app.tandemforactual.ui.core.automation.AutomatedTransaction
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.watch.WatchQuickAddResult

/** [readOnly] when the entry was refused because the budget is read-only, so the phone can say so outside the app. */
class WatchQuickAddOutcome(
    val result: WatchQuickAddResult,
    val target: AutomationTarget? = null,
    val added: AutomatedTransaction? = null,
    val readOnly: Boolean = false,
)
