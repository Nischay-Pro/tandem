package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.WATCH_LINK_SLOW_MILLIS
import app.tandemforactual.ui.core.WATCH_LIST_REFRESH_MILLIS
import app.tandemforactual.ui.core.WATCH_LIST_REFRESH_WINDOW_MILLIS
import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.NearbyDevicesStatus
import app.tandemforactual.ui.core.platform.WatchAttemptFailure
import app.tandemforactual.ui.core.platform.WatchLinkWindow
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.WatchWindowStatus
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal enum class LinkStage {
    WAITING,
    CHECKING,
    LINKED,
    TOO_MANY_ATTEMPTS,
}

/** What linking tells the person beside the scanner or code field. */
internal enum class LinkNotice {
    WRONG_CODE,
    NOT_GENUINE,
    LOST,
    UPDATE,
    NOT_SAVED,
    WATCH_SHOWS_CODE,
    WATCH_SHOWS_QR,
    NOT_A_LINK_QR,
    INCOMPLETE_CODE,
    CODE_KEPT,
    EXPIRED,
}

/** Where linking stands; [slow] once no watch has asked for a while, so the screen suggests what to check. */
internal data class LinkFlowState(
    val stage: LinkStage = LinkStage.WAITING,
    val mode: WatchProofKind = WatchProofKind.QR_CODE,
    val notice: LinkNotice? = null,
    val slow: Boolean = false,
)

/**
 * One go at linking a watch: [linking] opens a window, the watch asks for its QR code or its code, and what the person
 * scans or types while it asks is handed over. A QR code is handed over at most once, as the watch makes a new one for
 * every attempt. The screen follows whichever the watch shows.
 */
