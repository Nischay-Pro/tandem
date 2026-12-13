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

/**
 * The failure a background sync ended with, or null when it finished: Tandem's errors, network, database and key store
 * failures, or one of [codeFailure]'s. Cancellation passes through.
 */
internal suspend fun backgroundSyncFailure(sync: suspend () -> Unit): Exception? =
    try {
        codeFailure(sync)
    } catch (error: TandemApiException) {
        error
    } catch (error: ActualServerException) {
        error
    } catch (error: BudgetSyncRemoteException) {
        error
    } catch (error: BudgetSyncTransportException) {
        error
    } catch (error: BudgetSyncProtocolException) {
        error
    } catch (error: IOException) {
        error
    } catch (error: SQLException) {
        error
    } catch (error: GeneralSecurityException) {
        error
    } catch (error: ProviderException) {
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
