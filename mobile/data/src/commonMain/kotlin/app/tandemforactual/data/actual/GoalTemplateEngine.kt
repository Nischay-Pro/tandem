package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Marks a category whose templates live in `goal_def`, where Actual ignores template lines in its note. */
private const val AUTOMATIONS_SOURCE = "ui"
private const val WAITING_CATEGORY_SQL =
    "SELECT id, name, '' AS note, template_settings AS settings FROM categories WHERE id = ? AND tombstone = 0"

/** What applying templates did: how many categories it filled, or why it filled none, and targets it skipped. */
data class GoalTemplateOutcome(
    val applied: Int,
    val errors: List<String>,
    val values: List<GoalTemplateValues>,
    val warnings: List<String>,
)

/**
 * Actual's `goal-template.ts` and `template-notes.ts` as [release] runs them: reads each category's templates from its
 * note (or from Actual's automations editor), checks them, and works out every category's amount and goal for a month
 * exactly as "Apply budget templates" does on the desktop.
 */
class GoalTemplateEngine(
    private val db: ActualDatabase,
    private val today: String,
    private val release: ActualRelease,
    private val waitingNotes: Map<String, String> = emptyMap(),
) {
    private val tracking = db.first("SELECT value FROM preferences WHERE id = 'budgetType'")?.get("value") == "tracking"

    internal class Computed(
        val contexts: List<GoalTemplateContext>,
        val errors: List<String>,
        val orphans: List<String>,
        val warnings: List<String>,
    ) {
        fun outcome(): GoalTemplateOutcome =
            if (errors.isNotEmpty()) {
                GoalTemplateOutcome(0, errors, emptyList(), warnings)
            } else {
                contexts.map { it.values() }.let { GoalTemplateOutcome(it.size, emptyList(), it, warnings) }
            }
    }

    private val legacy = release.legacy
    private val checks = GoalTemplateChecks(db, legacy)

    private class NoteTemplates(
        val id: String,
        val name: String,
        val templates: List<GoalTemplate>,
    )

    /**
     * `getCategoriesWithTemplates`: categories whose note has template lines, in the order Actual's query returns them. A
     * note still waiting to sync, [waitingNotes], stands in for the one Actual has.
     */
    private fun noteTemplates(): List<NoteTemplates> {
        val saved =
            db
                .query(
                    "SELECT c.id AS id, c.name AS name, n.note AS note, c.template_settings AS settings FROM notes n " +
                        "JOIN categories c ON n.id = c.id WHERE c.id = n.id AND c.tombstone = 0 " +
                        "AND (lower(note) LIKE '%#template%' OR lower(note) LIKE '%#goal%')",
                )
        val added =
            waitingNotes.keys
                .filter { id -> saved.none { it["id"] == id } }
                .flatMap { id -> db.query(WAITING_CATEGORY_SQL, id) }
        return (saved + added)
            .filter { source(it["settings"]) != AUTOMATIONS_SOURCE }
            .map {
                val id = it["id"] as String
                NoteTemplates(id, it["name"] as String, goalTemplatesFromNote(waitingNotes[id] ?: it["note"] as String, release))
            }.filter { it.templates.isNotEmpty() }
    }

    private fun source(settings: Any?): String? =
        (settings as? String)
            ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            ?.let { (it["source"] as? JsonPrimitive)?.contentOrNull }

    /** Each category's templates: from its note, or from `goal_def` when Actual's automations editor manages it. */
    fun templates(): Map<String, List<GoalTemplate>> {
        val fromEditor =
            db
                .query("SELECT * FROM categories WHERE tombstone = 0")
                .filter { source(it["template_settings"]) == AUTOMATIONS_SOURCE }
                .mapNotNull { row -> GoalTemplate.fromGoalDef(row["goal_def"] as String?)?.let { row["id"] as String to it } }
        return noteTemplates().associate { it.id to it.templates } + fromEditor
    }

    /** `checkTemplateNotes`: lines that don't parse and schedules that don't exist, as Actual words them. */
    fun check(): List<String> {
        val schedules = checks.activeSchedules().mapNotNull { it["name"] as String? }.toSet()
        return noteTemplates().flatMap { category ->
            category.templates.mapNotNull { template ->
                when {
                    template.type == "error" && "adjustment" in template.error -> {
                        "${category.name}: ${template.line}\nError: ${template.error}"
                    }

                    template.type == "error" -> {
                        "${category.name}: ${template.line}"
                    }

                    template.type == "schedule" && template.name != null && template.name !in schedules -> {
                        "${category.name}: Schedule \"${template.name}\" does not exist"
                    }

                    else -> {
                        null
                    }
                }
            }
        }
    }

    private fun category(row: Row) = GoalCategory(row["id"] as String, row["name"] as String, truthy(row["is_income"]))

    /** `getCategories`: visible categories in visible groups, in budget order; income only for a tracking budget. */
    private fun visibleCategories(): List<GoalCategory> {
        val byGroup = db.query("SELECT * FROM categories WHERE tombstone = 0 ORDER BY sort_order, id").groupBy { it["cat_group"] }
        return db
            .query("SELECT id FROM category_groups WHERE tombstone = 0 AND hidden = 0 ORDER BY is_income, sort_order, id")
            .flatMap { byGroup[it["id"]].orEmpty() }
            .filter { !truthy(it["hidden"]) && (tracking || !truthy(it["is_income"])) }
            .map(::category)
    }

    /** The categories asked for; an envelope budget's income categories are left out as they are everywhere. */
    private fun chosenCategories(ids: Collection<String>): List<GoalCategory> =
        db
            .query("SELECT * FROM categories WHERE tombstone = 0 ORDER BY sort_order, id")
            .filter { (it["id"] as String) in ids && (legacy?.chosenIncomeCategories == true || tracking || !truthy(it["is_income"])) }
            .map(::category)

    /** What applying templates to [month] would budget, without changing anything; [skipped] categories are left alone. */
    fun preview(
        month: String,
        force: Boolean,
        categoryIds: Collection<String>? = null,
        skipped: Set<String> = emptySet(),
    ): GoalTemplateOutcome = compute(month, force, categoryIds, skipped).outcome()

    /** The category's templates, what they ask for in [month], and the goal Actual shows for it. */
    fun status(
        month: String,
        categoryId: String,
    ): GoalTemplateStatus {
        val templates = templates()[categoryId].orEmpty()
        val table = if (tracking) "reflect_budgets" else "zero_budgets"
        val row = db.first("SELECT goal, long_goal FROM $table WHERE month = ? AND category = ?", ActualMonths.dbMonth(month), categoryId)
        val preview = if (templates.isEmpty()) null else preview(month, true, listOf(categoryId))
        val values = preview?.values?.firstOrNull()
        val stored = (row?.get("goal") as Number?)?.toLong()
        val settings = db.first("SELECT template_settings FROM categories WHERE id = ?", categoryId)?.get("template_settings")
        return GoalTemplateStatus(
            templates.map { namedTemplate(db, it) },
            values?.budgeted,
            stored ?: values?.goal,
            if (stored != null) truthy(row["long_goal"]) else values?.longGoal == true,
            preview?.errors.orEmpty(),
            source(settings) == AUTOMATIONS_SOURCE,
        )
    }

    /**
     * `computeTemplates`: every category's amount for [month]; [force] also refills categories that already have one.
     * [skipped] categories, such as targets snoozed for the month, keep their amount and goal.
     */
    internal fun compute(
        month: String,
        force: Boolean,
        categoryIds: Collection<String>?,
        skipped: Set<String>,
    ): Computed {
        val budget =
            GoalTemplateBudget(db, month, today, release, tracking, ActualBudgetReader(db) { release }.budgetCells(today, tracking))
        val templates = templates()
        val collected = Collected(budget.value(month, if (tracking) "total-saved" else "to-budget"))
        val categories = (categoryIds?.let(::chosenCategories) ?: visibleCategories()).filterNot { it.id in skipped }
        for (category in categories) {
            val list = templates[category.id]
            val budgeted = budget.value(month, "budget-${category.id}")
            if (list == null) {
                collected.orphans += category.id
            } else if (budgeted == 0L || force) {
                collected.add(category, budgeted) {
                    checks.context(budget, category, list, budgeted, fromLastMonth(budget, category), collected.warnings)
                }
            }
        }
        if (collected.errors.isEmpty()) runPriorities(collected.contexts, collected.available)
        return Computed(collected.contexts, collected.errors, collected.orphans, collected.warnings)
    }

    private fun fromLastMonth(
        budget: GoalTemplateBudget,
        category: GoalCategory,
    ): Long {
        val last = ActualMonths.add(budget.month, -1)
        val leftover = budget.value(last, "leftover-${category.id}")
        val carryover = budget.flag(last, "carryover-${category.id}")
        val carried = !category.isIncome && (carryover || (leftover >= 0 && !tracking))
        return if (carried) leftover else 0
    }
}

/** [template] naming the schedule or income category it points to by id, as Actual's automations editor saves them. */
private fun namedTemplate(
    db: ActualDatabase,
    template: GoalTemplate,
): GoalTemplate {
    val schedule = db.first("SELECT name FROM schedules WHERE id = ?", template.scheduleId)?.get("name") as String?
    val category = db.first("SELECT name FROM categories WHERE id = ?", template.category)?.get("name") as String?
    return template.copy(name = schedule ?: template.name, category = category ?: template.category)
}

private class Collected(
    var available: Long,
) {
    val contexts = mutableListOf<GoalTemplateContext>()
    val errors = mutableListOf<String>()
    val orphans = mutableListOf<String>()
    val warnings = mutableListOf<String>()

    fun add(
        category: GoalCategory,
        budgeted: Long,
        build: () -> GoalTemplateContext?,
    ) {
        val context =
            try {
                build()
            } catch (error: GoalTemplateException) {
                errors += "${category.name}: ${error.message}"
                return
            }
        if (context == null) {
            orphans += category.id
        } else {
            if (!context.isGoalOnly) available += budgeted
            available += context.limitExcess
            contexts += context
        }
    }
}
