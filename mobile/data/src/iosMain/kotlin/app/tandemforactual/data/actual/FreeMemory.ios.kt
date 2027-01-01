package app.tandemforactual.data.actual

import platform.Foundation.NSProcessInfo

private const val IOS_MEMORY_SHARE = 4UL

internal actual fun maxHeapBytes(): Long = (NSProcessInfo.processInfo.physicalMemory / IOS_MEMORY_SHARE).toLong()

// iOS ends an app that runs out of memory, so there is nothing to catch.
internal actual fun <T> unlessOutOfMemory(allocate: () -> T): T? = allocate()

internal actual fun <T> cipherFailureAsBrokenDownload(block: () -> T): T =
    try {
        block()
    } catch (error: IllegalStateException) {
        throw BrokenDownloadException("The downloaded budget file didn't decrypt.", error)
    }
