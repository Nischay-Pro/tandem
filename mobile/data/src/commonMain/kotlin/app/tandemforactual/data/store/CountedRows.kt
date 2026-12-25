package app.tandemforactual.data.store

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.counting.CountedTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject

/**
 * Every transaction of [budgetId] as counting reads it, read one row at a time; [payees] say which are transfers. Null when
 * [isCurrent] turns false, checked before and between rows, even if the database closed meanwhile: that is an expected end.
 */
suspend fun LocalBudgetRepository.findCountedTransactions(
    budgetId: String,
    payees: List<JsonObject>,
    isCurrent: () -> Boolean = { true },
): List<CountedTransaction>? {
    if (!isCurrent()) return null
    return try {
        readCountedTransactions(budgetId, payees, null, isCurrent)
    } catch (expectedEnd: RepositoryReplaced) {
        null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: SQLiteException) {
        endedOrFailed(error, isCurrent)
    } catch (error: IllegalStateException) {
        endedOrFailed(error, isCurrent)
    }
}

private fun endedOrFailed(
    error: Exception,
    isCurrent: () -> Boolean,
): List<CountedTransaction>? {
    if (isCurrent()) throw error
    return null
}
