package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.store.BudgetTag

/**
 * Actual's by-tag report buckets: every transaction lands in the one bucket made of the report's tags its notes use,
 * or in the untagged one. The report's tags are the visible ones it names in [tagIds], or every visible one.
 */
internal class ReportTagBuckets(
    tags: List<BudgetTag>,
    tagIds: List<String>,
) {
    private val scope: List<BudgetTag> =
        tags.filter { !it.hidden }.let { visible ->
            if (tagIds.isEmpty()) visible else tagIds.mapNotNull { id -> visible.firstOrNull { it.id == id } }
        }
    private val byName = scope.associateBy { it.name }

    /** The names of the report's tags, which a bucket's transactions use only those of. */
    val names: List<String> = scope.map { it.name }

    /** The bucket for a transaction's [notes]. */
    fun slotOf(notes: String?): ReportSlot = bucket(extractTagsFromText(notes.orEmpty()).mapNotNull(byName::get))

    /** One bucket for each of the report's tags and the untagged one, which Actual lists while showing empty rows. */
    fun everyTag(): List<ReportSlot> = scope.map { bucket(listOf(it)) } + bucket(emptyList())

    private fun bucket(tags: List<BudgetTag>): ReportSlot {
        if (tags.isEmpty()) return ReportSlot(UNTAGGED_KEY, ReportSpecialRow.UNTAGGED)
        val sorted =
            tags.sortedWith { a, b ->
                naturalCompare(a.name, b.name).takeIf { it != 0 } ?: b.name.compareTo(a.name).takeIf { it != 0 } ?: a.id.compareTo(b.id)
            }
        return ReportSlot("tag-group:" + sorted.joinToString(":") { it.id }, tags = sorted.map { it.name })
    }

    private companion object {
        const val UNTAGGED_KEY = "tag-group:untagged"
    }
}
