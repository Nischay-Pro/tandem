package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.SignCheckFinding

/**
 * Accounts of the open budget whose recent imports look reversed, for the Accounts list's marker, and the ones whose
 * reversed imports arrived since the last check, for the line under a sync or import. The first check of a budget only
 * sets what's already known, and imports already reported, dismissed or flipped aren't reported again.
 */
internal class SignCheckFlags {
    private var budgetId by mutableStateOf("")
    private var findings by mutableStateOf<Map<String, SignCheckFinding>>(emptyMap())
    private var reported by mutableStateOf<List<String>>(emptyList())
    private var seen = emptyMap<String, String>()
    private var checked = false

    fun flagged(budgetId: String): Set<String> = if (budgetId == this.budgetId) findings.keys else emptySet()

    fun reported(budgetId: String): List<String> = if (budgetId == this.budgetId) reported.filter { it in findings } else emptyList()

    fun update(
        budgetId: String,
        latest: List<SignCheckFinding>,
    ) {
        select(budgetId)
        val arrived = latest.filter { finding -> seen[finding.accountId]?.let { finding.newestDate > it } ?: true }
        val still = reported.filter { id -> latest.any { it.accountId == id } }
        reported = if (checked) (still + arrived.map { it.accountId }).distinct() else still
        seen = seen + latest.associate { it.accountId to it.newestDate }
        checked = true
        findings = latest.associateBy { it.accountId }
    }

    /** What the account's own screen found: a finding is remembered as seen, and none clears its marker and line. */
    fun put(
        budgetId: String,
        accountId: String,
        finding: SignCheckFinding?,
    ) {
        if (budgetId != this.budgetId) return
        if (finding == null) {
            findings = findings - accountId
            reported = reported - accountId
        } else {
            seen = seen + (accountId to maxOf(finding.newestDate, seen[accountId].orEmpty()))
            findings = findings + (accountId to finding)
        }
    }

    fun dismissReport(budgetId: String) {
        if (budgetId == this.budgetId) reported = emptyList()
    }

    private fun select(budgetId: String) {
        if (budgetId == this.budgetId) return
        this.budgetId = budgetId
        findings = emptyMap()
        reported = emptyList()
        seen = emptyMap()
        checked = false
    }
}
