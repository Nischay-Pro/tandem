package app.tandemforactual.api.client

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.PlatformSecurityException
import dev.whyoleg.cryptography.CryptographyException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

/**
 * The failure [block] ended with, or null when it finished. Budget work fails with Tandem's and Actual's own errors,
 * network, database, key and cipher failures, or one of [codeFailure]'s. Cancellation passes through.
 */
internal suspend fun budgetWorkFailure(block: suspend () -> Unit): Exception? =
    try {
        codeFailure(block)
    } catch (error: TandemApiException) {
        error
    } catch (error: ActualServerException) {
        error
    } catch (error: BudgetSyncRemoteException) {
        error
    } catch (error: BudgetSyncProtocolException) {
        error
    } catch (error: IOException) {
        error
    } catch (error: SQLiteException) {
        error
    } catch (error: PlatformSecurityException) {
        error
    } catch (error: CryptographyException) {
        error
    }

/** The argument, state, lookup, cast or arithmetic error [block] ended with, or null when it finished. */
private suspend fun codeFailure(block: suspend () -> Unit): Exception? =
    try {
        block()
        null
    } catch (error: CancellationException) {
        throw error
    } catch (error: IllegalStateException) {
        error
    } catch (error: IllegalArgumentException) {
        error
    } catch (error: UnsupportedOperationException) {
        error
    } catch (error: NoSuchElementException) {
        error
    } catch (error: ClassCastException) {
        error
    } catch (error: ArithmeticException) {
        error
    }

/** [block]'s result, or the failure [failed] makes of one [budgetWorkFailure] catches. */
internal suspend fun <T> budgetWork(
    failed: (Exception) -> Throwable,
    block: suspend () -> T,
): T {
    val result = ArrayList<T>(1)
    budgetWorkFailure { result.add(block()) }?.let { throw failed(it) }
    return result.single()
}

/**
 * [request]'s result, or the failure [failed] makes of the request's own: an I/O error, or the engine refusing the
 * request as malformed or closed. Cancellation passes through.
 */
internal suspend fun <T> requestWork(
    failed: (Exception) -> Throwable,
    request: suspend () -> T,
): T {
    val failure =
        try {
            return request()
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            error
        } catch (error: IllegalStateException) {
            error
        } catch (error: IllegalArgumentException) {
            error
        }
    throw failed(failure)
}
