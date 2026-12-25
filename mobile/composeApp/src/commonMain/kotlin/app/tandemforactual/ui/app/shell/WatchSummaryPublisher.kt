@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.watchBudgetTag
import app.tandemforactual.data.store.watchSummaryJson
import app.tandemforactual.ui.core.format.formatBudgetCurrency
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.platform.LocalWatchLink
import app.tandemforactual.ui.core.session.budget.budgetMutationReviewsFor
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.ui.core.watch.watchSummaryFromOpenSession
import app.tandemforactual.ui.core.watch.watchSummaryText
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WATCH_SUMMARY_SETTLE_MS = 600L

/**
 * Sends the paired watch a fresh summary while Tandem is open: after each sync, edit, budget switch or settings change.
 * Only here, with the budget unlocked on screen, can a protected budget's numbers reach the watch.
 */
@Composable
internal fun PublishWatchSummary(
    ctx: ShellContext,
    isAppInForeground: Boolean,
) {
    val link = LocalWatchLink.current ?: return
    val paired by link.paired.collectAsState()
    val state = ctx.state
    val session = ctx.mobileSession
    val opened = ctx.budgetOpenOnScreen(isAppInForeground)
    val summaryKey = ctx.watchSummaryKey(opened)
    if (link === WatchPairing) ShareUnlockedBudget(ctx)
    var previousSummaryKey by remember(link) { mutableStateOf<List<Any?>?>(null) }
    SideEffect {
        if (link === WatchPairing) {
            WatchPairing.phoneBudgetOpen.value = opened
            if (!opened || previousSummaryKey != summaryKey) WatchPairing.clearOpenSummary()
        }
        previousSummaryKey = summaryKey
    }
    if (!paired) return
    LaunchedEffect(link, summaryKey) {
        delay(WATCH_SUMMARY_SETTLE_MS)
        if (link === WatchPairing && !opened) return@LaunchedEffect
        val repository = session.repository
        if (repository == null) {
            if (link === WatchPairing) WatchPairing.clearOpenSummary()
            return@LaunchedEffect
        }
        val preferences = state.persistentSettings()
        val todayIso = platformTodayIsoDate()
        val nowEpochMs = Clock.System.now().toEpochMilliseconds()
        if (link === WatchPairing) {
            val tag = sharedBudgetId(preferences)?.let { id -> session.preferencesStore?.watchBudgetTag(id) }
            withContext(Dispatchers.Default) {
                runCatching { watchSummaryFromOpenSession(repository, preferences, todayIso, nowEpochMs, tag) }
            }.onSuccess(WatchPairing::updateOpenSummary)
        } else {
            val json =
                withContext(Dispatchers.Default) {
                    runCatching {
                        watchSummaryJson(
                            repository,
                            preferences,
                            todayIso,
                            nowEpochMs,
                            opened,
                            watchSummaryText(),
                            ::formatBudgetCurrency,
                        )
                    }.getOrNull()
                }
            json?.let(link::sendSummary)
        }
    }
}

private fun ShellContext.budgetOpenOnScreen(isAppInForeground: Boolean): Boolean {
    val encryptedOpen =
        !state.selectedBudgetEncrypted ||
            (state.encryptedPassword.isNotBlank() && mobileSession.boundEncryptedBudgetId == state.selectedBudgetId)
    return isAppInForeground && (!state.biometricLockEnabled || shell.appLockState.unlocked) && encryptedOpen
}

/** Every setting that changes what the watch shows, so changing one sends a new summary at once. */
internal fun AppState.watchSummarySettings(): List<Any?> =
    listOf(
        selectedBudgetId,
        selectedBudget,
        selectedBudgetEncrypted,
        privacyModeEnabled,
        privacyMaskNames,
        readOnlyMode,
        biometricLockEnabled,
        watchSettings,
        lastTransactionAccountId,
        pinnedCategoryIds,
        monthStart,
    )

private fun ShellContext.watchSummaryKey(opened: Boolean): List<Any?> =
    listOf(
        opened,
        state.watchSummarySettings(),
        mobileSession.lastSyncSummary,
        mobileSession.pendingWrites.size,
        mobileSession.budgetQueue.budgetMutationReviewsFor(state.selectedBudgetId).size,
        mobileSession.databaseGeneration,
    )

/** Lets the watch service add entries to the encrypted budget Tandem has unlocked, and sync after each one. */
@Composable
private fun ShareUnlockedBudget(ctx: ShellContext) {
    val session = ctx.mobileSession
    DisposableEffect(session) {
        WatchPairing.unlockedBudget = { id -> session.boundEncryptedDatabase?.takeIf { session.boundEncryptedBudgetId == id } }
        WatchPairing.unlockedBudgetChanged = { ctx.coroutineScope.launch { ctx.budgetActions.syncNow() } }
        onDispose {
            WatchPairing.unlockedBudget = { null }
            WatchPairing.unlockedBudgetChanged = {}
        }
    }
}
