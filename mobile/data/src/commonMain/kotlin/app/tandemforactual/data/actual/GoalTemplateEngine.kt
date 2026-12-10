package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
) {
    private val tracking = db.first("SELECT value FROM preferences WHERE id = 'budgetType'")?.get("value") == "tracking"

    internal class Computed(
        val contexts: List<GoalTemplateContext>,
        val errors: List<String>,
        val orphans: List<String>,
        val warnings: List<String>,
    )

    private val legacy = release.legacy

    private class NoteTemplates(
        val id: String,
        val name: String,
        val templates: List<GoalTemplate>,
    )

    /** `getCategoriesWithTemplates`: categories whose note has template lines, in the order Actual's query returns them. */
    private fun noteTemplates(): List<NoteTemplates> =
        db
            .query(
                "SELECT c.id AS id, c.name AS name, n.note AS note, c.template_settings AS settings FROM notes n " +
                    "JOIN categories c ON n.id = c.id WHERE c.id = n.id AND c.tombstone = 0 " +
                    "AND (lower(note) LIKE '%#template%' OR lower(note) LIKE '%#goal%')",
            ).filter { source(it["settings"]) != "ui" }
            .map { NoteTemplates(it["id"] as String, it["name"] as String, goalTemplatesFromNote(it["note"] as String, release)) }
            .filter { it.templates.isNotEmpty() }

    private fun source(settings: Any?): String? =
        (settings as? String)
            ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            ?.let { (it["source"] as? JsonPrimitive)?.contentOrNull }

    /** Each category's templates: from its note, or from `goal_def` when Actual's automations editor manages it. */
    fun templates(): Map<String, List<GoalTemplate>> {
        val fromEditor =
            db
                .query("SELECT * FROM categories WHERE tombstone = 0")
                .filter { source(it["template_settings"]) == "ui" }
                .mapNotNull { row -> GoalTemplate.fromGoalDef(row["goal_def"] as String?)?.let { row["id"] as String to it } }
        return noteTemplates().associate { it.id to it.templates } + fromEditor
    }

    /** `checkTemplateNotes`: lines that don't parse and schedules that don't exist, as Actual words them. */
    fun check(): List<String> {
        val schedules = activeSchedules().mapNotNull { it["name"] as String? }.toSet()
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

    private fun activeSchedules() = db.query("SELECT id, name FROM schedules WHERE name NOT NULL AND tombstone = 0")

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

    internal fun Computed.outcome(): GoalTemplateOutcome =
        if (errors.isNotEmpty()) {
            GoalTemplateOutcome(0, errors, emptyList(), warnings)
        } else {
            contexts.map { it.values() }.let { GoalTemplateOutcome(it.size, emptyList(), it, warnings) }
        }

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
        return GoalTemplateStatus(
            templates,
            values?.budgeted,
            stored ?: values?.goal,
            if (stored != null) truthy(row["long_goal"]) else values?.longGoal == true,
            preview?.errors.orEmpty(),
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
        var available = budget.value(month, if (tracking) "total-saved" else "to-budget")
        val contexts = mutableListOf<GoalTemplateContext>()
        val errors = mutableListOf<String>()
        val orphans = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        for (category in (categoryIds?.let(::chosenCategories) ?: visibleCategories()).filterNot { it.id in skipped }) {
            val list = templates[category.id]
            val budgeted = budget.value(month, "budget-${category.id}")
            if (list == null) {
                orphans += category.id
                continue
            }
            if (budgeted != 0L && !force) continue
            try {
                val checked = checked(budget, list)
                val expired = checked.filter { isExpired(it, month) }
                val context = GoalTemplateContext(category, budget, checked - expired.toSet(), fromLastMonth(budget, category), budgeted)
                expired.filter { isExpired(it, budget.currentMonth) }.forEach {
                    warnings += "${category.name}: Ignoring ${jsText(it.amount)} by ${it.month} because the target month has passed. " +
                        "You can remove it."
                }
                if (expired.isNotEmpty() && context.isEmpty) {
                    orphans += category.id
                    continue
                }
                if (!context.isGoalOnly) available += budgeted
                available += context.limitExcess
                contexts += context
            } catch (error: GoalTemplateException) {
                errors += "${category.name}: ${error.message}"
            }
        }
        if (errors.isEmpty()) run(contexts, available)
        return Computed(contexts, errors, orphans, warnings)
    }

    private fun run(
        contexts: List<GoalTemplateContext>,
        start: Long,
    ) {
        var available = start
        for (priority in contexts.flatMap { it.priorities }.distinct().sorted()) {
            val availableAtStart = available
            contexts.forEach { available -= it.runPriority(priority, available, availableAtStart) }
        }
        var sharing = contexts.filter { it.hasRemainder() }
        while (available > 0 && sharing.isNotEmpty()) {
            val perWeight = available.toDouble() / sharing.sumOf { it.remainderWeight() }
            val before = available
            sharing.forEach { available -= it.runRemainder(available, perWeight) }
            if (available == before) break
            sharing = contexts.filter { it.hasRemainder() }
        }
    }

    private fun fromLastMonth(
        budget: GoalTemplateBudget,
        category: GoalCategory,
    ): Long {
        val last = ActualMonths.add(budget.month, -1)
        val leftover = budget.value(last, "leftover-${category.id}")
        val carryover = budget.flag(last, "carryover-${category.id}")
        return if ((leftover < 0 && !carryover) || category.isIncome || (tracking && !carryover)) 0 else leftover
    }

    /** The checks `CategoryTemplateContext.init` runs before it builds a category's context. */
    private fun checked(
        budget: GoalTemplateBudget,
        templates: List<GoalTemplate>,
    ): List<GoalTemplate> {
        if (templates.any { it.type == "periodic" && it.periodCount < 1 }) {
            throw GoalTemplateException("Template repeat interval must be a whole number greater than 0")
        }
        checkSchedulesAndTargets(budget, templates)
        val incomes = incomeCategories(db)
        templates.filter { it.type == "percentage" }.forEach { template ->
            val name = template.category.lowercase()
            val known =
                name in setOf("all income", "available funds") || incomes.any { it.name.lowercase() == name || it.id == template.category }
            if (!known) throw GoalTemplateException("Category \"${template.category}\" is not found in available income categories")
        }
        return templates
    }

    private fun checkSchedulesAndTargets(
        budget: GoalTemplateBudget,
        templates: List<GoalTemplate>,
    ) {
        val timed = templates.filter { it.type == "schedule" || it.type == "by" }
        if (timed.isEmpty()) return
        val active = activeSchedules()
        val ids = active.map { it["id"] }.toSet()
        val names = active.mapNotNull { (it["name"] as String?)?.trim() }.toSet()
        timed.filter { it.type == "schedule" }.forEach { template ->
            when {
                template.scheduleId != null && template.scheduleId !in ids -> {
                    throw GoalTemplateException("Schedule ${template.name ?: template.scheduleId} does not exist")
                }

                template.scheduleId == null && template.name == null -> {
                    throw GoalTemplateException(
                        "Schedule template has no scheduleId or name",
                    )
                }

                template.scheduleId == null && template.name!!.trim() !in names -> {
                    throw GoalTemplateException("Schedule ${template.name.trim()} does not exist")
                }
            }
        }
        val lowest = timed.minOf { it.priority ?: 0 }
        if (timed.any { it.priority != lowest }) {
            throw GoalTemplateException(
                "Schedule and By templates must be the same priority level. " +
                    "Fix by setting all Schedule and By templates to priority level $lowest",
            )
        }
        if (legacy?.passedTargetsFail != true) return
        if (templates.any { isPassed(it, budget.month) }) {
            throw GoalTemplateException("Target month has passed, remove or update the target month")
        }
    }

    /** `isTemplateExpired`: a `by` or `spend` target whose month has passed is left out instead of failing. */
    private fun isExpired(
        template: GoalTemplate,
        month: String,
    ) = legacy?.passedTargetsFail != true && isPassed(template, month)

    private fun isPassed(
        template: GoalTemplate,
        month: String,
    ) = (template.type == "by" || template.type == "spend") &&
        (template.repeat ?: 0) == 0 &&
        template.annual != true &&
        GoalMonths.months(template.month, month) < 0
}
