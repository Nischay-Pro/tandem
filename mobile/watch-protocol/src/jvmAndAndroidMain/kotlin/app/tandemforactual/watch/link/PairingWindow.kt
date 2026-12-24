package app.tandemforactual.watch.link

import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How the user shows the phone which watch to link. */
@Serializable
enum class PairingMethod(
    internal val id: Byte,
) {
    /** The watch shows a QR code and the phone scans it. */
    @SerialName("qr")
    QR_CODE(QR_METHOD_ID),

    /** The watch shows a code and the user types it on the phone; the code is the password of a J-PAKE exchange. */
    @SerialName("code")
    TYPED_CODE(TYPED_METHOD_ID),
}

/** Where an open pairing window stands. */
enum class PairingStatus {
    WAITING,
    LINKING,
    LINKED,
    TOO_MANY_ATTEMPTS,
    CLOSED,
}

/**
 * The phone accepting one new watch. [proof] asks the user for what the watch shows, by its [PairingMethod]: the
 * scanned QR code's text or the typed code, or null when they give up.
 */
class PairingWindow internal constructor(
    internal val proof: suspend (PairingMethod) -> String?,
) {
    private val mutableStatus = MutableStateFlow(PairingStatus.WAITING)
    private val mutableFailures = MutableStateFlow<List<LinkFailure>>(emptyList())
    internal val attempt = Mutex()

    /** Every decision about who the attempt is, whether the user answered it and what the window does next is made under this lock. */
    private val lock = Any()
    private var closing = false
    private var current: Job? = null
    private var answered = false
    private var counted = 0
    private val replaced = mutableSetOf<Job>()

    val status: StateFlow<PairingStatus> = mutableStatus.asStateFlow()

    /** How each attempt that didn't link ended, oldest first, one entry per attempt; one the watch or a newer attempt ended before the user answered shows as [LinkFailure.REJECTED] and isn't counted. */
    val failures: StateFlow<List<LinkFailure>> = mutableFailures.asStateFlow()

    /** Stops accepting watches. A watch whose key is already being stored still links. */
    fun close() {
        synchronized(lock) {
            closing = true
            mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.CLOSED)
        }
    }

    /**
     * Starts an attempt as [job], ending an earlier one the user hasn't answered yet, such as one the watch gave up
     * without the phone noticing, and returns once [job] holds the window. False, so the watch is told the phone is busy,
     * when the window is closed or the earlier attempt has its answer, which no other device can push out.
     */
    internal suspend fun begin(job: Job): Boolean {
        val older =
            synchronized(lock) {
                val running = current?.takeIf { it.isActive }
                if (status.value != PairingStatus.WAITING || (running != null && answered)) return false
                current = job
                answered = false
                running?.also { replaced += it }
            }
        older?.cancelAndJoin()
        attempt.lock()
        return true
    }

    /** Records that the user answered [job]'s prompt; false when a newer attempt has replaced it, which drops the answer. */
    internal fun answered(job: Job): Boolean =
        synchronized(lock) {
            (current === job).also { if (it) answered = true }
        }

    /** Takes the window for [job], the newest attempt and an answered one, about to store its key, unless it closed first. */
    internal fun claim(job: Job): Boolean =
        synchronized(lock) {
            current === job && answered && mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.LINKING)
        }

    /**
     * Ends [job]'s attempt: linked when [linkedId] is set, else failed for [failure]. An attempt that was replaced or
     * whose watch left before the user answered doesn't count, and whatever the reason the window opens again.
     */
    internal fun finish(
        job: Job,
        linkedId: String?,
        failure: LinkFailure,
    ) {
        synchronized(lock) {
            val wasReplaced = replaced.remove(job)
            val mine = current === job
            val wasAnswered = mine && answered
            if (mine) {
                current = null
                answered = false
            }
            if (linkedId != null) {
                mutableStatus.value = PairingStatus.LINKED
                return
            }
            val quiet = wasReplaced || (!wasAnswered && failure in UNANSWERED_ENDS)
            mutableFailures.value += if (quiet) LinkFailure.REJECTED else failure
            if (!quiet) counted++
            mutableStatus.compareAndSet(PairingStatus.LINKING, PairingStatus.WAITING)
            val next =
                when {
                    closing -> PairingStatus.CLOSED
                    counted >= MAX_PAIRING_ATTEMPTS -> PairingStatus.TOO_MANY_ATTEMPTS
                    else -> return
                }
            mutableStatus.compareAndSet(PairingStatus.WAITING, next)
        }
    }
}

/** How an attempt the user never answered ends when its watch leaves, gives up or is told to stop; none of them is a guess. */
private val UNANSWERED_ENDS = setOf(LinkFailure.CLOSED, LinkFailure.TIMEOUT, LinkFailure.REJECTED)
