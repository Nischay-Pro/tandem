package app.tandemforactual.data.actual

/** An `up to` limit: per week from a start date, per day, or per month. */
internal fun TemplateScanner.limit(): GoalTemplateLimit? =
    optional { weeklyLimit() } ?: optional { dailyLimit() } ?: optional { monthlyLimit() }

private fun TemplateScanner.upToAmount(): Double? = if (word("up") && word("to")) spaced { amount() } else null

private fun TemplateScanner.hold(): Boolean = optional { if (literal("hold")) true else null } ?: false

private fun TemplateScanner.weeklyLimit(): GoalTemplateLimit? {
    val amount = upToAmount() ?: return null
    val start = after("per week starting") { date() } ?: return null
    return GoalTemplateLimit(amount, spaced { hold() }, "weekly", start)
}

private fun TemplateScanner.dailyLimit(): GoalTemplateLimit? {
    val amount = upToAmount() ?: return null
    return if (word("per day")) GoalTemplateLimit(amount, spaced { hold() }, "daily") else null
}

private fun TemplateScanner.monthlyLimit(): GoalTemplateLimit? =
    upToAmount()?.let { amount ->
        GoalTemplateLimit(
            amount,
            spaced {
                hold()
            },
        )
    }
