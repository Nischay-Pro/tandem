package app.tandemforactual.data.actual

/** The checks `CategoryTemplateContext.init` runs on a category's templates, and how passed targets are left out. */
internal class GoalTemplateChecks(
    private val db: ActualDatabase,
    private val legacy: ActualLegacyRules?,
) {
    fun activeSchedules() = db.query("SELECT id, name FROM schedules WHERE name NOT NULL AND tombstone = 0")

    /**
     * The category's context for [budget]'s month, with passed targets left out and a warning added for each, or null when
     * passed targets were all it had.
     */
    fun context(
        budget: GoalTemplateBudget,
        category: GoalCategory,
        templates: List<GoalTemplate>,
        budgeted: Long,
        fromLastMonth: Long,
        warnings: MutableList<String>,
    ): GoalTemplateContext? {
        val checked = checked(budget, templates)
        val expired = checked.filter { isExpired(it, budget.month) }
        val context = GoalTemplateContext(category, budget, checked - expired.toSet(), fromLastMonth, budgeted)
        expired.filter { isExpired(it, budget.currentMonth) }.forEach {
            warnings += "${category.name}: Ignoring ${jsText(it.amount)} by ${it.month} because the target month has passed. " +
                "You can remove it."
        }
        return context.takeUnless { expired.isNotEmpty() && it.isEmpty }
    }

    private fun checked(
        budget: GoalTemplateBudget,
        templates: List<GoalTemplate>,
    ): List<GoalTemplate> {
        if (templates.any { it.type == "periodic" && it.periodCount < 1 }) {
            throw GoalTemplateException("Template repeat interval must be a whole number greater than 0")
        }
        checkTimed(budget, templates)
        val incomes = incomeCategories(db)
        templates.filter { it.type == "percentage" }.forEach { template ->
            val name = template.category.lowercase()
            val known =
                name in setOf("all income", "available funds") || incomes.any { it.name.lowercase() == name || it.id == template.category }
            if (!known) throw GoalTemplateException("Category \"${template.category}\" is not found in available income categories")
        }
        return templates
    }

    /** Schedule and `by` templates: their schedules exist, they share a priority and, where a release fails them, no target passed. */
    private fun checkTimed(
        budget: GoalTemplateBudget,
        templates: List<GoalTemplate>,
    ) {
        val timed = templates.filter { it.type == "schedule" || it.type == "by" }
        if (timed.isEmpty()) return
        val active = activeSchedules()
        val ids = active.map { it["id"] }.toSet()
        val names = active.mapNotNull { (it["name"] as String?)?.trim() }.toSet()
        timed.filter { it.type == "schedule" }.forEach { template ->
            missingSchedule(template, ids, names)?.let { throw GoalTemplateException(it) }
        }
        checkSamePriority(timed)
        if (legacy?.passedTargetsFail == true && templates.any { isPassed(it, budget.month) }) {
            throw GoalTemplateException("Target month has passed, remove or update the target month")
        }
    }

    private fun missingSchedule(
        template: GoalTemplate,
        ids: Set<Any?>,
        names: Set<String>,
    ): String? =
        when {
            template.scheduleId != null && template.scheduleId !in ids -> "Schedule ${template.name ?: template.scheduleId} does not exist"
            template.scheduleId == null && template.name == null -> "Schedule template has no scheduleId or name"
            template.scheduleId == null && template.name!!.trim() !in names -> "Schedule ${template.name.trim()} does not exist"
            else -> null
        }

    private fun checkSamePriority(timed: List<GoalTemplate>) {
        val lowest = timed.minOf { it.priority ?: 0 }
        if (timed.any { it.priority != lowest }) {
            throw GoalTemplateException(
                "Schedule and By templates must be the same priority level. " +
                    "Fix by setting all Schedule and By templates to priority level $lowest",
            )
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
