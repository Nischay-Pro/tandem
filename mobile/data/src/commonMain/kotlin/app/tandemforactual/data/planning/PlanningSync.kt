package app.tandemforactual.data.planning

import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.requireWritable

/** One page of the service's message feed, with the service's hash once the feed is read to the end. */
data class PlanningMessagePage(
    val messages: List<SealedPlanningMessage>,
    val cursor: Long,
    val hasMore: Boolean,
    val hash: Int,
)

/** The extension sync service for one budget. */
interface PlanningTransport {
    suspend fun key(): WrappedPlanningKey?

    suspend fun putKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): Boolean

    /**
     * Starts planning sync over with [key] when no device can unwrap the shared one: swaps it in if the shared key is
     * still [expectedKeyId] and drops every message stored so far. Returns null once done, or the refusal naming the key
     * the service holds instead, from the same answer. Throws [PlanningResetUnsupportedException] when the service is too
     * old to do it.
     */
    suspend fun resetKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): PlanningStartOverRefused?

    /** Deletes whatever is still stored under a key other than the shared one, as a start over cut short can leave. */
    suspend fun dropOtherKeys()

    suspend fun messages(after: Long): PlanningMessagePage

    /** Stores [messages]; the service keeps only each cell's newest, so sending one again is harmless. */
    suspend fun send(messages: List<SealedPlanningMessage>)
}

/** Why a start over didn't happen. */
enum class PlanningStartOverRefusal {
    /** Another device changed the shared key first. */
    CHANGED,

    /** This device can unwrap the shared key after all. */
    OPENS,

    /** There is no shared key to start over from. */
    NO_KEY,
}

/** A start over that didn't happen, and the shared key the service holds; [sharedKeyId] is null when unknown or none. */
class PlanningStartOverRefused(
    val reason: PlanningStartOverRefusal,
    val sharedKeyId: String?,
)

class PlanningResetUnsupportedException : IllegalStateException("This server can't start planning sync over.")

data class PlanningSyncResult(
    val uploaded: Int,
    val downloaded: Int,
    /** Why a change is still waiting to go up, when sending it failed. */
    val refused: Exception? = null,
)

/**
 * Exchanges one budget's planning messages with extension sync, the way Actual syncs budget data: local changes go up as
 * sealed per-field messages, everything newer than this device's cursor comes down, and each field keeps the message
 * with the newest timestamp. When the service's Merkle hash still differs afterwards, as after it was restored from a
 * backup or lost a send, every message goes up again and the whole feed comes down. While [writeLock] is locked it only
 * downloads.
 */