internal class WatchLinkFlow(
    private val linking: WatchLinking,
    private val scope: CoroutineScope,
    private val slowAfterMillis: Long = WATCH_LINK_SLOW_MILLIS,
) {
    private val mutableState = MutableStateFlow(LinkFlowState())
    private val asking = MutableStateFlow<ProofAsk?>(null)
    private val spentScans = mutableSetOf<String>()
    private var window: WatchLinkWindow? = null
    private var watching: Job? = null

    @Volatile private var session = 0

    private val earlyCode = KeptCode()

    @Volatile private var finished = 0

    @Volatile private var asked = false

    val state: StateFlow<LinkFlowState> = mutableState.asStateFlow()

    /** Opens a new window, closing any earlier one. */
    fun start() {
        close()
        spentScans.clear()
        earlyCode.clear()
        finished = 0
        asked = false
        mutableState.update { LinkFlowState(mode = it.mode) }
        val opened = session
        val shown = linking.open { kind, attempt -> answer(opened, kind, attempt) }
        window = shown
        watching =
            scope.launch {
                launch { shown.status.collect(::statusChanged) }
                launch {
                    shown.failures.collect {
                        finished = it.size
                        it.lastOrNull()?.let(::failed)
                    }
                }
                delay(slowAfterMillis)
                if (!asked) mutableState.update { it.copy(slow = it.stage == LinkStage.WAITING) }
            }
    }

    /** Takes a QR code the camera read while the watch asks for one; a code read before is ignored. */
    fun scanned(text: String) {
        if (text in spentScans || mutableState.value.stage != LinkStage.WAITING) return
        val ask = asking.value?.takeIf { it.kind == WatchProofKind.QR_CODE } ?: return
        spentScans += text
        val proof = linking.proof(WatchProofKind.QR_CODE, text)
        if (proof == null) notice(LinkNotice.NOT_A_LINK_QR) else hand(ask, proof)
    }

    /**
     * Takes a typed code, returning false when it isn't a whole code. One typed before the watch asks is kept for the
     * attempt under way and handed over only if that attempt asks; a later one never gets it, and one typed after the
     * code expired is turned down as expired. While the watch asks for
     * its QR code, the person is told to scan it instead.
     */
    fun typed(text: String): Boolean {
        val proof = linking.proof(WatchProofKind.CODE, text)
        if (proof == null) {
            notice(LinkNotice.INCOMPLETE_CODE)
            return false
        }
        val ask = asking.value
        when {
            ask == null && state.value.notice == LinkNotice.EXPIRED -> {
                notice(LinkNotice.EXPIRED)
            }

            ask == null -> {
                earlyCode.keep(session, finished, proof)
                notice(LinkNotice.CODE_KEPT)
                asking.value
                    ?.takeIf { it.kind == WatchProofKind.CODE }
                    ?.let { late -> earlyCode.takeFor(late.session, late.attempt)?.let { hand(late, it) } }
            }

            ask.kind == WatchProofKind.CODE -> {
                hand(ask, proof)
            }

            else -> {
                notice(LinkNotice.WATCH_SHOWS_QR)
            }
        }
        return true
    }

    fun useMode(mode: WatchProofKind) {
        mutableState.update { it.copy(mode = mode, notice = null) }
    }

    /** Stops linking and turns down an attempt still waiting; a watch whose key is already being saved still links. */
    fun close() {
        session++
        asking.getAndUpdate { null }?.proof?.complete(null)
        watching?.cancel()
        watching = null
        window?.close()
        window = null
    }

    private suspend fun answer(
        opened: Int,
        kind: WatchProofKind,
        attempt: Int,
    ): String? {
        val ask = ProofAsk(opened, kind, attempt)
        if (!takeTurn(ask)) return null
        asked = true
        mutableState.update {
            val shows = if (kind == WatchProofKind.CODE) LinkNotice.WATCH_SHOWS_CODE else LinkNotice.WATCH_SHOWS_QR
            val notice =
                when {
                    it.notice == LinkNotice.NOT_GENUINE -> it.notice
                    it.mode != kind -> shows
                    else -> it.notice.takeIf { standing -> standing in STANDING_NOTICES }
                }
            it.copy(mode = kind, slow = false, notice = notice)
        }
        if (kind == WatchProofKind.CODE) earlyCode.takeFor(opened, attempt)?.let { hand(ask, it) }
        return try {
            ask.proof.await()
        } catch (expired: TimeoutCancellationException) {
            if (asking.value === ask && ask.session == session) notice(LinkNotice.EXPIRED)
            throw expired
        } finally {
            asking.compareAndSet(ask, null)
        }
    }

    /**
     * Makes [ask] the one waiting, turning down an earlier one of the same or an older window. An ask from a window
     * that is already closed, or older than the one waiting, waits for nothing.
     */
    private fun takeTurn(ask: ProofAsk): Boolean {
        var swapped = false
        while (!swapped) {
            val current = asking.value
            if (ask.session != session || (current != null && current.session > ask.session)) return false
            swapped = asking.compareAndSet(current, ask)
            if (swapped) current?.proof?.complete(null)
        }
        val live = ask.session == session
        if (!live) asking.compareAndSet(ask, null)
        return live
    }

    private fun hand(
        ask: ProofAsk,
        proof: String,
    ) {
        if (!ask.proof.complete(proof)) return
        mutableState.update { it.copy(stage = LinkStage.CHECKING, notice = null, slow = false) }
    }

    private fun notice(notice: LinkNotice) {
        mutableState.update { it.copy(notice = notice) }
    }

    private fun statusChanged(status: WatchWindowStatus) {
        val stage =
            when (status) {
                WatchWindowStatus.LINKING -> LinkStage.CHECKING
                WatchWindowStatus.LINKED -> LinkStage.LINKED
                WatchWindowStatus.TOO_MANY_ATTEMPTS -> LinkStage.TOO_MANY_ATTEMPTS
                WatchWindowStatus.WAITING, WatchWindowStatus.CLOSED -> return
            }
        mutableState.update { it.copy(stage = stage, notice = null, slow = false) }
    }

    private fun failed(failure: WatchAttemptFailure) {
        earlyCode.clear()
        val notice =
            when (failure) {
                WatchAttemptFailure.WRONG_CODE -> LinkNotice.WRONG_CODE
                WatchAttemptFailure.NOT_GENUINE -> LinkNotice.NOT_GENUINE
                WatchAttemptFailure.LOST -> LinkNotice.LOST
                WatchAttemptFailure.UPDATE -> LinkNotice.UPDATE
                WatchAttemptFailure.NOT_SAVED -> LinkNotice.NOT_SAVED
                WatchAttemptFailure.CANCELLED -> null
            }
        mutableState.update {
            if (it.stage in
                FINAL_STAGES
            ) {
                it
            } else {
                it.copy(
                    stage = LinkStage.WAITING,
                    notice =
                        notice ?: it.notice.takeIf { kept -> kept == LinkNotice.EXPIRED },
                )
            }
        }
    }
}

