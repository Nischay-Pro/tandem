package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phones to try, in order: the one reached [last], then [others] starting at [turn], so that across attempts each
 * bonded phone gets its chance within the link's time to connect.
 */
internal fun <T : Any> attemptOrder(
    last: T?,
    others: List<T>,
    turn: Int,
): List<T> {
    val start = if (others.isEmpty()) 0 else Math.floorMod(turn, others.size)
    return listOfNotNull(last) + others.drop(start) + others.take(start)
}

/**
 * The connection to the first of [phones] that [connect] reaches. With more than one phone each gets at most [limitMs],
 * so a phone that is away can't use up the time for the others.
 */
internal suspend fun <T> firstReached(
    phones: List<T>,
    limitMs: Long,
    connect: suspend (T) -> LinkConnection,
): LinkConnection {
    if (phones.size == 1) return connect(phones.single())
    var failure: LinkException? = null
    for (phone in phones) {
        var opened: LinkConnection? = null
        try {
            val connection = withTimeoutOrNull(limitMs) { connect(phone).also { opened = it } }
            if (connection != null) return connection
            opened?.close()
        } catch (cancelled: CancellationException) {
            opened?.close()
            throw cancelled
        } catch (error: LinkException) {
            failure = error
        }
    }
    closed(failure)
}
