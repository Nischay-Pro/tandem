package app.tandemforactual.data.actual

import java.security.GeneralSecurityException

internal actual fun maxHeapBytes(): Long = Runtime.getRuntime().maxMemory()

internal actual fun <T> unlessOutOfMemory(allocate: () -> T): T? =
    try {
        allocate()
    } catch (_: OutOfMemoryError) {
        null
    }

internal actual fun <T> cipherFailureAsBrokenDownload(block: () -> T): T =
    try {
        block()
    } catch (error: GeneralSecurityException) {
        throw BrokenDownloadException("The downloaded budget file didn't decrypt.", error)
    }
