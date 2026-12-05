package app.tandemforactual.api.client

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.readString
import kotlinx.io.writeString

/** Keeps bank icons as files named after the bank's domain, which must be hosts [bankIconHost] accepts. */
class FileBankIconStore(
    directory: String,
) : BankIconStore {
    private val root = Path(directory)

    override suspend fun icon(host: String): BankIcon? =
        BankIconFormat.entries.firstNotNullOfOrNull { format ->
            file(host, format.name.lowercase())
                .takeIf { SystemFileSystem.exists(it) }
                ?.let { BankIcon(SystemFileSystem.source(it).buffered().use { source -> source.readByteArray() }, format) }
        }

    override suspend fun savedAt(host: String): Long? = readTime(file(host, SAVED))

    override suspend fun saveIcon(
        host: String,
        icon: BankIcon,
        at: Long,
    ) {
        BankIconFormat.entries
            .filter { it != icon.format }
            .forEach { SystemFileSystem.delete(file(host, it.name.lowercase()), mustExist = false) }
        write(file(host, icon.format.name.lowercase())) { write(icon.bytes) }
        write(file(host, SAVED)) { writeString(at.toString()) }
        SystemFileSystem.delete(file(host, MISSING), mustExist = false)
    }

    override suspend fun missingSince(host: String): Long? = readTime(file(host, MISSING))

    override suspend fun saveMissing(
        host: String,
        at: Long,
    ) = write(file(host, MISSING)) { writeString(at.toString()) }

    override suspend fun clear() {
        if (!SystemFileSystem.exists(root)) return
        SystemFileSystem.list(root).forEach { SystemFileSystem.delete(it, mustExist = false) }
    }

    private fun readTime(path: Path): Long? =
        path
            .takeIf { SystemFileSystem.exists(it) }
            ?.let {
                SystemFileSystem
                    .source(it)
                    .buffered()
                    .use { source -> source.readString() }
                    .toLongOrNull()
            }

    private fun file(
        host: String,
        extension: String,
    ): Path {
        require(bankIconHost(host) == host) { "Not a bank icon host" }
        return Path(root, "$host.$extension")
    }

    private fun write(
        path: Path,
        body: kotlinx.io.Sink.() -> Unit,
    ) {
        SystemFileSystem.createDirectories(root)
        val partial = Path(root, "${path.name}.partial")
        SystemFileSystem.sink(partial).buffered().use { it.body() }
        SystemFileSystem.atomicMove(partial, path)
    }

    private companion object {
        const val MISSING = "missing"
        const val SAVED = "saved"
    }
}
