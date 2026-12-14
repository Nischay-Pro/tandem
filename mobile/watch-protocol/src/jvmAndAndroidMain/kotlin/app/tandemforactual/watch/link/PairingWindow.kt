package app.tandemforactual.watch.link

import java.util.concurrent.atomic.AtomicBoolean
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
    private val closing = AtomicBoolean(false)
    internal val attempt = Mutex()

    val status: StateFlow<PairingStatus> = mutableStatus.asStateFlow()

    /** Why each attempt that didn't link failed, oldest first. */
    val failures: StateFlow<List<LinkFailure>> = mutableFailures.asStateFlow()

    /** Stops accepting watches. A watch whose key is already being stored still links. */
    fun close() {
        closing.set(true)
        mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.CLOSED)
    }

    internal val isOpen: Boolean get() = status.value == PairingStatus.WAITING

    /** Takes the window for an attempt about to store its key, unless it closed first: a close before this always wins. */
    internal fun claim(): Boolean = mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.LINKING)

    internal fun linked() {
        mutableStatus.value = PairingStatus.LINKED
    }

    /** Counts an attempt that didn't link for [failure] and hands back a window it claimed, unless the window closed meanwhile. */
    internal fun failed(failure: LinkFailure) {
        mutableFailures.value += failure
        mutableStatus.compareAndSet(PairingStatus.LINKING, PairingStatus.WAITING)
        val next =
            when {
                closing.get() -> PairingStatus.CLOSED
                mutableFailures.value.size >= MAX_PAIRING_ATTEMPTS -> PairingStatus.TOO_MANY_ATTEMPTS
                else -> return
            }
        mutableStatus.compareAndSet(PairingStatus.WAITING, next)
    }
}
