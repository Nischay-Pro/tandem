package app.tandemforactual.data.actual

/** `#template schedule [full] name [increase/decrease N%]` */
internal fun TemplateScanner.schedule(): GoalTemplate? {
    val priority = template() ?: return null
    if (!word("schedule")) return null
    spaces()
    val full = optional { if (literal("full")) spaces() else null } != null
    val name = scheduleName() ?: return null
    val adjustment = optional { modifiers() }
    return GoalTemplate(
        "schedule",
        priority = priority,
        name = name,
        full = full,
        adjustment = adjustment?.first,
        adjustmentType = adjustment?.second,
    )
}

private fun TemplateScanner.startsModifier(at: Int): Boolean {
    var index = at
    while (index < input.length && (input[index] == ' ' || input[index] == '\t')) index++
    return input.startsWith("[increase", index, ignoreCase = true) || input.startsWith("[decrease", index, ignoreCase = true)
}

private fun TemplateScanner.scheduleName(): String? {
    val start = pos
    if (pos >= input.length || input[pos] in " \t\r\n" || startsModifier(pos)) return null
    pos++
    while (pos < input.length && !startsModifier(pos) && input[pos] !in "\r\n") pos++
    return input.substring(start, pos).trim()
}

/** `[increase N]`, `[decrease N%]` and the like: the signed adjustment and whether it is a percent or a fixed amount. */
private fun TemplateScanner.modifiers(): Pair<Double, String>? {
    if (!word("[")) return null
    val sign = adjustmentSign() ?: return null
    val value = spaced { decimal() } ?: return null
    val save = pos
    spaces()
    val type = if (literal("%")) "percent" else "fixed".also { pos = save }
    return if (literal("]")) sign * value.toDouble() to type else null
}

private fun TemplateScanner.adjustmentSign(): Int? =
    when {
        literal("increase") -> 1
        literal("decrease") -> -1
        else -> null
    }

/** `#template average N weeks on weekday [increase/decrease …]` */
internal fun TemplateScanner.weeklyAverage(release: ActualRelease): GoalTemplate? {
    if (release.legacy?.weeklyAverages == false) return null
    val priority = template() ?: return null
    val weeks = after("average") { positive() }?.takeIf { (word("weeks") || literal("week")) && word("on") } ?: return null
    val weekday = spaced { TEMPLATE_WEEKDAYS.firstOrNull { literal(it) } } ?: return null
    val adjustment = optional { modifiers() }
    return GoalTemplate(
        "weeklyAverage",
        priority = priority,
        numWeeks = weeks,
        weekday = weekday,
        adjustment = adjustment?.first,
        adjustmentType = adjustment?.second,
    )
}

/** `#template average N months [increase/decrease …]` */
internal fun TemplateScanner.average(): GoalTemplate? {
    val priority = template() ?: return null
    val months = after("average") { positive() } ?: return null
    spaces()
    literal("months")
    val adjustment = optional { modifiers() }
    return GoalTemplate(
        "average",
        priority = priority,
        numMonths = months,
        adjustment = adjustment?.first,
        adjustmentType = adjustment?.second,
    )
}

/** Actual's `WEEKDAYS`: Sunday first, as `Date.getDay()` counts them. */
internal val TEMPLATE_WEEKDAYS = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
