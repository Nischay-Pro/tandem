package app.tandemforactual.data.actual

import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.formulaCardMetaJson

/** The size Actual's reports page gives a new formula card on its 12-column grid. */
private const val NEW_FORMULA_CARD_WIDTH = 4L
private const val NEW_FORMULA_CARD_HEIGHT = 2L
private const val GRID_COLUMNS = 12L

private fun ActualBudgetEdits.dashboardTables() {
    val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('dashboard', 'dashboard_pages')")
    if (tables.size < 2) fail("Open this budget in Actual once to start using dashboards")
}

private fun ActualBudgetEdits.liveCard(id: String) =
    db.first("SELECT id, meta FROM dashboard WHERE id = ? AND tombstone = 0", id) ?: fail("Choose a card on this dashboard")

private fun Map<String, Any?>.long(key: String) = (this[key] as? Long) ?: 0L

/**
 * `dashboard-add-widget` for a formula card: after the page's last card, on the same row when it fits and else on
 * a new row, as Actual places a card added from its reports page.
 */
fun ActualBudgetEdits.addFormulaCard(
    pageId: String,
    draft: FormulaCardDraft,
): String =
    writer.batch {
        dashboardTables()
        db.first("SELECT id FROM dashboard_pages WHERE id = ? AND tombstone = 0", pageId) ?: fail("Choose a dashboard in this budget")
        val last =
            db.first(
                "SELECT x, y, width, height FROM dashboard WHERE dashboard_page_id = ? AND tombstone = 0 ORDER BY y DESC, x DESC",
                pageId,
            )
        var x = 0L
        var y = 0L
        if (last != null) {
            val wraps = last.long("x") + last.long("width") + NEW_FORMULA_CARD_WIDTH > GRID_COLUMNS
            x = if (wraps) 0L else last.long("x") + last.long("width")
            y = last.long("y") + if (wraps) last.long("height") else 0L
        }
        writer.insert(
            "dashboard",
            linkedMapOf(
                "type" to FORMULA_CARD_TYPE,
                "width" to NEW_FORMULA_CARD_WIDTH,
                "height" to NEW_FORMULA_CARD_HEIGHT,
                "meta" to formulaCardMetaJson(null, draft),
                "x" to x,
                "y" to y,
                "dashboard_page_id" to pageId,
            ),
        )
    }

/** `dashboard-update-widget` with the card's meta saved as Actual's formula editor saves it; returns the meta it replaced. */
fun ActualBudgetEdits.saveFormulaCard(
    id: String,
    draft: FormulaCardDraft,
): String? =
    writer.batch {
        dashboardTables()
        val previous = liveCard(id)["meta"] as String?
        writer.update("dashboard", id, mapOf("meta" to formulaCardMetaJson(previous, draft)))
        previous
    }

/** Puts back a card's [meta] as it was, to undo a save. */
fun ActualBudgetEdits.restoreDashboardCardMeta(
    id: String,
    meta: String?,
) = writer.batch {
    dashboardTables()
    liveCard(id)
    writer.update("dashboard", id, mapOf("meta" to meta))
}

/** `dashboard-remove-widget`. */
fun ActualBudgetEdits.deleteDashboardCard(id: String) =
    writer.batch {
        dashboardTables()
        liveCard(id)
        writer.delete("dashboard", id)
    }

/** Brings back a removed card where it was, to undo a removal. */
fun ActualBudgetEdits.restoreDashboardCard(id: String) =
    writer.batch {
        dashboardTables()
        db.first("SELECT id FROM dashboard WHERE id = ? AND tombstone = 1", id) ?: fail("Choose a card on this dashboard")
        writer.update("dashboard", id, mapOf("tombstone" to 0L))
    }

private const val FORMULA_CARD_TYPE = "formula-card"
