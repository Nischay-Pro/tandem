package app.tandemforactual.android

import android.content.Context

/** "and 2 more: Phone, $45.00; Coffee, $18.50" for [hidden] rows, led by [lead] of their count, or null when every row shows. */
internal fun moreSpoken(
    hidden: List<Pair<String, String>>,
    lead: (Int) -> String,
): String? = hidden.takeIf { it.isNotEmpty() }?.let { rowsSpoken(lead(it.size), it) }

/** "and 2 more", for [count] rows a widget had no room to show. */
internal fun moreLead(
    context: Context,
    count: Int,
): String = context.resources.getQuantityString(R.plurals.widget_spoken_more, count, count)

/** What TalkBack reads for a count [summary] that stands in for [rows]: the count, then every row's name and amount. */
internal fun rowsSpoken(
    summary: String,
    rows: List<Pair<String, String>>,
): String = "$summary: " + rows.joinToString("; ") { (name, amount) -> spokenWith(name, listOf(amount)) }
