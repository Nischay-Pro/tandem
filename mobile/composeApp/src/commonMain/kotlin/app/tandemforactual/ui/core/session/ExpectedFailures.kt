package app.tandemforactual.ui.core.session

import androidx.sqlite.SQLiteException
import app.tandemforactual.api.client.ActualServerException
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

/**
 * [work]'s result, or [failed]'s for a failure Tandem expects. Cancellation and programming errors pass through. On
 * Android, SQLite's type is `android.database.SQLException`, so SQLCipher's errors are included.
 */
internal inline fun <T> recoverExpected(
    work: () -> T,
    failed: (Exception) -> T,
): T {
    val result = expectedResult(work)
    return when (val error = result.exceptionOrNull()) {
        null -> result.getOrThrow()
        is Exception -> failed(error)
        else -> throw error
    }
}

/** [work]'s value, or the expected failure it ended with; see [recoverExpected]. */
internal inline fun <T> expectedResult(work: () -> T): Result<T> =
    try {
        serviceResult(work)
    } catch (error: CancellationException) {
        throw error
    } catch (error: IOException) {
        Result.failure(error)
    } catch (error: SQLiteException) {
        Result.failure(error)
    } catch (error: PlatformSecurityException) {
        Result.failure(error)
    } catch (error: PlatformProviderException) {
        Result.failure(error)
    } catch (error: PlatformAccessException) {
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

internal inline fun <T> serviceResult(work: () -> T): Result<T> =
    try {
        Result.success(work())
    } catch (error: TandemApiException) {
        Result.failure(error)
    } catch (error: ActualServerException) {
        Result.failure(error)
    } catch (error: BudgetSyncRemoteException) {
        Result.failure(error)
    } catch (error: BudgetSyncTransportException) {
        Result.failure(error)
    } catch (error: BudgetSyncProtocolException) {
        Result.failure(error)
    }
