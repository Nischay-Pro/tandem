@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_changed_elsewhere
import org.jetbrains.compose.resources.stringResource

/**
 * Which record a sheet edits, whether it is open, and how many times it has opened. All three outlive the app's process,
 * and a draft keyed on [count] comes back with the sheet instead of starting again when the record has been read.
 */
internal class SheetOpening(
    editing: MutableState<Boolean>,
    selectedId: MutableState<String?>,
    count: MutableIntState,
) {
    var editing by editing
    var selectedId by selectedId
    var count by count

    fun open(id: String?) {
        selectedId = id
        count += 1
        editing = true
    }

    fun close() {
        editing = false
    }

    /** Opens again from the record as it is now, dropping what was typed. */
    fun reopen() {
        count += 1
    }
}

@Composable
internal fun rememberSheetOpening(key: Any?): SheetOpening {
    val editing = rememberSaveable(key) { mutableStateOf(false) }
    val selectedId = rememberSaveable(key) { mutableStateOf<String?>(null) }
    val count = rememberSaveable(key) { mutableIntStateOf(0) }
    return SheetOpening(editing, selectedId, count)
}

/**
 * Closes a restored sheet whose record was deleted meanwhile, once the records have been read: [selectedId] names a record
 * [known] doesn't hold.
 */
@Composable
internal fun CloseWhenRecordGone(
    opening: SheetOpening,
    recordsRead: Boolean,
    known: Boolean,
) {
    val gone = opening.editing && opening.selectedId != null && recordsRead && !known
    LaunchedEffect(gone) {
        if (gone) opening.close()
    }
}

/**
 * Once the records are read, compares the open form's starting point with the record as it is now. A sheet opened before the
 * records were read starts again from the record without a notice; a restored one that no longer matches reports it.
 */
@Composable
internal fun DropWhenSourceChanged(
    active: Boolean,
    restore: SheetRestore,
    started: Any?,
    fresh: Any?,
) {
    val ready = active && restore.recordsRead
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (restore.startedRead) {
            if (started != fresh) restore.onChanged()
        } else {
            restore.onReload()
        }
    }
}

/** What a sheet needs to come back after the process ends: its opening count, whether records are read, and the notice. */
internal class SheetRestore(
    val budgetId: String,
    val count: Int,
    val recordsRead: Boolean,
    val changedElsewhere: Boolean,
    val startedRead: Boolean,
    val onReload: () -> Unit,
    val onChanged: () -> Unit,
) {
    companion object {
        /** A sheet that is not restored: its records are read and nothing changes elsewhere. */
        val None = SheetRestore("", 0, true, false, true, {}, {})
    }
}

/** The one line telling that what was typed was dropped because the record changed on another device. */
@Composable
internal fun ChangedElsewhereNotice(restore: SheetRestore) {
    if (restore.changedElsewhere) InlineMessage(stringResource(Res.string.form_changed_elsewhere), InlineMessageKind.INFO)
}

/** A restorable sheet's opening, and what its form needs to know about the restore. */
internal class SheetControl(
    val opening: SheetOpening,
    private val changed: MutableState<Boolean>,
    val restore: SheetRestore,
) {
    fun open(id: String?) {
        changed.value = false
        opening.open(id)
    }
}

@Composable
internal fun rememberSheetControl(
    key: Any?,
    budgetId: String,
    recordsRead: Boolean,
): SheetControl {
    val opening = rememberSheetOpening(key)
    val changed = rememberBudgetFlag(budgetId, "sheet-changed", key)
    val startedRead = rememberSaveable(opening.count) { recordsRead }
    val restore =
        SheetRestore(budgetId, opening.count, recordsRead, changed.value, startedRead, opening::reopen) {
            opening.reopen()
            changed.value = true
        }
    return SheetControl(opening, changed, restore)
}
