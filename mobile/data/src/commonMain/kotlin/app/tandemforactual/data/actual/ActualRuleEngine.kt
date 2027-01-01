package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** A rule action Tandem can't run on the device yet, such as an Actual formula or template. */
class UnsupportedRuleException(
    message: String,
) : IllegalStateException(message)

/**
 * Actual's rule engine (`rules/condition.ts`, `rules/action.ts`, `rules/rule.ts`, `runRules`): ranks the budget's rules,
 * evaluates conditions against a transaction in Actual's public field names, and applies the actions, including
 * split actions. Formula and template actions are refused rather than approximated.
 */
class ActualRuleEngine(
    private val db: ActualDatabase,
    private val insertPayee: (String) -> String,
) {
    private val source = BudgetRuleSource(db)

    private class Batch(
        val rules: List<EngineRule>,
        val schedules: List<Row>,
    ) {
        var payees: HashMap<String, String>? = null
    }

    private var depth = 0
    private var batch: Batch? = null

    /** Runs [block] with the budget's rules, schedules and payee names loaded once instead of for every transaction. */
    fun <T> batch(block: () -> T): T {
        depth++
        try {
            return block()
        } finally {
            if (--depth == 0) batch = null
        }
    }

    private fun current(): Batch =
        batch ?: Batch(EngineRule.rank(source.rules()), source.schedules()).also {
            if (depth > 0) batch = it
        }

    /** The first live payee named [name], ignoring case, as Actual's `getPayeeByName` finds it. */
    fun payeeByName(name: String): String? {
        val key = name.lowercase()
        if (depth == 0) return source.payees().firstOrNull { (it["name"] as String?)?.lowercase() == key }?.get("id") as String?
        val index =
            current().let { context ->
                context.payees ?: HashMap<String, String>().also { map ->
                    source.payees().forEach { row ->
                        (row["name"] as String?)?.let { map.getOrPut(it.lowercase()) { row["id"] as String } }
                    }
                    context.payees = map
                }
            }
        return index[key]
    }

    /** Keeps [payeeByName] current after a payee is inserted inside [batch]. */
    fun payeeAdded(
        name: String,
        id: String,
    ) {
        batch?.payees?.getOrPut(name.lowercase()) { id }
    }

    /** Rule ids in the order `runRules` applies them. */
    internal fun rankedIds(): List<String> = EngineRule.rank(source.rules()).map { it.id }

    /** How many of the newest [limit] transactions were checked, and how many of them each rule's conditions match. */
    internal fun matchCounts(limit: Int): Pair<Int, Map<String, Int>> {
        val rules = source.rules()
        val transactions = source.recent(limit, splitNotes = false).map(source::prepare).toList()
        return transactions.size to rules.associate { rule -> rule.id to transactions.count { rule.matches(it) } }
    }

    /** `Rule.execActions` for one rule, ignoring its conditions, as a schedule template runs its schedule's rule. */
    internal fun execRule(
        ruleId: String,
        transaction: Map<String, Any?>,
    ): Map<String, Any?>? =
        current().rules.firstOrNull { it.id == ruleId }?.let { rule ->
            applyActions(rule.actions, transaction, db.percentSplitsAddUp) { "" }
        }

    /** Ids of the newest transactions Actual's rule editor on [release] lists for a rule's conditions, newest first. */
    fun preview(
        wire: JsonObject,
        release: ActualRelease,
        limit: Int = RULE_PREVIEW_LIMIT,
    ): List<String> {
        val loaded = ActualRules.load(listOf(RuleWire.row(wire)), emptyMap()).firstOrNull() ?: return emptyList()
        val parsed = EngineRule.conditionsOnly(loaded)
        return source
            .recent(RULE_PREVIEW_WINDOW, release.splitNoteFilters)
            .filter { parsed.matches(source.prepare(it) + (EDITOR_LIST_FIELD to true)) }
            .take(limit)
            .map { it["id"] as String }
            .toList()
    }

    /** `runRules`: applies every matching rule in rank order, as Actual does when posting or importing a transaction. */
    fun run(
        transaction: Map<String, Any?>,
        newId: () -> String,
    ): Map<String, Any?> {
        val missing = listOf("payee", "category").filter { !transaction.containsKey(it) }
        var current: Map<String, Any?> = source.prepare(LinkedHashMap(transaction).apply { missing.forEach { this[it] = null } })
        var lastCategory = current["category"] as String?
        var lastAccount = current["account"] as String?
        val context = current()
        val scope = ScheduleScope(context.schedules, transaction["schedule"] as String?)
        for (rule in context.rules.filter(scope::considers)) {
            if (scope.runs(rule) { rule.matches(current) }) current = applyActions(rule.actions, current, db.percentSplitsAddUp, newId)
            current = resolvePayeeName(current)
            val category = current["category"] as String?
            if (category != lastCategory) {
                current = source.withCategoryGroup(current, category)
                lastCategory = category
            }
            val account = current["account"] as String?
            if (account != lastAccount) {
                current = source.withAccountGroup(current, account)
                lastAccount = account
            }
        }
        return finished(resolvePayeeName(current), missing)
    }

    private fun resolvePayeeName(transaction: Map<String, Any?>): Map<String, Any?> {
        if (!transaction.containsKey("payee_name") || transaction["payee"] != "new") return transaction
        val name = transaction["payee_name"] as String?
        val payee =
            if (name.isNullOrEmpty()) null else payeeByName(name) ?: insertPayee(name)
        return LinkedHashMap(transaction).apply { this["payee"] = payee }
    }

    private fun finished(
        transaction: Map<String, Any?>,
        missing: List<String>,
    ): Map<String, Any?> {
        val result = LinkedHashMap(transaction)
        result.keys.removeAll(RULE_ONLY_FIELDS)
        result.keys.removeAll { it.startsWith("_") }
        missing.forEach { if (result[it] == null) result.remove(it) }
        return result
    }
}

private val RULE_ONLY_FIELDS =
    setOf(
        "payee_name",
        "balance",
        "category_group",
        ACCOUNT_GROUP_FIELD,
        "parent_amount",
        "parent_notes",
        "parent_imported_payee",
        "parent_payee",
        "parent_account",
    )
