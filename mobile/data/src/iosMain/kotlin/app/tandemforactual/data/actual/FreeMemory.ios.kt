package app.tandemforactual.data.actual

import platform.Foundation.NSProcessInfo

private const val IOS_MEMORY_SHARE = 4UL

internal actual fun maxHeapBytes(): Long = (NSProcessInfo.processInfo.physicalMemory / IOS_MEMORY_SHARE).toLong()

internal actual fun <T> cipherFailureAsBrokenDownload(block: () -> T): T =
    try {
        block()
    } catch (error: IllegalStateException) {
        throw BrokenDownloadException("The downloaded budget file didn't decrypt.", error)
    }
