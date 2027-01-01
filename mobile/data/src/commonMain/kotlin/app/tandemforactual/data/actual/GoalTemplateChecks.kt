package app.tandemforactual.data.actual

internal class GoalTemplateChecks(
    private val db: ActualDatabase,
    private val legacy: ActualLegacyRules?,
) {
    fun activeSchedules() = db.query("SELECT id, name FROM schedules WHERE name NOT NULL AND tombstone = 0")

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
        val timed = checkSchedules(templates)
        if (timed && legacy?.passedTargetsFail == true && templates.any { isPassed(it, budget.month) }) {
            throw GoalTemplateException("Target month has passed, remove or update the target month")
        }
        checkPercentages(templates)
        return templates
    }

    /** `checkStoredTemplates`: the first thing wrong with templates made in Actual's editor, or null. */
    fun storedProblem(templates: List<GoalTemplate>): String? =
        try {
            checkSchedules(templates)
            checkPercentages(templates)
            null
        } catch (error: GoalTemplateException) {
            error.message
        }

    private fun checkPercentages(templates: List<GoalTemplate>) {
        val incomes = incomeCategories(db)
        templates.filter { it.type == "percentage" }.forEach { template ->
            val name = template.category.lowercase()
            val known =
                name in setOf("all income", "available funds") || incomes.any { it.name.lowercase() == name || it.id == template.category }
            if (!known) throw GoalTemplateException("Category \"${template.category}\" is not found in available income categories")
        }
    }

    /** Checks the `schedule` and `by` templates, and says whether there are any. */
    private fun checkSchedules(templates: List<GoalTemplate>): Boolean {
        val timed = templates.filter { it.type == "schedule" || it.type == "by" }
        if (timed.isEmpty()) return false
        val active = activeSchedules()
        val ids = active.map { it["id"] }.toSet()
        val names = active.mapNotNull { (it["name"] as String?)?.trim() }.toSet()
        timed.filter { it.type == "schedule" }.forEach { template ->
            missingSchedule(template, ids, names)?.let { throw GoalTemplateException(it) }
        }
        checkSamePriority(timed)
        return true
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
