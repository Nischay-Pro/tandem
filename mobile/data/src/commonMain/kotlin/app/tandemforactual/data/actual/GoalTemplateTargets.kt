package app.tandemforactual.data.actual

/** `#template N% of [previous] Category` */
internal fun TemplateScanner.percentage(): GoalTemplate? {
    val priority = template() ?: return null
    val percent = spaced { percent() }?.takeIf { word("of") } ?: return null
    spaces()
    val previous = optional { if (literal("previous")) spaces() else null } != null
    val category = restOfLine() ?: return null
    return GoalTemplate("percentage", priority = priority, percent = percent.toDouble(), previous = previous, category = category)
}

/** `#template amount repeat every N periods starting date [up to …]` */
internal fun TemplateScanner.periodic(): GoalTemplate? {
    val priority = template() ?: return null
    val amount = spaced { amount() } ?: return null
    val (period, count) =
        (if (word("repeat") && word("every")) spaced { periodCount() } else null)?.takeIf { word("starting") } ?: return null
    val starting = spaced { date() } ?: return null
    return GoalTemplate(
        "periodic",
        priority = priority,
        amount = amount,
        period = period,
        periodCount = count,
        starting = starting,
        limit = optional { limit() },
    )
}

private fun TemplateScanner.periodCount(): Pair<String, Int>? =
    optional { if (literal("day")) "day" to 1 else null }
        ?: optional { counted("days", "day", trailing = true) }
        ?: optional { if (literal("week")) ("week" to 1).also { spaces() } else null }
        ?: optional { counted("weeks", "week", trailing = false) }
        ?: optional { counted("months", "month", trailing = true) }
        ?: optional { if (literal("year")) ("year" to 1).also { spaces() } else null }
        ?: optional { counted("years", "year", trailing = true) }

private fun TemplateScanner.counted(
    unit: String,
    period: String,
    trailing: Boolean,
): Pair<String, Int>? {
    val count = positive() ?: return null
    if (!word(unit)) return null
    if (trailing) spaces()
    return period to count
}

/** `#template amount by month [spend from month] [repeat every …]` */
internal fun TemplateScanner.byOrSpend(release: ActualRelease): GoalTemplate? {
    val priority = template() ?: return null
    val amount = spaced { amount(signed = release.legacy?.negativeTargets == true) }?.takeIf { word("by") } ?: return null
    val month = spaced { month() } ?: return null
    val from = optional { spendFrom() }
    val repeat = optional { repeatInterval() }
    return GoalTemplate(
        if (from != null) "spend" else "by",
        priority = priority,
        amount = amount,
        month = month,
        annual = repeat?.first,
        repeat = repeat?.second,
        from = from,
    )
}

private fun TemplateScanner.spendFrom(): String? = if (word("spend") && word("from")) spaced { month() } else null

private fun TemplateScanner.repeatInterval(): Pair<Boolean, Int?>? {
    if (!(word("repeat") && word("every"))) return null
    spaces()
    return optional { if (literal("month")) false to null else null }
        ?: optional { positive()?.let { n -> spaces().let { if (literal("months")) false to n else null } } }
        ?: optional { if (literal("year")) true to null else null }
        ?: optional { positive()?.let { n -> spaces().let { if (literal("years")) true to n else null } } }
}
