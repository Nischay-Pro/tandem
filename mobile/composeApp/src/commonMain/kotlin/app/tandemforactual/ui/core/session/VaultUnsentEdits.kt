package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.observePendingWrites
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal const val VAULTS_WITH_UNSENT_EDITS_KEY = "internal:vaults-with-unsent-edits"

/** Encrypted budgets whose vault holds edits Actual doesn't have yet, read from main storage so it's known while they're locked. */
internal suspend fun TandemMobileSession.vaultsWithUnsentEdits(): Set<String> =
    preferencesStore
        ?.read()
        ?.get(VAULTS_WITH_UNSENT_EDITS_KEY)
        .orEmpty()
        .lines()
        .filter { it.isNotBlank() }
        .toSet()

internal suspend fun TandemMobileSession.markVaultUnsentEdits(
    budgetId: String,
    unsent: Boolean,
) {
    val store = preferencesStore ?: return
    vaultUnsentEditsMutex.withLock {
        val current = vaultsWithUnsentEdits()
        val next = if (unsent) current + budgetId else current - budgetId
        if (next != current) store.putValue(VAULTS_WITH_UNSENT_EDITS_KEY, next.sorted().joinToString("\n"))
    }
}

/** Follows the bound vault of [budgetId] until another storage is bound, recording whether it has unsent edits. */
internal fun TandemMobileSession.watchVaultUnsentEdits(budgetId: String) {
    val repository = budgetStorage?.takeIf { it.budgetId == budgetId }?.repository ?: return
    vaultUnsentEditsWatch?.cancel()
    vaultUnsentEditsWatch =
        sessionScope.launch {
            runCatchingExceptCancellation {
                repository
                    .observePendingWrites(budgetId)
                    .map { writes -> writes.any { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES } }
                    .distinctUntilChanged()
                    .collect { markVaultUnsentEdits(budgetId, it) }
            }
        }
}
