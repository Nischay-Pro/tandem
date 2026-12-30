package app.tandemforactual.ui.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val FILE_FORMAT = "Migration failed. Check the file format and try again."

/** An import that fails for want of a connection says so, and blames the file only for the file. */
@RunWith(RobolectricTestRunner::class)
class MigrationErrorMessageTest {
    private fun said(
        code: String,
        status: Int? = null,
    ) = runBlocking { migrationErrorMessage(code, status) }

    @Test
    fun aMissingConnectionIsNotBlamedOnTheFile() {
        assertEquals("Actual isn’t responding. Check the address.", said("address_unreachable"))
        assertEquals("The Actual server took too long to answer. Try again.", said("server_timeout"))
    }

    @Test
    fun aServerFaultWithItsOwnReasonBlamesTheServer() {
        assertEquals("Actual is unavailable. Try again shortly.", said("internal_error", 500))
        assertEquals(FILE_FORMAT, said("unexpected_error", 422))
    }

    @Test
    fun aFileThatCantBeReadStillSaysToCheckIt() {
        assertEquals(FILE_FORMAT, said("unexpected_error"))
        assertEquals(FILE_FORMAT, said("invalid_request"))
    }
}
