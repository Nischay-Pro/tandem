package app.tandemforactual.data.actual

/**
 * The amounts Copy last month writes into [month], by category: last month's budget rows for visible categories,
 * leaving income alone unless it's a tracking budget, as Actual does. Categories without a row keep their amount.
 */
fun ActualDatabase.copiedBudgets(month: String): Map<String, Long> {
    val tracking = isTracking()
    return query(
        "SELECT b.category, b.amount, c.is_income, c.hidden, g.hidden AS group_hidden FROM ${budgetTable()} b " +
            "LEFT JOIN categories c ON b.category = c.id LEFT JOIN category_groups g ON c.cat_group = g.id " +
            "WHERE c.tombstone = 0 AND b.month = ?",
        ActualMonths.dbMonth(ActualMonths.add(month, -1)),
    ).filter { (tracking || !truthy(it["is_income"])) && !truthy(it["hidden"]) && !truthy(it["group_hidden"]) }
        .associate { it["category"] as String to ((it["amount"] as Number?)?.toLong() ?: 0L) }
}
