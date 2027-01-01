package app.tandemforactual.data.inbox

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A budget's inbox on this device: one line per sealed entry or withdrawal, each appended whole. */
interface InboxFile {
    suspend fun append(line: String)

    suspend fun lines(): List<String>

    /**
     * Takes exactly [handled] out, keeping every other line, ones appended meanwhile included. The file changes in one
     * step, so a force-stop leaves either the old one or the new one.
     */
    suspend fun remove(handled: Set<String>)
}

/** What opening the inbox did: entries added, and the lines that couldn't be opened, which stay in it. */
data class InboxDrain(
    val applied: Int,
    val unreadable: List<String>,
)

/**
 * Automation writes for a locked budget, sealed to its inbox key. Anyone can add an entry or take one back by its id;
 * only the unlocked vault's keyring can read them. Every call is serialized, so appends never interleave with a drain.
 */
@OptIn(ExperimentalEncodingApi::class)
class SealedInbox(
    private val file: InboxFile,
    private val budgetId: String,
    private val kem: MlKem? = platformMlKem(),
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun seal(
        publicKey: ByteArray,
        payload: ByteArray,
    ): String = lock.withLock { SealedBox.newEntryId().also { append(publicKey, it, payload) } }

    /**
     * Moves what [keyring] opens to [target], sealed to [publicKey] under the same entry ids. An entry leaves this inbox
     * only once it's saved there, so a stop on the way neither loses nor doubles it.
     */
    suspend fun moveTo(
        target: SealedInbox,
        publicKey: ByteArray,
        keyring: InboxKeyring,
    ): InboxDrain =
        drain(keyring) { entry, _ ->
            if (!target.holds(entry.entryId)) target.append(publicKey, entry.entryId, entry.payload)
            true
        }

    /** Deletes everything waiting for good. */
    suspend fun discardAll() = lock.withLock { file.remove(file.lines().toSet()) }

    /** Takes back [entryId] before it's added; false when it isn't waiting any more. */
    suspend fun withdraw(entryId: String): Boolean =
        lock.withLock {
            val lines = file.lines()
            val waiting = lines.mapNotNull(::headerOf).any { it.entryId == entryId }
            if (!waiting || WITHDRAWN + entryId in lines) return@withLock false
            file.append(WITHDRAWN + entryId)
            true
        }

    /**
     * How many entries are still to be added, as far as that shows without their keys. [whenNone] runs before anything
     * else can be sealed.
     */
    suspend fun waitingCount(whenNone: () -> Unit = {}): Int =
        lock.withLock {
            val lines = file.lines()
            val withdrawn = withdrawnIn(lines)
            val waiting = lines.count { it.startsWith(ENTRY) && headerOf(it)?.entryId !in withdrawn }
            if (waiting == 0) whenNone()
            waiting
        }

    /** Deletes one waiting [line] for good. */
    suspend fun discard(line: String) = lock.withLock { file.remove(setOf(line)) }

    /** The keys that waiting entries need, which a [keyring] must not drop. */
    suspend fun keyIds(): Set<String> = lock.withLock { file.lines().mapNotNullTo(mutableSetOf()) { headerOf(it)?.keyId } }

    /**
     * Opens every waiting entry with [keyring] and hands it to [apply] with its line, oldest first. An entry is marked and
     * leaves the inbox only when [apply] returns true, and [apply] must be idempotent by entry id, so a crash in between
     * can't add it twice. Every other entry stays: refused, unreadable, or waiting for ML-KEM on this device.
     */
    suspend fun drain(
        keyring: InboxKeyring,
        apply: suspend (OpenedEntry, String) -> Boolean,
    ): InboxDrain =
        lock.withLock {
            val lines = file.lines()
            val withdrawn = withdrawnIn(lines)
            val keys = keyring.keys().associateBy { it.keyId }
            val kept = mutableSetOf<String>()
            val unreadable = mutableListOf<String>()
            var applied = 0
            lines.filter { it.startsWith(ENTRY) }.forEach { line ->
                val sealed = decode(line)
                val header = sealed?.let(SealedBox::header)
                if (header != null && (header.entryId in withdrawn || keyring.isApplied(header.entryId))) return@forEach
                val opened =
                    try {
                        sealed?.let { withContext(cryptoDispatcher) { open(keys[header?.keyId], it) } }
                    } catch (_: MlKemUnavailableException) {
                        kept += line
                        return@forEach
                    }
                if (opened != null && apply(opened, line)) {
                    keyring.markApplied(opened.entryId)
                    applied++
                } else {
                    kept += line
                    if (opened == null) unreadable += line
                }
            }
            val handled = lines.toSet() - kept
            if (handled.isNotEmpty()) file.remove(handled)
            InboxDrain(applied, unreadable)
        }

    private suspend fun append(
        publicKey: ByteArray,
        entryId: String,
        payload: ByteArray,
    ) {
        val sealed = withContext(cryptoDispatcher) { SealedBox.seal(publicKey, budgetId, entryId, payload, kem) }
        file.append(ENTRY + Base64.encode(sealed))
    }

    private suspend fun holds(entryId: String): Boolean = file.lines().any { headerOf(it)?.entryId == entryId }

    private fun open(
        pair: InboxKeyPair?,
        sealed: ByteArray,
    ): OpenedEntry? =
        pair?.let {
            try {
                SealedBox.open(it, budgetId, sealed, kem)
            } catch (_: SealedEntryException) {
                null
            }
        }
}

private fun withdrawnIn(lines: List<String>): Set<String> =
    lines.filter { it.startsWith(WITHDRAWN) }.map { it.removePrefix(WITHDRAWN) }.toSet()

private fun headerOf(line: String): SealedHeader? = decode(line)?.let(SealedBox::header)

@OptIn(ExperimentalEncodingApi::class)
private fun decode(line: String): ByteArray? =
    line.takeIf { it.startsWith(ENTRY) }?.let { runCatching { Base64.decode(it.removePrefix(ENTRY)) }.getOrNull() }

private const val ENTRY = "e "
private const val WITHDRAWN = "x "
private val lock = Mutex()