class PlanningSync(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val transport: PlanningTransport,
    private val writeLock: WriteLock = UnlockedWriteLock,
    now: () -> Long,
) {
    private val log = PlanningLog(dao, budgetId, now = now)
    private val exchange = PlanningExchange(dao, budgetId, transport, log)

    /** The shared key as [agreeOnKey] last found or stored it, so checking how it's wrapped costs no second request. */
    private var agreed: WrappedPlanningKey? = null

    /**
     * Agrees on one planning key: shares this device's key wrapped under [secret], which is a [wrapping], if none exists
     * yet, else adopts the shared one.
     */
    suspend fun agreeOnKey(
        localKey: ByteArray,
        secret: ByteArray,
        wrapping: PlanningKeyWrapping,
    ): ByteArray {
        // Every exchange starts here; one that waited through a replacement must not run over the old copy.
        withPlanningLock { dao.requireNotReplaced() }
        val shared = transport.key()
        return when {
            shared != null -> PlanningKeys.unwrap(shared.also { agreed = it }, secret, budgetId)
            writeLock.reasonFor(budgetId) != null -> localKey
            else -> shareKey(localKey, secret, wrapping)
        }
    }

    private suspend fun shareKey(
        localKey: ByteArray,
        secret: ByteArray,
        wrapping: PlanningKeyWrapping,
    ): ByteArray {
        val wrapped = PlanningKeys.wrap(localKey, secret, budgetId, wrapping)
        if (transport.putKey(wrapped, null)) return localKey.also { agreed = wrapped }
        val stored = transport.key() ?: throw PlanningFileNotReadyException("planning.key")
        return PlanningKeys.unwrap(stored, secret, budgetId).also { agreed = stored }
    }

    /** Whether [secret] unwraps the shared key as [agreeOnKey] last saw it; false before it ran. */
    fun opensAgreedKey(secret: ByteArray): Boolean = agreed?.let { opens(it, secret, budgetId) } == true

    /** Whether [key] is the shared key [agreeOnKey] last saw, by its check, however that one is wrapped. */
    fun holdsAgreedKey(key: ByteArray): Boolean = agreed?.let { holds(it, key) } == true

    /**
     * Wraps the shared key under [secret] when this device holds it as [planningKey] but [secret] doesn't open it yet. The
     * planning key stays the same, so devices doing this at once each leave a key that unwraps to it. Nothing goes up
     * unless [planningKey] matches the shared key's check and the new wrap opens with [secret], or while [writeLock] is
     * locked; the next sync tries again. Returns whether [secret] opens the shared key now.
     */
    suspend fun rewrapSharedKey(
        planningKey: ByteArray,
        secret: ByteArray,
        wrapping: PlanningKeyWrapping,
    ): Boolean {
        val shared = agreed ?: transport.key() ?: return false
        if (opens(shared, secret, budgetId)) return true
        if (writeLock.reasonFor(budgetId) != null || !holds(shared, planningKey)) return false
        val rewrapped = PlanningKeys.wrap(planningKey, secret, budgetId, wrapping)
        if (!opens(rewrapped, secret, budgetId) || !transport.putKey(rewrapped, shared.keyId)) return false
        agreed = rewrapped
        return true
    }

    /**
     * Replaces the shared planning key, as after losing a device: takes in other devices' changes, swaps the wrapped key
     * only if it is still [from], which drops what the service held, then moves local messages and [keep] over to [to] and
     * queues every message to go up again. Devices that don't know [newSecret] can no longer unwrap the key. Returns
     * false when another device's key change won.
     */
    suspend fun rotate(
        from: ByteArray,
        to: ByteArray,
        newSecret: ByteArray,
        keep: (ByteArray) -> Unit,
    ): Boolean {
        writeLock.requireWritable(budgetId)
        withPlanningLock { dao.requireNotReplaced() }
        exchange.download(PlanningCipher(from))
        val wrapped = PlanningKeys.wrap(to, newSecret, budgetId, PlanningKeyWrapping.RECOVERY_KEY)
        if (!transport.putKey(wrapped, PlanningKeys.keyId(from))) return false
        switchKey(from, to, keep)
        log.restart()
        return true
    }

    /**
     * Starts the shared planning key over when no device left can unwrap it, as once every holder of the recovery key is
     * gone. It goes ahead only while the shared key is still [stuckOn], the one this device failed to unwrap, and none of
     * [secrets] can unwrap it, so a device that fell behind can't wipe another device's start over. This device's messages
     * move from [from] to [to] first, then [to] wrapped under [newSecret] replaces the shared key, which drops everything
     * the old key sealed. Devices still on the old key ask for the new recovery key. Returns null once started over, or
     * the shared key it found instead when that changed or this device can open it after all.
     */
    suspend fun startOver(
        from: ByteArray,
        to: ByteArray,
        newSecret: ByteArray,
        stuckOn: String,
        secrets: List<ByteArray>,
        keep: (ByteArray) -> Unit,
    ): PlanningStartOverRefused? {
        writeLock.requireWritable(budgetId)
        val shared = transport.key()
        val refused =
            when {
                shared == null -> PlanningStartOverRefused(PlanningStartOverRefusal.NO_KEY, null)
                shared.keyId != stuckOn -> PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, shared.keyId)
                secrets.any { opens(shared, it, budgetId) } -> PlanningStartOverRefused(PlanningStartOverRefusal.OPENS, shared.keyId)
                else -> null
            }
        if (refused != null) return refused
        switchKey(from, to, keep)
        log.restart()
        return transport.resetKey(PlanningKeys.wrap(to, newSecret, budgetId, PlanningKeyWrapping.RECOVERY_KEY), stuckOn)
    }

    /**
     * Settles a start over whose outcome this device never heard: true when the shared key is [pendingKeyId], the one it
     * asked for, after deleting whatever the old key left behind; false when the server holds another key; null when
     * there is no shared key to tell by.
     */
    suspend fun settleStartOver(pendingKeyId: String): Boolean? {
        val shared = transport.key() ?: return null
        if (shared.keyId != pendingKeyId) return false
        transport.dropOtherKeys()
        return true
    }

    /** Whether [secret] unwraps the shared key as it is now; null when there is no shared key to check it against. */
    suspend fun opensSharedKey(secret: ByteArray): Boolean? = transport.key()?.let { opens(it, secret, budgetId) }

    /**
     * Re-seals local messages under [to] before [keep] stores it, so a switch cut short never leaves them under a key
     * this device no longer has; the second pass takes in changes saved under [from] meanwhile.
     */
    suspend fun switchKey(
        from: ByteArray,
        to: ByteArray,
        keep: (ByteArray) -> Unit,
    ) {
        log.rekey(PlanningCipher(from), PlanningCipher(to))
        keep(to)
        log.rekey(PlanningCipher(from), PlanningCipher(to))
    }

    suspend fun sync(cipher: PlanningCipher): PlanningSyncResult {
        val sending = writeLock.reasonFor(budgetId) == null
        exchange.refused = null
        var uploaded = if (sending) exchange.upload(cipher) else 0
        val (received, hash) = exchange.download(cipher)
        var downloaded = received
        if (sending && hash != log.hash() && dao.pendingMessages(budgetId).isEmpty()) {
            log.restart()
            uploaded += exchange.upload(cipher)
            downloaded += exchange.download(cipher).first
        }
        return PlanningSyncResult(uploaded, downloaded, exchange.refused)
    }
}

private fun holds(
    shared: WrappedPlanningKey,
    key: ByteArray,
): Boolean = shared.keyId == PlanningKeys.keyId(key) && shared.keyCheck.contentEquals(PlanningKeys.check(key))

private fun opens(
    shared: WrappedPlanningKey,
    secret: ByteArray,
    budgetId: String,
): Boolean = runCatching { PlanningKeys.unwrap(shared, secret, budgetId) }.isSuccess
