package app.tandemforactual.android.watch

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.WatchAttemptFailure
import app.tandemforactual.ui.core.platform.WatchLinkWindow
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.WatchWindowStatus
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingStatus
import app.tandemforactual.watch.link.PairingWindow
import app.tandemforactual.watch.link.isPairingQr
import app.tandemforactual.watch.link.pairingCode
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Settings' way to link and unlink watches over Tandem's own Bluetooth link. */
internal class AndroidWatchLinking(
    context: Context,
) : WatchLinking {
    private val context = context.applicationContext

    override val canLink: Boolean = this.context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)

    override val linkedCount: StateFlow<Int> = LinkedWatchCount.linked

    override val bluetooth: Flow<BluetoothState> =
        callbackFlow {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        trySend(bluetoothState())
                    }
                }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            trySend(bluetoothState())
            awaitClose { context.unregisterReceiver(receiver) }
        }.distinctUntilChanged()

    override fun turnOnBluetooth() {
        try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            return
        }
    }

    override suspend fun watches(): List<WatchListing>? =
        readable {
            WatchLinkHost.parts(context).store.watches().map {
                WatchListing(it.linkId, it.name, it.createdAtEpochMs, it.lastConnectedAtEpochMs, it.unlinkedAtEpochMs != null)
            }
        }

    override suspend fun unlink(id: String): Boolean = readable { WatchLinkHost.unlink(context, id) } != null

    override suspend fun forget(id: String): Boolean =
        readable {
            WatchLinkHost.parts(context).store.remove(id)
            WatchLinkHost.stopWhenUnlinked(context)
        } != null

    override fun proof(
        kind: WatchProofKind,
        text: String,
    ): String? =
        when (kind) {
            WatchProofKind.QR_CODE -> text.takeIf(::isPairingQr)
            WatchProofKind.CODE -> pairingCode(text)
        }

    override fun open(proof: suspend (WatchProofKind, Int) -> String?): WatchLinkWindow {
        val asked = AskedAttempts()
        val window = WatchLinkHost.openPairing(context) { method -> proof(method.kind(), asked.mark()) }
        asked.window = window
        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)
        return LinkingWindow(window, asked)
    }

    private fun bluetoothState(): BluetoothState {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return BluetoothState.MISSING
        return if (adapter.isEnabled) BluetoothState.ON else BluetoothState.OFF
    }
}

/** A pairing window as Settings sees it; closing it also lets the listener stop when nothing else needs it. */
private class LinkingWindow(
    private val window: PairingWindow,
    private val asked: AskedAttempts,
) : WatchLinkWindow {
    override val status: Flow<WatchWindowStatus> = window.status.map { it.forSettings() }

    override val failures: Flow<List<WatchAttemptFailure>> = window.failures.map { it.forSettings(asked.attempts) }

    override fun close() {
        window.close()
        WatchLinkHost.release(WatchLinkHolder.PAIRING)
    }
}

/** Which attempts, counted from 0, reached the point of asking for the QR code or code. */
private class AskedAttempts {
    @Volatile var window: PairingWindow? = null
    val attempts: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Records that the attempt under way asked, returning its number; before any failure that is attempt 0. */
    fun mark(): Int {
        val attempt = window?.failures?.value?.size ?: 0
        attempts += attempt
        return attempt
    }
}

/** [block]'s result, or null when the link store failed. */
internal suspend fun <T> readable(block: suspend () -> T): T? =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalStateException) {
        null
    } catch (_: IOException) {
        null
    }

internal fun PairingMethod.kind(): WatchProofKind =
    when (this) {
        PairingMethod.QR_CODE -> WatchProofKind.QR_CODE
        PairingMethod.TYPED_CODE -> WatchProofKind.CODE
    }

internal fun PairingStatus.forSettings(): WatchWindowStatus =
    when (this) {
        PairingStatus.WAITING -> WatchWindowStatus.WAITING
        PairingStatus.LINKING -> WatchWindowStatus.LINKING
        PairingStatus.LINKED -> WatchWindowStatus.LINKED
        PairingStatus.TOO_MANY_ATTEMPTS -> WatchWindowStatus.TOO_MANY_ATTEMPTS
        PairingStatus.CLOSED -> WatchWindowStatus.CLOSED
    }

/** Each attempt's failure; one that failed its checks before asking came from a watch that isn't what it claims. */
internal fun List<LinkFailure>.forSettings(asked: Set<Int>): List<WatchAttemptFailure> =
    mapIndexed { attempt, failure -> failure.forSettings(attempt in asked) }

internal fun LinkFailure.forSettings(asked: Boolean): WatchAttemptFailure =
    when (this) {
        LinkFailure.AUTHENTICATION -> if (asked) WatchAttemptFailure.WRONG_CODE else WatchAttemptFailure.NOT_GENUINE
        LinkFailure.UPDATE_PHONE -> WatchAttemptFailure.UPDATE
        LinkFailure.UPDATE_WATCH -> WatchAttemptFailure.UPDATE
        LinkFailure.PHONE_FAILED -> WatchAttemptFailure.NOT_SAVED
        LinkFailure.REJECTED -> WatchAttemptFailure.CANCELLED
        LinkFailure.CLOSED -> WatchAttemptFailure.LOST
        LinkFailure.MALFORMED -> WatchAttemptFailure.LOST
        LinkFailure.TIMEOUT -> WatchAttemptFailure.LOST
        LinkFailure.UNKNOWN_LINK -> WatchAttemptFailure.LOST
        LinkFailure.BUSY -> WatchAttemptFailure.LOST
        LinkFailure.UNLINKED -> WatchAttemptFailure.LOST
    }
