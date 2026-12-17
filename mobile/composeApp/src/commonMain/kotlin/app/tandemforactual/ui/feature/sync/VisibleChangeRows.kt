package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.ui.core.SCHEDULES_NEXT_DATE_TABLE

/**
 * The rows people recognise. A schedule's next date is shown only when it changed on its own, as a skip does; with an
 * edit or a post it is part of that change.
 */
internal fun visibleRows(rows: List<RowChange>): List<RowChange> {
    val shown = rows.filter { it.dataset !in INTERNAL_DATASETS }
    return shown.ifEmpty { rows.filter { it.dataset == SCHEDULES_NEXT_DATE_TABLE } }
}

private val INTERNAL_DATASETS =
    setOf(
        "payee_mapping",
        "category_mapping",
        "preferences",
        "messages_clock",
        SCHEDULES_NEXT_DATE_TABLE,
        "schedules_json_paths",
        "zero_budget_months",
    )
