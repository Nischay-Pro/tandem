package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.accountClass
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.ResolvedAccountKind
import app.tandemforactual.data.planning.linkedAccountKinds
import app.tandemforactual.data.planning.resolveAccountKind
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.session.planning.PlanningController
import kotlinx.serialization.json.JsonObject

/** The budget's "What counts in totals" choices, and the kinds that decide where each account sits in net worth. */
internal data class CountingSetup(
    val options: CountingOptions,
    val chosenKinds: Map<String, AccountKind>,
    val linkedKinds: Map<String, AccountKind>,
) {
    /** Each account's class from its kind, worked out as the account list shows it. */
    fun accountClasses(accounts: List<BudgetRecordEntity>): Map<String, AccountClass> =
        accounts.associate { record ->
            val kind = accountKindOf(record.recordId, record.recordBody(), record.recordName().orEmpty(), chosenKinds, linkedKinds)
            record.recordId to kind.kind.accountClass
        }
}

/** Actual's own counting, for a budget with no choices or account kinds known. */
internal val ACTUAL_COUNTING = CountingSetup(CountingOptions(), emptyMap(), emptyMap())

/** The account's kind: the person's choice, else what a retirement plan or coin holding linked to it says, else a guess. */
internal fun accountKindOf(
    accountId: String,
    body: JsonObject?,
    name: String,
    chosenKinds: Map<String, AccountKind>,
    linkedKinds: Map<String, AccountKind>,
): ResolvedAccountKind =
    resolveAccountKind(
        chosenKinds[accountId],
        name,
        body?.stringValue("official_name"),
        body?.stringValue(TYPE_FIELD),
        linkedKinds[accountId],
    )

/** The kinds worked out from planning: accounts linked to pension plans, not health or savings ones, and those holding only coins. */
internal fun PlanningController.kindsFromPlanning(): Map<String, AccountKind> =
    linkedAccountKinds(
        retirementProfiles.filter { RetirementPlans.byId(it.planId)?.isPension == true }.flatMap { it.accountIds },
        cryptoAccountIds,
        holdings.map { it.accountId },
    )

/** The open budget's counting setup, read from its planning data. */
internal fun PlanningController.countingSetup(): CountingSetup = CountingSetup(countingOptions, accountKinds, kindsFromPlanning())
