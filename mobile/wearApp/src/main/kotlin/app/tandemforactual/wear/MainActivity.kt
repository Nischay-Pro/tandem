package app.tandemforactual.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.link.QuickAdds
import app.tandemforactual.wear.link.SummaryPulls
import app.tandemforactual.wear.link.WatchLink
import app.tandemforactual.wear.ui.LinkActions
import app.tandemforactual.wear.ui.LinkFlows
import app.tandemforactual.wear.ui.TandemWearApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val quickAddRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = WatchStore.load(this)
        if (savedInstanceState == null && opensQuickAdd(intent)) quickAddRequests.intValue++
        if (store.linkStatus.value != LinkStatus.UNLINKED) SummaryPulls.schedule(this)
        setContent {
            TandemWearApp(
                summaryFlow = store.summary,
                queueFlow = store.queue,
                linkFlows =
                    LinkFlows(
                        store.linkStatus,
                        store.lastContactAt,
                        store.connected,
                        store.unlinkLosses.lost,
                        store.unlinkLosses::dismiss,
                        store.refusals.messages,
                        store.refusals::dismiss,
                    ),
                quickAddRequest = quickAddRequests.intValue,
                onAdd = { amount, categoryId, payee, budgetTag -> QuickAdds.add(this, amount, categoryId, payee, budgetTag) },
                onRefresh = { lifecycleScope.launch { WatchLink.pull(this@MainActivity, force = true) } },
                onSendNow = { QuickAdds.sendNow(this) },
                link =
                    LinkActions(
                        pair = { method, show -> WatchLink.pair(this, method, show) },
                        unlink = { WatchLink.unlink(this) },
                    ),
            )
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { WatchLink.stayConnected(this@MainActivity) } }
    }

    /** The tile's Add brings a running app forward with a new intent rather than starting it again. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (opensQuickAdd(intent)) quickAddRequests.intValue++
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_QUICK_ADD = "quick-add"

        fun opensQuickAdd(intent: Intent?): Boolean = intent?.getStringExtra(EXTRA_OPEN) == OPEN_QUICK_ADD
    }
}
