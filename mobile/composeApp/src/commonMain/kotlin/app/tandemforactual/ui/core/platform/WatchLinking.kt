@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * A watch linked straight to this device over Bluetooth; [lastConnectedAtEpochMs] is null until it first connects, and
 * [unlinking] is true once it was unlinked here but has yet to hear it.
 */
data class WatchListing(
    val id: String,
    val name: String,
    val linkedAtEpochMs: Long,
    val lastConnectedAtEpochMs: Long?,
    val unlinking: Boolean = false,
)

/** What a watch shows for this device to read while linking. */
enum class WatchProofKind {
    QR_CODE,
    CODE,
}

/** Where an open linking window stands. */
enum class WatchWindowStatus {
    WAITING,
    LINKING,
    LINKED,
    TOO_MANY_ATTEMPTS,
    CLOSED,
}

/** Why one attempt to link a watch didn't link. */
enum class WatchAttemptFailure {
    WRONG_CODE,
    NOT_GENUINE,
    LOST,
    UPDATE,
    NOT_SAVED,
    CANCELLED,
}

enum class BluetoothState {
    ON,
    OFF,
    MISSING,
}

/** This device accepting one new watch until [close], or until it links or too many attempts fail. */
interface WatchLinkWindow {
    val status: Flow<WatchWindowStatus>

    /** Why each failed attempt failed, oldest first. */
    val failures: Flow<List<WatchAttemptFailure>>

    fun close()
}

/** Links watches to this device over Bluetooth and unlinks them. Only Android offers it. */
interface WatchLinking {
    /** Whether this device can link a watch at all, which takes Bluetooth. */
    val canLink: Boolean

    /** How many watches are linked, kept current as they link and unlink. */
    val linkedCount: StateFlow<Int>

    /** The Bluetooth state now and after every change. */
    val bluetooth: Flow<BluetoothState>

    fun turnOnBluetooth()

    /** The linked watches and those yet to hear they were unlinked, oldest first, or null when they can't be read. */
    suspend fun watches(): List<WatchListing>?

    /** Unlinks [id] and tells the watch now or when it next connects, returning false when that failed. */
    suspend fun unlink(id: String): Boolean

    /** Forgets [id], a watch yet to hear it was unlinked, without waiting to tell it; false when that failed. */
    suspend fun forget(id: String): Boolean

    /** [text] as the watch's [kind] of proof, or null when it can't be one. */
    fun proof(
        kind: WatchProofKind,
        text: String,
    ): String?

    /**
     * Opens linking; [proof] asks, in the attempt counted from 0, for what the watch shows, or gets null when the person
     * gave up.
     */
    fun open(proof: suspend (WatchProofKind, Int) -> String?): WatchLinkWindow
}

val LocalWatchLinking = staticCompositionLocalOf<WatchLinking?> { null }

internal enum class NearbyDevicesStatus {
    ALLOWED,

    /** Not asked yet, so asking shows the system prompt. */
    ASK,

    /** Turned down; only the system settings can allow it now. */
    DENIED,
}

/** Whether Tandem may connect to nearby devices, and [request] to ask, or to open the system settings once turned down. */
internal class NearbyDevicesAccess(
    val status: NearbyDevicesStatus,
    val request: () -> Unit,
)

/** Access to nearby devices, asked for only when [NearbyDevicesAccess.request] runs. */
@Composable
internal expect fun rememberNearbyDevicesAccess(): NearbyDevicesAccess
