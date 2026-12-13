package app.tandemforactual.ui.core.session.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetDataHealth
import app.tandemforactual.api.client.budgetRuleDiagnostics
import app.tandemforactual.api.client.previewBudgetRule
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.ui.core.session.expectedResult
import kotlinx.serialization.json.JsonObject

/** The budget checkup and rule checks, with the last results kept to show at once. */
internal interface BudgetCheckup {
    /** The last budget checkup, kept so returning to the screen shows it at once while it checks again. */
    val dataHealthCache: Pair<String, List<HealthIssue>>?

    /** The last rule checks, kept alongside [dataHealthCache]. */
    val ruleFindingsCache: Pair<String, List<RuleFinding>>?

    /** Takes fixed rule findings out of the cache right away, before the checks run again. */
    fun dropRuleFindings(keys: Set<String>)

    /** Takes fixed findings out of the cached checkup right away, before it runs again. */
    fun dropHealthRows(
        kind: HealthIssueKind,
        ids: Set<String>,
    )

    suspend fun previewRule(
        budgetId: String,
        rule: JsonObject,
        encryptionPassword: String?,
    ): List<HealthRow>?

    suspend fun loadDataHealth(
        budgetId: String,
        encryptionPassword: String?,
    ): List<HealthIssue>?

    suspend fun loadRuleFindings(
        budgetId: String,
        encryptionPassword: String?,
    ): List<RuleFinding>?
}

internal class ApiBudgetCheckup(
    private val apiClient: TandemApiClient,
) : BudgetCheckup {
    override var dataHealthCache by mutableStateOf<Pair<String, List<HealthIssue>>?>(null)
        private set

    override var ruleFindingsCache by mutableStateOf<Pair<String, List<RuleFinding>>?>(null)
        private set

    override fun dropRuleFindings(keys: Set<String>) {
        ruleFindingsCache = ruleFindingsCache?.let { (budget, list) -> budget to list.filterNot { it.key in keys } }
    }

    override fun dropHealthRows(
        kind: HealthIssueKind,
        ids: Set<String>,
    ) {
        dataHealthCache =
            dataHealthCache?.let { (budget, list) ->
                budget to list.map { if (it.kind == kind) HealthIssue(kind, it.rows.filterNot { row -> row.id in ids }) else it }
            }
    }

    override suspend fun previewRule(
        budgetId: String,
        rule: JsonObject,
        encryptionPassword: String?,
    ): List<HealthRow>? = expectedResult { apiClient.previewBudgetRule(budgetId, rule, encryptionPassword) }.getOrNull()

    override suspend fun loadDataHealth(
        budgetId: String,
        encryptionPassword: String?,
    ): List<HealthIssue>? =
        expectedResult { apiClient.budgetDataHealth(budgetId, encryptionPassword).also { dataHealthCache = budgetId to it } }.getOrNull()

    override suspend fun loadRuleFindings(
        budgetId: String,
        encryptionPassword: String?,
    ): List<RuleFinding>? =
        expectedResult {
            apiClient
                .budgetRuleDiagnostics(
                    budgetId,
                    encryptionPassword,
                ).also { ruleFindingsCache = budgetId to it }
        }.getOrNull()
}
