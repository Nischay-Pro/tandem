package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.ActualServerException
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException

class ExpectedFailuresTest {
    @Test
    fun rethrowsCancellation() =
        runBlocking {
            val cancellation = CancellationException("cancelled")
            assertSame(cancellation, assertFailsWith<CancellationException> { expectedResult { throw cancellation } })
        }

    @Test
    fun capturesTheFailuresTandemExpects() =
        runBlocking {
            val expected =
                listOf(
                    TandemApiException("address_unreachable"),
                    ActualServerException("unreachable"),
                    BudgetSyncRemoteException("server_error"),
                    BudgetSyncTransportException(IOException("reset")),
                    BudgetSyncProtocolException("mismatch"),
                    IOException("offline"),
                    IllegalStateException("closed"),
                    IllegalArgumentException("bad row"),
                    UnsupportedOperationException("read-only list"),
                    NoSuchElementException("missing"),
                    ClassCastException("wrong type"),
                    ArithmeticException("overflow"),
                )
            expected.forEach { failure ->
                assertSame(failure, expectedResult<Unit> { throw failure }.exceptionOrNull())
            }
        }

    @Test
    fun letsProgrammingErrorsEscape() =
        runBlocking {
            assertFailsWith<IndexOutOfBoundsException> { expectedResult { emptyList<Int>()[0] } }
            Unit
        }

    @Test
    fun recoversWithTheFailure() {
        val recovered = recoverExpected({ error("closed") }) { it }
        assertIs<IllegalStateException>(recovered)
        assertEquals("closed", recovered.message)
    }
}
