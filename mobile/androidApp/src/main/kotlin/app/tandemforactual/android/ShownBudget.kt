package app.tandemforactual.android

import android.app.NotificationManager
import android.content.Context
import app.tandemforactual.android.watch.PhoneWatch
import app.tandemforactual.ui.core.watch.WatchPairing

/** Clears a budget whose owner is no longer signed in from notifications, widgets and the watch at once. */
internal fun clearShownBudget(context: Context) {
    context.getSystemService(NotificationManager::class.java)?.cancelAll()
    WatchPairing.clearOpenSummary()
    TandemWidgets.refresh(context)
    PhoneWatch.refresh(context)
}
