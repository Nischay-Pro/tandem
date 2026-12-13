package app.tandemforactual.ui.core.session

import androidx.sqlite.SQLiteException
import app.tandemforactual.api.client.TandemApiException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

/**
 * [work]'s result, or [failed]'s when it ends with a failure Tandem expects: the server's or the network's, the device's
 * store, or the state, argument, lookup, cast and arithmetic errors of the code reading the budget. Cancellation and
 * any other error pass through.
 */
internal inline fun <T> recoverExpected(
    work: () -> T,
    failed: (Exception) -> T,
): T =
    try {
        work()
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        failed(error)
    } catch (error: IOException) {
        failed(error)
    } catch (error: SQLiteException) {
        failed(error)
    } catch (error: IllegalStateException) {
        failed(error)
    } catch (error: IllegalArgumentException) {
        failed(error)
    } catch (error: UnsupportedOperationException) {
        failed(error)
    } catch (error: NoSuchElementException) {
        failed(error)
    } catch (error: ClassCastException) {
        failed(error)
    } catch (error: ArithmeticException) {
        failed(error)
    }

/** [work]'s value, or the expected failure it ended with; see [recoverExpected]. */
internal suspend fun <T> expectedResult(work: suspend () -> T): Result<T> =
    recoverExpected({ Result.success(work()) }, { Result.failure(it) })
