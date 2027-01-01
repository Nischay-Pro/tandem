package app.tandemforactual.data.actual

import kotlinx.io.IOException

/** The most memory this app's heap may ever hold. */
internal expect fun maxHeapBytes(): Long

private const val RUNNING_APP_RESERVE_BYTES = 80L shl 20

/** What a budget file may use of [maxHeap]: the rest after the running app's own share (about 44 MB with a budget open). */
internal fun memoryForBudgetFiles(maxHeap: Long = maxHeapBytes()): Long = maxHeap - RUNNING_APP_RESERVE_BYTES

/** What [allocate] gives, or null when the heap has no room for it. */
internal expect fun <T> unlessOutOfMemory(allocate: () -> T): T?

/** Turns the platform cipher's failure to open a file (a wrong or missing tag, a cut-off file) into a [BrokenDownloadException]. */
internal expect fun <T> cipherFailureAsBrokenDownload(block: () -> T): T

/** This budget can't fit in the memory the app may use; nothing was allocated for it. */
class NotEnoughMemoryException(
    message: String,
) : IOException(message)
