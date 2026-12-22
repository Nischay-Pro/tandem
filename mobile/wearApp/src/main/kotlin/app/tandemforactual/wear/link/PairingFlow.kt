package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.wear.PAIRING_RETRY_MS
import java.io.IOException
import kotlinx.coroutines.delay

/** Why a pairing that had started didn't link. */
enum class PairingProblem {
    WRONG_CODE,
    TIMED_OUT,
    DECLINED,
    UPDATE_PHONE,
    UPDATE_WATCH,
    LOST,
    BLUETOOTH_OFF,
    NO_PHONE,
}

/** The watch can't try any phone: Bluetooth is off, or no phone is paired with it in the watch's Bluetooth settings. */
class NoPhoneException(
    val problem: PairingProblem,
) : IOException(problem.name)

/** Where linking stands on the watch's screen. */
sealed interface PairingStep {
    /** Waiting for the phone to be in reach with linking open. */
    data object Looking : PairingStep

    /** The QR code's text or the code, for the person to give the phone. */
    data class Showing(
        val text: String,
    ) : PairingStep

    data object Linked : PairingStep

    data class Failed(
        val problem: PairingProblem,
    ) : PairingStep
}

/**
 * Runs [pair] until it links or fails for good, reporting each [PairingStep] to [step]. Until something is shown, a
 * phone that's out of reach or isn't linking yet is tried again every [PAIRING_RETRY_MS], so the person can open linking
 * on the phone while the watch waits. With Bluetooth off or no phone paired, it stops and says so.
 */
internal suspend fun pairUntilDone(
    pair: suspend (show: (String) -> Unit) -> Unit,
    step: (PairingStep) -> Unit,
) {
    while (true) {
        var shown = false
        step(PairingStep.Looking)
        val problem =
            try {
                pair { text ->
                    shown = true
                    step(PairingStep.Showing(text))
                }
                step(PairingStep.Linked)
                return
            } catch (error: NoPhoneException) {
                error.problem
            } catch (error: IOException) {
                pairingProblem((error as? LinkException)?.failure ?: LinkFailure.CLOSED, shown)
            }
        if (problem != null) {
            step(PairingStep.Failed(problem))
            return
        }
        delay(PAIRING_RETRY_MS)
    }
}

/** What to tell the person about [failure], or null when the watch should keep looking for the phone. */
internal fun pairingProblem(
    failure: LinkFailure,
    shown: Boolean,
): PairingProblem? =
    when (failure) {
        LinkFailure.UPDATE_PHONE -> PairingProblem.UPDATE_PHONE
        LinkFailure.UPDATE_WATCH -> PairingProblem.UPDATE_WATCH
        LinkFailure.AUTHENTICATION -> PairingProblem.WRONG_CODE
        LinkFailure.REJECTED -> PairingProblem.DECLINED
        LinkFailure.TIMEOUT -> PairingProblem.TIMED_OUT.takeIf { shown }
        LinkFailure.CLOSED, LinkFailure.BUSY -> PairingProblem.LOST.takeIf { shown }
        else -> PairingProblem.LOST
    }
