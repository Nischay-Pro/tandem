package app.tandemforactual.android.watch

import android.content.Context
import app.tandemforactual.android.AndroidInboxFile
import app.tandemforactual.android.R
import app.tandemforactual.android.ReadOnlyNotifications
import app.tandemforactual.android.TandemProcess
import app.tandemforactual.android.tasker.AutomationCalls
import app.tandemforactual.android.tasker.AutomationNotifications
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.WATCH_SOURCE
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.ui.core.watch.addFromWatch
import app.tandemforactual.ui.core.watch.publishToWatch
import app.tandemforactual.ui.core.watch.refreshWatch
import app.tandemforactual.ui.core.watch.sealFromWatch
import app.tandemforactual.watch.WatchLink
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.wearable.PlayWatchLink
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps a paired watch's summary current and adds what it sends; nothing here uses the network. */
internal object PhoneWatch {
    private const val PUBLISH_MS = 15_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun link(context: Context): WatchLink = WatchLinks(listOf(WatchLinkHost.parts(context).link, PlayWatchLink(context)))

    /** Lets Settings ask for a fresh summary; [checkPairing] finds out whether a watch with Tandem is paired. */
    fun start(context: Context) {
        val appContext = context.applicationContext
        WatchPairing.phoneBudgetOpen.value = false
        WatchPairing.clearOpenSummary()
        WatchPairing.publishOpenSummary = { summary ->
            scope.launch {
                try {
                    withTimeoutOrNull(PUBLISH_MS) {
                        publishToWatch(TandemProcess.database(appContext), summary) { link(appContext).publish(it) }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    return@launch
                }
            }
        }
        WatchPairing.refresh = { scope.launch { publish(appContext, afterUnlock = true) } }
        WatchLinkHost.keepServing(appContext)
    }

    fun checkPairing(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            LinkedWatchCount.pairedElsewhere =
                runCatching { withTimeoutOrNull(PUBLISH_MS) { PlayWatchLink(appContext).hasWatch() } }.getOrNull() == true
            WatchLinkHost.recount(appContext)
        }
    }

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        scope.launch { publish(appContext, afterUnlock = true) }
    }

    /**
     * Sends the open budget's summary, or clears the watch when none is open; see [refreshWatch] for when the watch
     * keeps what it shows.
     */
    suspend fun publish(
        context: Context,
        afterUnlock: Boolean,
    ) {
        try {
            withTimeoutOrNull(PUBLISH_MS) {
                val database = TandemProcess.database(context)
                if (afterUnlock && WatchPairing.phoneBudgetOpen.value && WatchPairing.openSummaryReady.value) {
                    publishToWatch(database, WatchPairing.openSummary.value) { link(context).publish(it) }
                    return@withTimeoutOrNull
                }
                refreshWatch(
                    database,
                    afterUnlock,
                    LocalDate.now().toString(),
                    System.currentTimeMillis(),
                    openBudget = { AutomationCalls.open(context, it) },
                ) { link(context).publish(it) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return
        }
    }

    suspend fun quickAdd(
        context: Context,
        entry: WatchQuickAdd,
    ): WatchQuickAddResult = refusedOnFailure(entry, context.getString(R.string.watch_add_failed)) { addEntry(context, entry) }

    private suspend fun addEntry(
        context: Context,
        entry: WatchQuickAdd,
    ): WatchQuickAddResult {
        val database = TandemProcess.database(context)
        val preferences = AppPreferencesStore(database).read()
        val date =
            Instant
                .ofEpochMilli(entry.createdAtEpochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
        val now = System.currentTimeMillis()
        val outcome =
            addFromWatch(
                database,
                preferences,
                entry,
                date,
                now,
                openBudget = { AutomationCalls.open(context, it) },
                whenLocked = { target, locked ->
                    sealFromWatch(database, AndroidInboxFile.forBudget(context, target.budgetId), preferences, target, locked, date, now)
                },
            )
        if (outcome.readOnly) ReadOnlyNotifications.refused(context)
        val added = outcome.added
        val target = outcome.target
        if (outcome.result.status == WatchQuickAddStatus.ADDED && added != null && target != null) {
            AutomationNotifications.added(
                context,
                target,
                added,
                WATCH_SOURCE,
                hideAmounts = preferences["privacyModeEnabled"] == "true",
            )
            if (!added.sealed) AutomationCalls.requestSync(context)
        }
        publish(context, afterUnlock = false)
        return outcome.result
    }
}

/** Any failure answers the watch with a refusal instead of escaping the listener and taking the app down. */
internal suspend fun refusedOnFailure(
    entry: WatchQuickAdd,
    failedMessage: String,
    add: suspend () -> WatchQuickAddResult,
): WatchQuickAddResult =
    try {
        add()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.REFUSED, failedMessage)
    }
