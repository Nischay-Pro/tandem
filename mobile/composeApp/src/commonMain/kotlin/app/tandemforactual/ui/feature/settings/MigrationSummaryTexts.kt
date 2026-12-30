package app.tandemforactual.ui.feature.settings

import app.tandemforactual.api.client.MigrationCommitResult
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.migration_new_budget_name
import app.tandemforactual.ui.generated.resources.migration_result_kept_budgets
import app.tandemforactual.ui.generated.resources.migration_result_summary
import app.tandemforactual.ui.generated.resources.migration_result_summary_with_budgets
import app.tandemforactual.ui.generated.resources.migration_source_name_ynab
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

internal suspend fun importedBudgetName(source: MigrationSource): String =
    getString(Res.string.migration_new_budget_name, getString(sourceNameRes(source)))

/** What the import wrote, then any budget amounts it left as they were. */
internal suspend fun formatMigrationSummary(res: MigrationCommitResult): String {
    val written = writtenSummary(res)
    val kept = res.monthlyAllocationsKept
    return if (kept == 0) written else "$written ${getPluralString(Res.plurals.migration_result_kept_budgets, kept, kept)}"
}

private suspend fun writtenSummary(res: MigrationCommitResult): String =
    if (res.monthlyAllocationsImported > 0) {
        getString(
            Res.string.migration_result_summary_with_budgets,
            res.transactionsImported,
            res.accountsCreated,
            res.categoriesCreated,
            res.monthlyAllocationsImported,
            res.skippedCount,
        )
    } else {
        getString(
            Res.string.migration_result_summary,
            res.transactionsImported,
            res.accountsCreated,
            res.categoriesCreated,
            res.skippedCount,
        )
    }

/** The app's name as sentences use it, without the kind of export the chooser adds. */
internal fun sourceNameRes(source: MigrationSource) =
    if (source == MigrationSource.YNAB || source == MigrationSource.YNAB4) {
        Res.string.migration_source_name_ynab
    } else {
        sourceLabelRes(source)
    }
