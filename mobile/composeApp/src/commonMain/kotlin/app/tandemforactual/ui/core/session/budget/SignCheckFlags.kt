package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.actual.SignCheckFinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** What the sign check knows about the open budget's accounts; see [SignCheckFlags]. */
internal data class SignCheckState(
    val budgetId: String = "",
    val findings: Map<String, SignCheckFinding> = emptyMap(),
    val reported: List<String> = emptyList(),
    val seen: Map<String, String> = emptyMap(),
    val checked: Boolean = false,
) {
    fun flagged(budgetId: String): Set<String> = if (budgetId == this.budgetId) findings.keys else emptySet()

    fun reported(budgetId: String): List<String> = if (budgetId == this.budgetId) reported.filter { it in findings } else emptyList()
}

/**
 * Accounts of the open budget whose recent imports look reversed, for the Accounts list's marker, and the ones whose
 * reversed imports arrived since the last check, for the line under a sync or import. The first check of a budget only
 * sets what's already known, and imports already reported, dismissed or flipped aren't reported again.
 */
internal class SignCheckFlags {
    private val live = MutableStateFlow(SignCheckState())

    /** The latest state, for screens to collect. */
    val state: StateFlow<SignCheckState> = live

    fun update(
        budgetId: String,
        latest: List<SignCheckFinding>,
    ) {
        live.update { current ->
            val flags = current.selected(budgetId)
            val arrived = latest.filter { finding -> flags.seen[finding.accountId]?.let { finding.newestDate > it } ?: true }
            val still = flags.reported.filter { id -> latest.any { it.accountId == id } }
            flags.copy(
                reported = if (flags.checked) (still + arrived.map { it.accountId }).distinct() else still,
                seen = flags.seen + latest.associate { it.accountId to it.newestDate },
                checked = true,
                findings = latest.associateBy { it.accountId },
            )
        }
    }

    /** What the account's own screen found: a finding is remembered as seen, and none clears its marker and line. */
    fun put(
        budgetId: String,
        accountId: String,
        finding: SignCheckFinding?,
    ) {
        live.update { flags ->
            if (budgetId != flags.budgetId) return@update flags
            if (finding == null) return@update flags.copy(findings = flags.findings - accountId, reported = flags.reported - accountId)
            flags.copy(
                seen = flags.seen + (accountId to maxOf(finding.newestDate, flags.seen[accountId].orEmpty())),
                findings = flags.findings + (accountId to finding),
            )
        }
    }

    fun dismissReport(budgetId: String) {
        live.update { flags -> if (budgetId == flags.budgetId) flags.copy(reported = emptyList()) else flags }
    }
}

private fun SignCheckState.selected(budgetId: String): SignCheckState = if (budgetId == this.budgetId) this else SignCheckState(budgetId)
