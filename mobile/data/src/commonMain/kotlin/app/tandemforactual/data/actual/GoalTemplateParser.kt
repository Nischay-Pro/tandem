package app.tandemforactual.data.actual

/**
 * Actual's `goal-template.pegjs` for a release, by hand. Like the generated PEG parser, a choice keeps its first match
 * and never retries another branch when what follows fails, and a line is valid only when the match uses all of it.
 */
internal object GoalTemplateParser {
    fun parse(
        line: String,
        release: ActualRelease,
    ): GoalTemplate {
        val scanner = TemplateScanner(line)
        val result = scanner.expr(release)
        if (result == null || scanner.pos != line.length) throw GoalTemplateSyntaxException("Invalid template: $line")
        return result
    }

    private fun TemplateScanner.expr(release: ActualRelease): GoalTemplate? =
        sequenceOf<() -> GoalTemplate?>(
            this::percentage,
            this::periodic,
            { byOrSpend(release) },
            this::simple,
            this::limitOnly,
            this::schedule,
            this::remainder,
            { weeklyAverage(release) },
            this::average,
            this::copy,
            this::goal,
        ).firstNotNullOfOrNull { rule ->
            pos = 0
            rule()
        }
}

private fun TemplateScanner.simple(): GoalTemplate? {
    val priority = template() ?: return null
    val monthly = spaced { amount() } ?: return null
    return GoalTemplate("simple", priority = priority, monthly = monthly, limit = optional { limit() })
}

private fun TemplateScanner.limitOnly(): GoalTemplate? {
    val priority = template() ?: return null
    return GoalTemplate("simple", priority = priority, limit = spaced { limit() } ?: return null)
}

private fun TemplateScanner.remainder(): GoalTemplate? {
    template() ?: return null
    if (!word("remainder")) return null
    spaces()
    val weight = optional { positive() } ?: 1
    return GoalTemplate("remainder", priority = null, weight = weight, limit = optional { limit() })
}

private fun TemplateScanner.copy(): GoalTemplate? {
    val priority = template() ?: return null
    val lookBack = after("copy from") { positive() }?.takeIf { word("months ago") } ?: return null
    return GoalTemplate("copy", priority = priority, lookBack = lookBack, limit = optional { limit() })
}

private fun TemplateScanner.goal(): GoalTemplate? {
    if (!literal(GOAL_PREFIX)) return null
    return GoalTemplate("goal", directive = "goal", priority = null, amount = amount() ?: return null)
}
