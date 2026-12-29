package app.tandemforactual.ui.feature.insights

/** One part of a page that is never split between views, and the room above it when something stands there. */
internal data class YearReviewMeasure(
    val height: Int,
    val gap: Int,
)

/** The parts one view holds, how tall they stand together, and how many views' room they take. */
internal data class YearReviewView(
    val atoms: List<Int>,
    val height: Int,
    val slots: Int = 1,
)

internal data class YearReviewPacking(
    val compact: Boolean,
    val views: List<YearReviewView>,
) {
    val scrolls: Boolean get() = views.sumOf { it.slots } > 1
}

/**
 * Lays a page's parts out in views. All of them stand in one view as they are if that fits one of the heights in
 * [whole], tried in turn, or else drawn closer. What still doesn't fit is drawn closer and put into views [view]
 * tall, each filled until the next part doesn't fit. A part taller than a view has as many views to itself as it needs,
 * unless it is no more than [slack] taller: that much a view can give up from its edges.
 */
internal fun yearReviewPack(
    normal: List<YearReviewMeasure>,
    compact: List<YearReviewMeasure>,
    whole: List<Int>,
    view: Int,
    slack: Int = 0,
): YearReviewPacking {
    for (limit in whole) {
        for ((atoms, drawnIn) in listOf(normal to false, compact to true)) {
            val together = together(atoms)
            if (together.height <= limit) return YearReviewPacking(drawnIn, listOf(together))
        }
    }
    val room = view.coerceAtLeast(1)
    val views = mutableListOf<YearReviewView>()
    var held = mutableListOf<Int>()
    var height = 0

    fun close() {
        if (held.isEmpty()) return
        views += YearReviewView(held, height, maxOf(1, (height - slack + room - 1) / room))
        held = mutableListOf()
        height = 0
    }
    compact.forEachIndexed { index, atom ->
        if (held.isNotEmpty() && height + atom.gap + atom.height > room) close()
        height += if (held.isEmpty()) atom.height else atom.gap + atom.height
        held += index
    }
    close()
    return YearReviewPacking(true, balanced(views, compact, room))
}

private const val MOVABLE = 3

/** A last view left with a single part takes one more from the view before, where that one still keeps two. */
private fun balanced(
    views: List<YearReviewView>,
    atoms: List<YearReviewMeasure>,
    room: Int,
): List<YearReviewView> {
    val before = views.getOrNull(views.lastIndex - 1)
    val taken = views.lastOrNull()?.atoms?.singleOrNull()
    if (before == null || taken == null || before.atoms.size < MOVABLE) return views
    val moved = before.atoms.last()
    val height = atoms[moved].height + atoms[taken].gap + atoms[taken].height
    val kept = before.height - atoms[moved].gap - atoms[moved].height
    val shared = listOf(YearReviewView(before.atoms.dropLast(1), kept), YearReviewView(listOf(moved, taken), height))
    return if (height > room) views else views.dropLast(2) + shared
}

private fun together(atoms: List<YearReviewMeasure>): YearReviewView =
    YearReviewView(atoms.indices.toList(), atoms.sumOf { it.height } + atoms.drop(1).sumOf { it.gap })
