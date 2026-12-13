package app.tandemforactual.data.store

import androidx.sqlite.SQLiteException
import dev.whyoleg.cryptography.CryptographyException
import kotlinx.coroutines.CancellationException

/**
 * [step]'s result, or the failure it ended with. A sync step fails with the remote's own errors, the local store's and
 * SQLite's, key and cipher failures, or the state, argument, lookup, cast and arithmetic errors of the code reading the
 * budget. Cancellation and any other error pass through.
 */
internal suspend fun <T> syncStep(step: suspend () -> T): Result<T> =
    try {
        Result.success(step())
    } catch (error: CancellationException) {
        throw error
    } catch (error: BudgetSyncRemoteException) {
        Result.failure(error)
    } catch (error: BudgetSyncTransportException) {
        Result.failure(error)
    } catch (error: BudgetSyncProtocolException) {
        Result.failure(error)
    } catch (error: SQLiteException) {
        Result.failure(error)
    } catch (error: PlatformSecurityException) {
        Result.failure(error)
    } catch (error: CryptographyException) {
        Result.failure(error)
    } catch (error: IllegalStateException) {
        Result.failure(error)
    } catch (error: IllegalArgumentException) {
        Result.failure(error)
    } catch (error: UnsupportedOperationException) {
        Result.failure(error)
    } catch (error: NoSuchElementException) {
        Result.failure(error)
    } catch (error: ClassCastException) {
        Result.failure(error)
    } catch (error: ArithmeticException) {
        Result.failure(error)
    }
