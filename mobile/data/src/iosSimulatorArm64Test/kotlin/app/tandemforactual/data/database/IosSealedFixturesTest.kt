package app.tandemforactual.data.database

import app.tandemforactual.data.actual.ActualDatabase
import kotlin.test.Test
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.create

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosSealedFixturesTest {
    @Test
    fun theLibraryOpensEverySealedBudgetAnOlderVersionWrote() {
        val directory = NSTemporaryDirectory().trimEnd('/') + "/sealed-fixtures"
        val files = NSFileManager.defaultManager
        files.removeItemAtPath(directory, error = null)
        files.createDirectoryAtPath(directory, withIntermediateDirectories = true, attributes = null, error = null)
        try {
            checkSealedFixtures(
                directory = directory,
                write = { path, bytes ->
                    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
                    files.createFileAtPath(path, contents = data, attributes = null)
                },
                open = { path, rawKey -> ActualDatabase(SqlCipherDriver(rawKey).open(path)) },
            )
        } finally {
            files.removeItemAtPath(directory, error = null)
        }
    }
}
