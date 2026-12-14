package app.tandemforactual.watch.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** Where an open pairing window stands. */
enum class PairingStatus {
    WAITING,
    LINKED,
    TOO_MANY_ATTEMPTS,
    CLOSED,
}

/** The phone accepting one new watch; [approve] shows the code and returns whether the user confirmed it. */
class PairingWindow internal constructor(
    internal val approve: suspend (String) -> Boolean,
) {
    private val mutableStatus = MutableStateFlow(PairingStatus.WAITING)
    private var failures = 0
    internal val attempt = Mutex()

    val status: StateFlow<PairingStatus> = mutableStatus.asStateFlow()

    fun close() {
        mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.CLOSED)
    }

    internal fun failed() {
        failures++
        if (failures >= MAX_PAIRING_ATTEMPTS) mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.TOO_MANY_ATTEMPTS)
    }

    internal val isOpen: Boolean get() = status.value == PairingStatus.WAITING

    /** Marks the window linked unless it closed meanwhile; a close always wins. */
    internal fun linked(): Boolean = mutableStatus.compareAndSet(PairingStatus.WAITING, PairingStatus.LINKED)
}
