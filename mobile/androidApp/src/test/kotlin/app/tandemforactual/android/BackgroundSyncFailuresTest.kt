package app.tandemforactual.android

import android.database.SQLException
import app.tandemforactual.api.client.ActualServerException
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncProtocolException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackgroundSyncFailuresTest {
    @Test
    fun returnsEachFailureASyncRaises() {
        runBlocking {
            listOf(
                TandemApiException("x"),
                ActualServerException("x"),
                BudgetSyncRemoteException("x"),
                BudgetSyncTransportException(IOException("x")),
                BudgetSyncProtocolException("x"),
                IOException("x"),
                SQLException("x"),
                GeneralSecurityException("x"),
                ProviderException("x"),
                IllegalStateException("x"),
                IllegalArgumentException("x"),
                UnsupportedOperationException("x"),
                NoSuchElementException("x"),
                ClassCastException("x"),
                ArithmeticException("x"),
            ).forEach { failure -> assertSame(failure, backgroundSyncFailure { throw failure }) }
            assertNull(backgroundSyncFailure {})
        }
    }

    @Test
    fun letsCancellationThrough() {
        assertThrows(CancellationException::class.java) {
            runBlocking { backgroundSyncFailure { throw CancellationException("x") } }
        }
    }
}
