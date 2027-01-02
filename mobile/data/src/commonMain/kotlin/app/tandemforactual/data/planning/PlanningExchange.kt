package app.tandemforactual.data.planning

import kotlinx.coroutines.CancellationException

private const val MAX_PAGES = 10_000
private const val MAX_BATCH = 200
private const val MAX_BATCH_BYTES = 120_000

internal class PlanningExchange(
    private val dao: PlanningRecordDao,
    private val budgetId: String,
    private val transport: PlanningTransport,
    private val log: PlanningLog,
) {
    /** Why a message sent on its own didn't go, so one still waiting is never reported as synced. */
    var refused: Exception? = null

    /**
     * Sends pending messages in batches. A batch the service refuses goes one message at a time, so one it won't take
     * stays queued for next time without holding back the rest.
     */
    suspend fun upload(cipher: PlanningCipher): Int {
        var uploaded = 0
        for (batch in batches(dao.pendingMessages(budgetId))) {
            uploaded +=
                if (send(batch)) {
                    batch.size
                } else {
                    batch.takeIf { it.size > 1 }.orEmpty().count { send(listOf(it)) }
                }
        }
        return uploaded
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun send(batch: List<PlanningMessageEntity>): Boolean {
        try {
            transport.send(batch.map { it.sealed() })
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (batch.size == 1) refused = error
            return false
        }
        batch.forEach { dao.markSent(budgetId, it.cell, it.timestamp) }
        return true
    }

    /** Reads the feed from this device's cursor to its end; returns how many records changed, and the service's hash. */
    suspend fun download(cipher: PlanningCipher): Pair<Int, Int> {
        var after = log.cursor()
        var downloaded = 0
        var pages = 0
        while (true) {
            val page = transport.messages(after)
            check(!page.hasMore || page.cursor > after) { "Planning message page made no cursor progress" }
            check(++pages <= MAX_PAGES) { "Planning message feed has too many pages" }
            if (page.messages.isNotEmpty() || !page.hasMore) downloaded += log.receive(cipher, page.messages, page.cursor)
            if (!page.hasMore) return downloaded to page.hash
            after = page.cursor
        }
    }

    private fun batches(messages: List<PlanningMessageEntity>): List<List<PlanningMessageEntity>> {
        val batches = mutableListOf<MutableList<PlanningMessageEntity>>()
        var bytes = 0
        for (message in messages) {
            val size = message.ciphertext.size + message.iv.size
            if (batches.isEmpty() || batches.last().size == MAX_BATCH || bytes + size > MAX_BATCH_BYTES) {
                batches += mutableListOf<PlanningMessageEntity>()
                bytes = 0
            }
            batches.last() += message
            bytes += size
        }
        return batches
    }
}
