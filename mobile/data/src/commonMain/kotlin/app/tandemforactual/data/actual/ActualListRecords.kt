package app.tandemforactual.data.actual

fun ActualBudgetReader.hasPayee(id: String): Boolean = ActualListRecords(db).payeeRows("AND p.id = ?", id).isNotEmpty()

/** The account, payee, tag and dashboard records of a budget, as [ActualBudgetReader.read] returns them. */
internal class ActualListRecords(
    private val db: ActualDatabase,
) {
    fun accountGroups(): List<ActualRecord> =
        db.query("SELECT id, name FROM account_groups WHERE tombstone = 0 ORDER BY sort_order, id").map {
            budgetRecord("account-group", jsonObjectOf("id" to jsonString(it["id"]), "name" to jsonString(it["name"])))
        }

    fun accounts(
        today: String,
        notes: Map<String, String>,
    ): List<ActualRecord> {
        val balances =
            db
                .query(
                    "SELECT acct, sum(amount) AS balance FROM transactions WHERE isParent = 0 AND tombstone = 0 AND date <= ? GROUP BY acct",
                    ActualMonths.dateInt(today),
                ).associate { it["acct"] to it["balance"] }
        return db.query("SELECT * FROM accounts WHERE tombstone = 0 ORDER BY sort_order, name").map {
            val balance = balances[it["id"]]
            val fields =
                linkedMapOf(
                    "id" to jsonString(it["id"]),
                    "name" to jsonString(it["name"]),
                    "offbudget" to jsonBool(it["offbudget"]),
                    "closed" to jsonBool(it["closed"]),
                    "balance_current" to jsonNumber(if (truthy(balance)) balance else 0L),
                    "account_group_id" to jsonString(it["account_group_id"]),
                )
            (it["sort_order"] as? Number)?.let { order -> fields["sort_order"] = jsonNumber(order) }
            budgetRecord("account", withNote(fields, notes[ActualNoteIds.account(it["id"] as String)]))
        }
    }

    /**
     * Dashboard pages and their cards, as Actual's reports page lays them out; budgets from before dashboards have none.
     * Formula cards are read even while Actual's experimental formula mode is off, so they can be made and edited here.
     */
    fun dashboards(): List<ActualRecord> {
        val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").mapTo(HashSet()) { it["name"] }
        if ("dashboard" !in tables || "dashboard_pages" !in tables) return emptyList()
        val pages =
            db.query("SELECT id, name FROM dashboard_pages WHERE tombstone = 0 ORDER BY name, id").map {
                budgetRecord("dashboard-page", jsonObjectOf("id" to jsonString(it["id"]), "name" to jsonString(it["name"])))
            }
        val cards =
            db.query("SELECT * FROM dashboard WHERE tombstone = 0 ORDER BY y, x, id").map {
                budgetRecord(
                    "dashboard-card",
                    jsonObjectOf(
                        "id" to jsonString(it["id"]),
                        "page" to jsonString(it["dashboard_page_id"]),
                        "type" to jsonString(it["type"]),
                        "x" to jsonNumber(it["x"]),
                        "y" to jsonNumber(it["y"]),
                        "width" to jsonNumber(it["width"]),
                        "height" to jsonNumber(it["height"]),
                        "meta" to jsonString(it["meta"]),
                    ),
                )
            }
        return pages + cards
    }

    /** Tags saved on Actual's Tags page; budgets last opened before it have none. */
    fun tags(): List<ActualRecord> {
        if (!hasTagsTable(db)) return emptyList()
        return db.query("SELECT id, tag, color, description, hidden FROM tags WHERE tombstone = 0 ORDER BY tag, id").map {
            budgetRecord(
                "tag",
                jsonObjectOf(
                    "id" to jsonString(it["id"]),
                    "tag" to jsonString(it["tag"]),
                    "color" to jsonString(it["color"]),
                    "description" to jsonString(it["description"]),
                    "hidden" to jsonBool(it["hidden"]),
                ),
            )
        }
    }

    fun payees(): List<ActualRecord> =
        payeeRows("").map {
            budgetRecord(
                "payee",
                jsonObjectOf(
                    "id" to jsonString(it["id"]),
                    "name" to jsonString(it["name"]),
                    "transfer_acct" to jsonString(it["transfer_acct"]),
                ),
            )
        }

    fun payeeRows(
        filter: String,
        vararg args: Any?,
    ): List<Row> =
        db.query(
            """
            SELECT p.*, COALESCE(a.name, p.name) AS name FROM payees p
            LEFT JOIN accounts a ON (p.transfer_acct = a.id AND a.tombstone = 0)
            WHERE p.tombstone = 0 AND (p.transfer_acct IS NULL OR a.id IS NOT NULL)
            """.trimIndent() + if (filter.isEmpty()) "" else " $filter",
            *args,
        )
}
