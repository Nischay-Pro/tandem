package app.tandemforactual.android.watch

import android.content.Context

/** Unlinks every watch, as Settings does for one, so none goes on showing the next person's budgets. */
internal suspend fun unlinkWatches(context: Context) {
    readable {
        for (watch in WatchLinkHost.parts(context).store.watches()) {
            if (watch.unlinkedAtEpochMs == null) WatchLinkHost.unlink(context, watch.linkId)
        }
    }
}
