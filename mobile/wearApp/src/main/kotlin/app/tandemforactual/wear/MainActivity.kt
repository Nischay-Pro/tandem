package app.tandemforactual.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.lifecycleScope
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.link.PhoneLink
import app.tandemforactual.wear.link.QuickAdds
import app.tandemforactual.wear.ui.TandemWearApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val quickAddRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = WatchStore.load(this)
        if (savedInstanceState == null && opensQuickAdd(intent)) quickAddRequests.intValue++
        setContent {
            TandemWearApp(
                summaryFlow = store.summary,
                queueFlow = store.queue,
                phoneFlow = store.phoneHasTandem,
                quickAddRequest = quickAddRequests.intValue,
                onAdd = { amount, categoryId, payee -> QuickAdds.add(this, amount, categoryId, payee) },
                onRefresh = { refresh() },
                onSendNow = { QuickAdds.sendNow(this) },
                onInstallOnPhone = { PhoneLink(this).openStoreOnPhone() },
            )
        }
        refresh()
    }

    /** The tile's Add brings a running app forward with a new intent rather than starting it again. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (opensQuickAdd(intent)) quickAddRequests.intValue++
    }

    /** Reads what the phone last put in the Data Layer and asks it for a fresh summary. */
    private fun refresh() {
        lifecycleScope.launch {
            try {
                val link = PhoneLink(this@MainActivity)
                WatchStore.phoneChecked(link.phoneHasTandem())
                val stored = link.storedSummary()
                if (WatchStore.saveSummary(stored)) WatchSurfaces.refresh(this@MainActivity)
                QuickAdds.summaryArrived(this@MainActivity)
                link.requestSummary()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_QUICK_ADD = "quick-add"

        fun opensQuickAdd(intent: Intent?): Boolean = intent?.getStringExtra(EXTRA_OPEN) == OPEN_QUICK_ADD
    }
}
