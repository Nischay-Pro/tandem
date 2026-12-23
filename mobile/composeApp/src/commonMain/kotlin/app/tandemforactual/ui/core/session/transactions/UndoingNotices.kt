package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The ids of the notices whose Undo is working. */
internal class UndoingNotices {
    private var ids by mutableStateOf(emptySet<Long>())

    operator fun contains(id: Long): Boolean = id in ids

    /** Marks [id] as working; false when it already is. */
    fun begin(id: Long): Boolean {
        if (id in ids) return false
        ids += id
        return true
    }

    fun end(id: Long) {
        ids -= id
    }
}
