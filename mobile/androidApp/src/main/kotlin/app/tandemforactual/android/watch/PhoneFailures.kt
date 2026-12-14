package app.tandemforactual.android.watch

import android.database.SQLException
import java.security.GeneralSecurityException
import java.security.ProviderException

/**
 * Runs [block], turning the platform failures a database, key store or Bluetooth call throws into
 * [IllegalStateException]; with IOException, the only failures the watch link contains to one connection.
 */
internal inline fun <T> phoneFailures(block: () -> T): T {
    val failure =
        try {
            return block()
        } catch (error: SQLException) {
            error
        } catch (error: GeneralSecurityException) {
            error
        } catch (error: ProviderException) {
            error
        } catch (error: IllegalArgumentException) {
            error
        } catch (error: SecurityException) {
            error
        }
    throw IllegalStateException(failure.message, failure)
}
