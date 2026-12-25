package app.tandemforactual.wear.data

import android.content.res.Resources
import app.tandemforactual.wear.CODE_GROUP
import app.tandemforactual.wear.OUT_OF_REACH_MS
import app.tandemforactual.wear.R
import app.tandemforactual.wear.link.PairingProblem
import java.time.ZoneId
import java.util.Locale

/** The words the watch shows about its link to the phone. */
object LinkText {
    /** What an unlink cleared from the queue, never claiming an entry that may have reached the phone wasn't added. */
    fun lost(
        res: Resources,
        lost: LostEntries,
    ): String = res.getQuantityString(if (lost.maybeSent) R.plurals.watch_lost_maybe else R.plurals.watch_lost, lost.count, lost.count)

    /** "Phone out of reach · updated 10:42" once the phone last answered over [OUT_OF_REACH_MS] ago, or null. */
    fun outOfReach(
        res: Resources,
        lastContactAt: Long?,
        nowEpochMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String? {
        val at = lastContactAt?.takeIf { nowEpochMs - it > OUT_OF_REACH_MS } ?: return null
        return res.getString(R.string.watch_out_of_reach, shortTime(at, zone, locale))
    }

    /** What went wrong while linking, with what to do next. */
    fun problem(
        res: Resources,
        problem: PairingProblem,
    ): String =
        res.getString(
            when (problem) {
                PairingProblem.WRONG_CODE -> R.string.watch_link_wrong_code
                PairingProblem.TIMED_OUT -> R.string.watch_link_timed_out
                PairingProblem.DECLINED -> R.string.watch_link_declined
                PairingProblem.UPDATE_PHONE -> R.string.watch_link_update_phone
                PairingProblem.UPDATE_WATCH -> R.string.watch_link_update_watch
                PairingProblem.LOST -> R.string.watch_link_lost
                PairingProblem.BLUETOOTH_OFF -> R.string.watch_link_bluetooth_off
                PairingProblem.NO_PHONE -> R.string.watch_link_no_phone
            },
        )

    /** The code split in two groups, such as "7K2M Q9TD", which is easier to read and type. */
    fun groupedCode(code: String): String = code.chunked(CODE_GROUP).joinToString(" ")
}
