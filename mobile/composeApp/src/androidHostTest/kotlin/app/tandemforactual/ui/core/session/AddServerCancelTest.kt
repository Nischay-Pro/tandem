package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddServerCancelTest {
    @Test
    fun aCancelWhileReadingTheSavedServersLeavesNothingSigningIn() =
        runBlocking {
            val cancelling =
                object : DeviceCredentialStore {
                    override fun read(): String? = throw CancellationException("cancelled")

                    override fun write(value: String) = Unit

                    override fun clear() = Unit
                }
            val session = SavedServerRig(savedStore = cancelling).session
            session.beginAddingServer()
            session.savedServersReadable = false

            assertFailsWith<CancellationException> { session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap()) }

            assertFalse(session.isSigningIn)
        }
}
