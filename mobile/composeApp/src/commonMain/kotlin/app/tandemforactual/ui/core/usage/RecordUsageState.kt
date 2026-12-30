package app.tandemforactual.ui.core.usage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.data.store.accountUsage
import app.tandemforactual.data.store.categoryGroupUsage
import app.tandemforactual.data.store.categoryUsage
import app.tandemforactual.data.store.payeeUsage
import app.tandemforactual.data.store.ruleUsage
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_dot_pair
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal enum class UsageSubject {
    PAYEE,
    CATEGORY,
    CATEGORY_GROUP,
    ACCOUNT,
    RULE,
}

internal sealed interface UsageState {
    data object Checking : UsageState

    data class Ready(
        val usage: RecordUsage,
    ) : UsageState

    data object Unavailable : UsageState
}

internal val UsageState.isChecking: Boolean get() = this == UsageState.Checking

/** Counts what [recordId] is tied to in the local copy of the budget, starting over when the record changes. */
@Composable
internal fun rememberRecordUsage(
    mobileSession: TandemMobileSession,
    budgetId: String,
    subject: UsageSubject,
    recordId: String,
): UsageState {
    val usage by produceState<UsageState>(UsageState.Checking, budgetId, subject, recordId) {
        value = UsageState.Checking
        value = loadRecordUsage(mobileSession.repository, budgetId, subject, recordId)
    }
    return usage
}

internal suspend fun loadRecordUsage(
    repository: LocalBudgetRepository?,
    budgetId: String,
    subject: UsageSubject,
    recordId: String,
): UsageState {
    if (repository == null || budgetId.isBlank() || recordId.isBlank()) return UsageState.Unavailable
    return try {
        UsageState.Ready(
            when (subject) {
                UsageSubject.PAYEE -> repository.payeeUsage(budgetId, recordId)
                UsageSubject.CATEGORY -> repository.categoryUsage(budgetId, recordId)
                UsageSubject.CATEGORY_GROUP -> repository.categoryGroupUsage(budgetId, recordId)
                UsageSubject.ACCOUNT -> repository.accountUsage(budgetId, recordId)
                UsageSubject.RULE -> repository.ruleUsage(budgetId, recordId)
            },
        )
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        UsageState.Unavailable
    }
}

/** How many transactions [recordId] has, for a question that can't name it; null until counted. */
@Composable
internal fun transactionCountText(
    mobileSession: TandemMobileSession,
    budgetId: String,
    subject: UsageSubject,
    recordId: String,
): String? {
    val usage = rememberRecordUsage(mobileSession, budgetId, subject, recordId) as? UsageState.Ready ?: return null
    val count = usage.usage.transactions
    return pluralStringResource(Res.plurals.session_bulk_transaction_count, count.toInt(), formatInteger(count))
}

/** [name], or while names are hidden its dots with how many transactions it has, to say which one is meant. */
@Composable
internal fun countedName(
    name: String,
    mobileSession: TandemMobileSession,
    budgetId: String,
    subject: UsageSubject,
    recordId: String,
): String {
    if (!LocalMaskNames.current) return name
    val count = transactionCountText(mobileSession, budgetId, subject, recordId) ?: return MASKED_NAME
    return stringResource(Res.string.session_dot_pair, MASKED_NAME, count)
}
