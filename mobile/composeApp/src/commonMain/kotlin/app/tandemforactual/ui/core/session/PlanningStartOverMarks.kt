package app.tandemforactual.ui.core.session

import kotlinx.coroutines.flow.StateFlow

private const val PENDING = "pending:"
private const val REFUSED = "refused:"

/** Where starting planning sync over stands for a budget. */
internal sealed interface StartOverMark {
    /** Waiting to learn whether the server took the key [keyId]. */
    class Pending(
        val keyId: String,
    ) : StartOverMark

    /** Another device already started over with the key [keyId]; null until this device learns which key that is. */
    class Refused(
        val keyId: String?,
    ) : StartOverMark
}

internal interface StartOverMarks {
    /** Where starting planning sync over stands for a budget; null when nothing is pending or refused. */
    fun startOverMark(budgetId: String): StartOverMark?

    fun setStartOverMark(
        budgetId: String,
        mark: StartOverMark?,
    )

    /** Per budget, changes whenever any keyring in this process writes its start-over mark; collecting it lets a screen follow the mark. */
    val startOverMarkVersions: StateFlow<Map<String, Int>>

    /** The id of the planning key a start over asked the server for, until this device learns whether it took it. */
    fun pendingStartOver(budgetId: String): String?
}

private val startOverMarkWrites = KeyringWrites()

internal class StoredStartOverMarks(
    private val entries: KeyringEntries,
) : StartOverMarks {
    val writes = startOverMarkWrites

    fun entryNames(budgetId: String) = setOf(name(budgetId))

    private fun name(budgetId: String) = "start-over:$budgetId"

    override fun startOverMark(budgetId: String): StartOverMark? =
        entries.value(name(budgetId))?.let {
            val keyId = it.substringAfter(':')
            if (it.startsWith(PENDING)) StartOverMark.Pending(keyId) else StartOverMark.Refused(keyId.ifEmpty { null })
        }

    override fun setStartOverMark(
        budgetId: String,
        mark: StartOverMark?,
    ) {
        entries.set(
            name(budgetId),
            when (mark) {
                is StartOverMark.Pending -> PENDING + mark.keyId
                is StartOverMark.Refused -> REFUSED + mark.keyId.orEmpty()
                null -> null
            },
        )
        writes.written(budgetId)
    }

    override val startOverMarkVersions = writes.versions

    override fun pendingStartOver(budgetId: String): String? = (startOverMark(budgetId) as? StartOverMark.Pending)?.keyId
}
