package app.tandemforactual.data.planning

/** Why a folder on this device can't be used for planning sync until the person acts. */
enum class PlanningFolderProblem {
    /** The app no longer has permission to open the folder, so it has to be picked again. */
    ACCESS_LOST,

    /** The folder was moved, renamed or deleted. */
    MISSING,
}

class PlanningFolderException(
    val problem: PlanningFolderProblem,
) : PlanningTransportException("The planning folder is ${problem.name.lowercase()}")

/** A file the folder lists but hasn't downloaded to this device yet; it's on its way for a later sync. */
class PlanningFileNotReadyException(
    name: String,
) : PlanningTransportException("$name isn't downloaded yet")

/** The file operations a folder on this device offers, such as one in iCloud Drive, Files or an Android document tree. */
interface DeviceFolderFiles {
    /** What stops the folder from being opened, or null when it can be. */
    fun problem(): PlanningFolderProblem?

    fun names(): List<String>

    /** Whether a file's bytes are on this device; a cloud folder may only know a file's name until it downloads. */
    fun downloaded(name: String): Boolean

    /** Asks the cloud provider to download a file so a later sync can read it. */
    fun startDownload(name: String)

    fun read(name: String): ByteArray?

    fun write(
        name: String,
        bytes: ByteArray,
    )

    fun delete(name: String)
}

/**
 * Planning sync through a folder on this device that some cloud provider keeps in step with other devices. A file that
 * hasn't downloaded yet starts downloading and is read on a later sync, never mistaken for one that is gone.
 */
class DevicePlanningFolder(
    private val files: DeviceFolderFiles,
) : PlanningFolder {
    override suspend fun list(): List<String> = open { files.names() }

    override suspend fun read(name: String): ByteArray? =
        open {
            if (!files.downloaded(name)) {
                files.startDownload(name)
                throw PlanningFileNotReadyException(name)
            }
            files.read(name)
        }

    override suspend fun write(
        name: String,
        bytes: ByteArray,
    ) = open { files.write(name, bytes) }

    override suspend fun delete(name: String) = open { files.delete(name) }

    private fun <T> open(block: () -> T): T {
        files.problem()?.let { throw PlanningFolderException(it) }
        return block()
    }
}
