package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualKeyCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Derives budget keys apart from the callers waiting for them, since a derivation can't be stopped part way: a caller
 * that is cancelled leaves at once, and a key nobody waits for any more is dropped, or never started. Callers asking for
 * the same key share one derivation.
 */
class BudgetKeyWork(
    private val run: suspend (unlock: () -> ActualBudgetKey?) -> ActualBudgetKey? = { it() },
) {
    private data class Request(
        val info: ActualKeyInfo,
        val password: String,
    )

    private class Derivation {
        var waiters = 0
        var started = false
        lateinit var key: Deferred<ActualBudgetKey?>
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(PARALLEL_DERIVATIONS))
    private val lock = Mutex()
    private val running = mutableMapOf<Request, Derivation>()

    /** The key [password] gives, derived the way [info] says it was made and checked against Actual's test message. */
    internal suspend fun key(
        info: ActualKeyInfo,
        password: String?,
    ): ActualBudgetKey {
        val (keyId, check) = info.keyCheck()
        if (password.isNullOrEmpty()) throw TandemApiException("budget_password_required")
        val request = Request(info, password)
        val derivation =
            lock.withLock {
                running.getOrPut(request) { start(request) { check.unlock(keyId, password) } }.also { it.waiters += 1 }
            }
        return try {
            derivation.key.await() ?: throw TandemApiException(BUDGET_PASSWORD_INCORRECT)
        } finally {
            withContext(NonCancellable) { lock.withLock { leave(request, derivation) } }
        }
    }

    private fun leave(
        request: Request,
        derivation: Derivation,
    ) {
        derivation.waiters -= 1
        if (derivation.waiters == 0 && !derivation.started) {
            derivation.key.cancel()
            running.remove(request)
        }
    }

    private fun start(
        request: Request,
        unlock: () -> ActualBudgetKey?,
    ): Derivation {
        val derivation = Derivation()
        derivation.key =
            scope.async {
                lock.withLock { derivation.started = true }
                try {
                    run(unlock)
                } finally {
                    lock.withLock { running.remove(request) }
                }
            }
        return derivation
    }

    private companion object {
        const val PARALLEL_DERIVATIONS = 2
    }
}

private fun ActualKeyInfo.keyCheck(): Pair<String, ActualKeyCheck> {
    val keyId = id
    val message = test
    if (keyId == null || message == null) throw TandemApiException(BUDGET_KEY_INCOMPLETE_ERROR)
    return keyId to (ActualKeyCheck.parse(message, salt.orEmpty()) ?: throw TandemApiException(BUDGET_KEY_UNSUPPORTED_ERROR))
}
