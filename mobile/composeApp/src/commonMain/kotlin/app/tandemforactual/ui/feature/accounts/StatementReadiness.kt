package app.tandemforactual.ui.feature.accounts

/** The latest statement still to pay, and how much more needs setting aside before it is due. */
internal data class StatementReadiness(
    val dueOn: String,
    val shortMinor: Long,
)

internal fun statementReadiness(
    latest: CardStatement?,
    coveredMinor: Long?,
    today: String,
    convert: (Long) -> Long?,
): StatementReadiness? {
    val due = latest?.dueOn?.takeIf { !latest.paid && it >= today } ?: return null
    val owed = convert(latest.stillOwedMinor) ?: return null
    val covered = coveredMinor ?: return null
    return StatementReadiness(due, (owed - covered).coerceAtLeast(0))
}
