package app.tandemforactual.ui.feature.settings

import app.tandemforactual.data.migration.MigrationDateOrder

internal data class MigrationReviewOptions(
    val runRules: Boolean = false,
    val markUnreviewed: Boolean = false,
    val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
)
