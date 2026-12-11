@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningFolders
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileCoordinatorReadingWithoutChanges
import platform.Foundation.NSFileCoordinatorWritingForDeleting
import platform.Foundation.NSFileCoordinatorWritingForReplacing
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLUbiquitousItemDownloadingStatusKey
import platform.Foundation.NSURLUbiquitousItemDownloadingStatusNotDownloaded
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** Planning sync through a folder picked in Files, iCloud Drive included, opened again from its bookmark. */
internal val iosPlanningFolders = PlanningFolders(PlanningFolderKind.ICLOUD, open = { DevicePlanningFolder(IosPlanningFolderFiles(it)) })

/**
 * A bookmarked folder in Files. Reads and writes go through a file coordinator, so iCloud Drive and other providers see
 * them as they happen. A file iCloud hasn't downloaded yet is reported as such and asked to download for the next sync.
 */
internal class IosPlanningFolderFiles(
    location: String,
) : DeviceFolderFiles {
    private val url: NSURL? = IosBackupFolder.resolve(location)
    private val files = NSFileManager.defaultManager

    override fun problem(): PlanningFolderProblem? {
        val folder = url ?: return PlanningFolderProblem.ACCESS_LOST
        return inFolder {
            when {
                folder.path?.let(files::fileExistsAtPath) == true -> null
                it -> PlanningFolderProblem.MISSING
                else -> PlanningFolderProblem.ACCESS_LOST
            }
        }
    }

    override fun names(): List<String> =
        inFolder {
            val path = folder().path ?: return@inFolder emptyList()
            files
                .contentsOfDirectoryAtPath(path, error = null)
                .orEmpty()
                .filterIsInstance<String>()
                .map { name -> placeholderFor(name) ?: name }
                .distinct()
        }

    override fun downloaded(name: String): Boolean =
        inFolder {
            val placeholder = child(".$name.icloud").path?.let(files::fileExistsAtPath) == true
            val status = child(name).resourceValuesForKeys(listOf(NSURLUbiquitousItemDownloadingStatusKey), error = null)
            !placeholder && status?.get(NSURLUbiquitousItemDownloadingStatusKey) != NSURLUbiquitousItemDownloadingStatusNotDownloaded
        }

    override fun startDownload(name: String) {
        inFolder { files.startDownloadingUbiquitousItemAtURL(child(name), error = null) }
    }

    override fun read(name: String): ByteArray? =
        inFolder {
            coordinated<ByteArray> { coordinator, done ->
                coordinator.coordinateReadingItemAtURL(
                    child(name),
                    options = NSFileCoordinatorReadingWithoutChanges,
                    error = null,
                ) { at -> done(at?.path?.let { NSData.dataWithContentsOfFile(it) }?.toByteArray()) }
            }
        }

    override fun write(
        name: String,
        bytes: ByteArray,
    ) {
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        val written =
            inFolder {
                coordinated<Boolean> { coordinator, done ->
                    coordinator.coordinateWritingItemAtURL(
                        child(name),
                        options = NSFileCoordinatorWritingForReplacing,
                        error = null,
                    ) { at -> done(at?.path?.let { data.writeToFile(it, atomically = true) } == true) }
                }
            }
        check(written == true) { "The planning file couldn’t be written" }
    }

    override fun delete(name: String) {
        inFolder {
            coordinated<Boolean> { coordinator, done ->
                coordinator.coordinateWritingItemAtURL(
                    child(name),
                    options = NSFileCoordinatorWritingForDeleting,
                    error = null,
                ) { at -> done(at?.let { files.removeItemAtURL(it, error = null) }) }
            }
        }
    }

    private fun folder(): NSURL = checkNotNull(url)

    private fun child(name: String): NSURL = checkNotNull(folder().URLByAppendingPathComponent(name))

    /** The real name behind an iCloud placeholder such as `.name.icloud`, which older iOS versions list for files not downloaded. */
    private fun placeholderFor(name: String): String? =
        name.takeIf { it.startsWith(".") && it.endsWith(".icloud") }?.removePrefix(".")?.removeSuffix(".icloud")

    /** Runs a coordinated step and returns what it handed to `done`; it fails when the coordinator never ran it. */
    private fun <T> coordinated(step: (NSFileCoordinator, (T?) -> Unit) -> Unit): T? {
        var ran = false
        var result: T? = null
        step(NSFileCoordinator(filePresenter = null)) {
            ran = true
            result = it
        }
        check(ran) { "The planning folder couldn’t be reached" }
        return result
    }

    private fun <T> inFolder(block: (accessing: Boolean) -> T): T {
        val folder = folder()
        val accessing = folder.startAccessingSecurityScopedResource()
        try {
            return block(accessing)
        } finally {
            if (accessing) folder.stopAccessingSecurityScopedResource()
        }
    }
}

private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
