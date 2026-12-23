package app.tandemforactual.android.watch

import android.content.Context
import app.tandemforactual.android.platformWork
import kotlinx.coroutines.launch

/**
 * Unlinks every watch here at once, so none goes on showing the next person's budgets, and tells them afterwards, now or when
 * each next connects. False when the links can't be read or saved.
 */
internal suspend fun unlinkWatches(context: Context): Boolean {
    val unlinked =
        readable {
            val store = WatchLinkHost.parts(context).store
            store.watches().filter { it.unlinkedAtEpochMs == null }.onEach { store.unlink(it.linkId) }
        } ?: return false
    platformWork.launch {
        readable {
            unlinked.forEach { WatchLinkHost.parts(context).server.unlinked(it.linkId) }
            WatchLinkHost.stopWhenUnlinked(context)
        }
    }
    return true
}
