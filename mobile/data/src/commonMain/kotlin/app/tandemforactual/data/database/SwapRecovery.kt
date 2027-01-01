package app.tandemforactual.data.database

internal const val PREVIOUS_SUFFIX = ".previous"

internal const val PENDING_KEY_SUFFIX = ".key.next"

/**
 * What to do with the files a swap left in the budget folder: [delete] them, [restore] previous ones in this order
 * (renaming away `.previous`), or [finish] a pending key info by renaming away `.next`.
 */
internal class SwapRecovery(
    val delete: List<String>,
    val restore: List<String>,
    val finish: List<String>,
)

/**
 * Decides per budget: when its main file (plain or encrypted) exists under its final name the swap finished and every
 * previous file goes, and a pending key info is finished only while a previous file or a missing key info shows the swap
 * was interrupted. Otherwise every previous file comes back, the main files last, and a pending key info goes. A new encrypted copy always has its key info written
 * before it is moved into place, so whichever side is in use has its own key.
 */
internal fun planSwapRecovery(names: Collection<String>): SwapRecovery {
    val present = names.toSet()
    val delete = ArrayList<String>()
    val restore = ArrayList<String>()
    val finish = ArrayList<String>()
    names
        .filter { it.endsWith(PREVIOUS_SUFFIX) || PENDING_KEY_SUFFIX in it || ".sealed.new" in it }
        .filter { ".sqlite" in it }
        .groupBy { it.substringBefore(".sqlite") + ".sqlite" }
        .forEach { (base, files) ->
            val previous = files.filter { it.endsWith(PREVIOUS_SUFFIX) }
            val pending = files.filter { it.endsWith(PENDING_KEY_SUFFIX) }
            delete += files - previous.toSet() - pending.toSet()
            if (base in present || "$base.sealed" in present) {
                delete += previous
                val interrupted = previous.isNotEmpty() || "$base.key" !in present
                if ("$base.sealed" in present && interrupted) finish += pending else delete += pending
            } else {
                restore += previous.sortedBy { it == base + PREVIOUS_SUFFIX || it == "$base.sealed$PREVIOUS_SUFFIX" }
                delete += pending
            }
        }
    return SwapRecovery(delete, restore, finish)
}
