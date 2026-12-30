package app.tandemforactual.android

import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.LostDeviceCredentialException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackgroundSignInTest {
    private var lost = true
    private var told = false
    private var notices = 0
    private var allowed = true

    private val credentials =
        object : DeviceCredentialStore {
            override fun read(): String = if (lost) throw LostDeviceCredentialException() else "session"

            override fun write(value: String) = error("not written")

            override fun clear() = error("not cleared")
        }

    private fun run(): String? =
        runBlocking {
            backgroundSignIn(credentials, told, { told = it }) { allowed.also { if (it) notices++ } }
        }

    @Test
    fun aLostSignInIsReportedOnceAndAgainOnlyAfterOneWasRead() {
        assertNull(run())
        assertNull(run())
        assertEquals(1, notices)

        lost = false
        assertEquals("session", run())
        lost = true
        run()

        assertEquals(2, notices)
    }

    @Test
    fun aNoticeHeldBackIsPostedByALaterRun() {
        allowed = false
        run()
        allowed = true
        run()

        assertEquals(1, notices)
    }
}
