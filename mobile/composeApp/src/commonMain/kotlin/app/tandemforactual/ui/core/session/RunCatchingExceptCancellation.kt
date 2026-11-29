package app.tandemforactual.ui.core.session

import kotlinx.coroutines.CancellationException

/** Runs best-effort suspend work without turning coroutine cancellation into an ordinary failure. */
internal suspend fun <T> runCatchingExceptCancellation(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }
