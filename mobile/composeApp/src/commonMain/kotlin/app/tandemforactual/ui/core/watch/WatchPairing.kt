package app.tandemforactual.ui.core.watch

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.platform.WatchLink
import app.tandemforactual.watch.WatchSummary
import kotlinx.coroutines.flow.MutableStateFlow

/** A paired Wear OS watch. Foreground summaries use Tandem's open session; background refreshes use the Android Data Layer. */
object WatchPairing : WatchLink {
    /** Whether a paired watch has Tandem installed, so Settings offers the Watch page. */
    val available = MutableStateFlow(false)

    /** Whether Tandem is foregrounded with its current budget unlocked, as observed by the app shell. */
    val phoneBudgetOpen = MutableStateFlow(false)

    /** The latest summary built from that open session, kept for a watch's explicit refresh request. */
    val openSummary = MutableStateFlow<WatchSummary?>(null)
    val openSummaryReady = MutableStateFlow(false)

    override val paired = available

    /** Asks the platform to send the watch a fresh summary, such as after a watch setting changed. */
    var refresh: () -> Unit = {}

    /** Sends a summary built from Tandem's unlocked foreground budget session. */
    var publishOpenSummary: (WatchSummary?) -> Unit = {}

    /** The encrypted budget's database while Tandem has it unlocked, so a watch entry goes straight into it. */
    var unlockedBudget: (budgetId: String) -> TandemDatabase? = { null }

    /** Tells Tandem a watch entry went into the unlocked budget, so it syncs. */
    var unlockedBudgetChanged: () -> Unit = {}

    fun updateOpenSummary(summary: WatchSummary?) {
        openSummary.value = summary
        openSummaryReady.value = true
        publishOpenSummary(summary)
    }

    fun clearOpenSummary() {
        openSummary.value = null
        openSummaryReady.value = false
    }

    override fun sendSummary(json: String) = Unit
}
