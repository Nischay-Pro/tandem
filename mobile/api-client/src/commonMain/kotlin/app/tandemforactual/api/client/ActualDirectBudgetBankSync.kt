package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBankSync
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.store.requireWritable
import kotlinx.coroutines.CancellationException

/** Downloads each bank-linked account through the Actual server and reconciles it, as Actual's bank sync does. */
suspend fun ActualDirectBudget.bankSync(
    today: String,
    flipped: Set<String> = emptySet(),
): Int {
    writeLock.requireWritable()
    sync()
    val accounts = locked { ActualBankSync(writer) { today }.linkedAccounts() }
    var changed = 0
    var firstFailure: ActualServerException? = null
    var ruleFailure: UnsupportedRuleException? = null
    for (account in accounts) {
        val download =
            try {
                server.bankTransactions(account, fileId).also { locked { bankFailures.remove(account.id) } }
            } catch (error: ActualServerException) {
                if (!error.reason.startsWith("bank-sync-")) throw error
                locked { bankFailures[account.id] = account.providerAccountId to error.reason.removePrefix("bank-sync-") }
                firstFailure = firstFailure ?: error
                continue
            }
        locked {
            val failure =
                bankApplyFailure {
                    val result = ActualBankSync(writer, flipped) { today }.apply(account, download)
                    changed += result.added.size + result.updated.size
                }
            when (failure) {
                null -> {
                    Unit
                }

                is UnsupportedRuleException -> {
                    ruleFailure = ruleFailure ?: failure
                }

                else -> {
                    bankFailures[account.id] = account.providerAccountId to UNREADABLE_TRANSACTION
                    firstFailure = firstFailure ?: ActualServerException("bank-sync-$UNREADABLE_TRANSACTION", cause = failure)
                }
            }
        }
    }
    sync()
    (firstFailure ?: ruleFailure)?.let { throw it }
    return changed
}

suspend fun ActualDirectBudget.bankSyncInterval(today: String): Int = locked { ActualBankSync(writer) { today }.syncIntervalMinutes() }

suspend fun ActualDirectBudget.reviewsNewBankTransactions(today: String): Boolean =
    locked {
        ActualBankSync(writer) { today }.reviewsNewTransactions()
    }

suspend fun ActualDirectBudget.automaticBankSyncDue(
    today: String,
    now: Long,
    lastAutomaticRun: Long?,
): Boolean = locked { ActualBankSync(writer) { today }.automaticSyncDue(now, lastAutomaticRun) }

suspend fun ActualDirectBudget.linkedAccounts(today: String): List<LinkedAccount> =
    locked {
        ActualBankSync(writer) { today }.linkedAccounts().map { linked ->
            linked.copy(failure = bankFailures[linked.id]?.takeIf { it.first == linked.providerAccountId }?.second)
        }
    }

/** A bank download's apply failure other than cancellation, returned so the sync can go on to the next account. */
private fun bankApplyFailure(apply: () -> Unit): Exception? =
    runCatching(apply).exceptionOrNull()?.let { error ->
        if (error is CancellationException || error !is Exception) throw error
        error
    }

private const val UNREADABLE_TRANSACTION = "unreadable_transaction"