/** The watch asking for its QR code or code in one attempt; [proof] completes with what was handed over, or null. */
private class ProofAsk(
    val session: Int,
    val kind: WatchProofKind,
    val attempt: Int,
) {
    val proof = CompletableDeferred<String?>()
}

/**
 * A code typed before the watch asked for it, kept for the window and attempt it was typed in. Taking it is atomic, so
 * whichever of the typing and the asking comes last hands it over, and only once.
 */
private class KeptCode {
    private val kept = MutableStateFlow<KeptProof?>(null)

    fun keep(
        window: Int,
        attempt: Int,
        code: String,
    ) {
        kept.value = KeptProof(window, attempt, code)
    }

    fun takeFor(
        window: Int,
        attempt: Int,
    ): String? =
        kept
            .getAndUpdate { if (it?.isFor(window, attempt) == true) null else it }
            ?.takeIf { it.isFor(window, attempt) }
            ?.code

    fun clear() {
        kept.value = null
    }
}

private class KeptProof(
    val window: Int,
    val attempt: Int,
    val code: String,
) {
    fun isFor(
        window: Int,
        attempt: Int,
    ) = this.window == window && this.attempt == attempt
}

/** Notices that stay when the watch asks again: what a mode shows, and the warning about a watch that isn't the person's. Every other failure notice goes, as it tells the person what they have just done. */
private val STANDING_NOTICES = setOf(LinkNotice.WATCH_SHOWS_CODE, LinkNotice.WATCH_SHOWS_QR, LinkNotice.NOT_GENUINE)

private val FINAL_STAGES = setOf(LinkStage.LINKED, LinkStage.TOO_MANY_ATTEMPTS)

internal sealed interface LinkedWatchesState {
    data object Loading : LinkedWatchesState

    data class Loaded(
        val watches: List<WatchListing>,
    ) : LinkedWatchesState

    data object Failed : LinkedWatchesState
}

/** The linked watches as Settings lists them, read again after every change. */
internal class LinkedWatches(
    private val linking: WatchLinking,
) {
    var state by mutableStateOf<LinkedWatchesState>(LinkedWatchesState.Loading)
        private set

    var unlinkFailed by mutableStateOf(false)
        private set

    suspend fun load() {
        state = linking.watches()?.let { LinkedWatchesState.Loaded(it) } ?: LinkedWatchesState.Failed
    }

    /**
     * Reads the list again while a watch has yet to connect or to hear it was unlinked, so the rows catch up on their
     * own, for [WATCH_LIST_REFRESH_WINDOW_MILLIS] at most. A read that fails keeps the list shown and is tried again.
     */
    suspend fun refreshWhileWaiting() {
        withTimeoutOrNull(WATCH_LIST_REFRESH_WINDOW_MILLIS) {
            while (true) {
                delay(WATCH_LIST_REFRESH_MILLIS)
                val shown = state
                if (shown is LinkedWatchesState.Loaded && shown.watches.none { it.unlinking || it.lastConnectedAtEpochMs == null }) continue
                linking.watches()?.let { state = LinkedWatchesState.Loaded(it) }
            }
        }
    }

    suspend fun unlink(id: String) {
        unlinkFailed = !linking.unlink(id)
        load()
    }

    suspend fun forget(id: String) {
        unlinkFailed = !linking.forget(id)
        load()
    }
}

/** What the screen does with the person's input and taps while linking. */
internal class WatchLinkActions(
    val scanned: (String) -> Unit,
    val typed: (String) -> Boolean,
    val useMode: (WatchProofKind) -> Unit,
    val startAgain: () -> Unit,
    val done: () -> Unit,
)

/** What linking needs before it can start, in the order it's checked. */
internal enum class WatchLinkGate {
    PERMISSION,
    BLUETOOTH_OFF,
    NO_BLUETOOTH,
    READY,
}

internal fun watchLinkGate(
    access: NearbyDevicesStatus,
    bluetooth: BluetoothState?,
): WatchLinkGate? =
    when {
        access != NearbyDevicesStatus.ALLOWED -> WatchLinkGate.PERMISSION
        bluetooth == null -> null
        bluetooth == BluetoothState.MISSING -> WatchLinkGate.NO_BLUETOOTH
        bluetooth == BluetoothState.OFF -> WatchLinkGate.BLUETOOTH_OFF
        else -> WatchLinkGate.READY
    }
