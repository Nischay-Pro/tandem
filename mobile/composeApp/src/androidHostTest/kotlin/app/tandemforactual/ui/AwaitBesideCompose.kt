package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

/**
 * Runs [work] in [scope] while Compose keeps running. A plain runBlocking deadlocks when [work] waits for a lock held by
 * something the screen started, such as a planning sync, which can only go on when the test thread runs it.
 */
internal fun <T> ComposeContentTestRule.awaitBesideCompose(
    scope: CoroutineScope,
    work: suspend () -> T,
): T {
    val result = scope.async { work() }
    waitUntil(10_000) { result.isCompleted }
    return runBlocking { result.await() }
}
