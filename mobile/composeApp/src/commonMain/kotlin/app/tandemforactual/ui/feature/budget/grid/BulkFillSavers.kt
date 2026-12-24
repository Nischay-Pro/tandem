package app.tandemforactual.ui.feature.budget.grid

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateMap

/** The most edited cells the fill sheet keeps across a restart by the system; beyond it none are kept, never just some. */
internal const val MAX_SAVED_EDITED_CELLS = 1000

internal val BulkFillSaver: Saver<MutableState<BulkFill>, Any> =
    Saver(
        save = { it.value.name },
        restore = { saved -> BulkFill.entries.firstOrNull { it.name == saved }?.let { mutableStateOf(it) } },
    )

/** Only the cells the user typed over, as `category|month|text`: all of them, or none when there are more than the cap. */
internal val EditedCellsSaver: Saver<SnapshotStateMap<GridKey, String>, Any> =
    Saver(
        save = { map ->
            val kept = if (map.size <= MAX_SAVED_EDITED_CELLS) map.entries else emptyList()
            kept.map { "${it.key.categoryId}|${it.key.monthId}|${it.value}" }
        },
        restore = { saved ->
            val entries = (saved as? List<*>)?.map { it as? String }
            if (entries == null || entries.any { it == null }) {
                null
            } else {
                val cells = mutableStateMapOf<GridKey, String>()
                entries.filterNotNull().forEach { entry ->
                    val parts = entry.split('|', limit = 3)
                    if (parts.size == 3) cells[GridKey(parts[0], parts[1])] = parts[2]
                }
                cells
            }
        },
    )
