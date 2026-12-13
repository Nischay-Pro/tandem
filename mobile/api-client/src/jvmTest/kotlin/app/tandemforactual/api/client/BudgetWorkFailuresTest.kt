package app.tandemforactual.api.client

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.PlatformSecurityException
import dev.whyoleg.cryptography.CryptographyException
import javax.crypto.AEADBadTagException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException

class BudgetWorkFailuresTest {
    @Test
    fun returnsEachFailureBudgetWorkRaises(): Unit =
        runBlocking {
            listOf(
                TandemApiException("x"),
                ActualServerException("x"),
                BudgetSyncRemoteException("x"),
                BudgetSyncProtocolException("x"),
                IOException("x"),
                SQLiteException("x"),
                PlatformSecurityException("x"),
                AEADBadTagException("x"),
                CryptographyException("x"),
                IllegalStateException("x"),
                IllegalArgumentException("x"),
                UnsupportedOperationException("x"),
                NoSuchElementException("x"),
                ClassCastException("x"),
                ArithmeticException("x"),
            ).forEach { failure -> assertSame(failure, budgetWorkFailure { throw failure }) }
            assertNull(budgetWorkFailure {})
            assertFailsWith<CancellationException> { budgetWorkFailure { throw CancellationException("x") } }
        }

    @Test
    fun budgetWorkReturnsTheResultOrTheMappedFailure(): Unit =
        runBlocking {
            assertEquals(2, budgetWork({ error("unused") }) { 2 })
            val failure = assertFailsWith<TandemApiException> { budgetWork({ TandemApiException("mapped", cause = it) }) { error("x") } }
            assertEquals("mapped", failure.errorCode)
        }

    @Test
    fun requestWorkMapsTheRequestsOwnFailures(): Unit =
        runBlocking {
            assertEquals("ok", requestWork({ error("unused") }) { "ok" })
            listOf(IOException("x"), IllegalStateException("x"), IllegalArgumentException("x")).forEach { failure ->
                val mapped = assertFailsWith<PriceException.Unreachable> { requestWork(PriceException::Unreachable) { throw failure } }
                assertSame(failure, mapped.cause)
            }
            assertFailsWith<CancellationException> { requestWork(PriceException::Unreachable) { throw CancellationException("x") } }
        }
}
