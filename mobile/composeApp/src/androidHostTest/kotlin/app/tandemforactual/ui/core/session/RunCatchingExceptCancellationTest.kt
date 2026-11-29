package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class RunCatchingExceptCancellationTest {
    @Test
    fun rethrowsCancellationAndCapturesOtherFailures() =
        runBlocking {
            val cancellation = CancellationException("cancelled")
            assertSame(cancellation, assertFailsWith<CancellationException> { runCatchingExceptCancellation { throw cancellation } })

            val result = runCatchingExceptCancellation<Unit> { throw IllegalStateException("offline") }
            assertTrue(result.isFailure)
        }
}
