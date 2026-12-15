package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.MERGE_ACTION

/** Selected payee, sheet visibility, sheet mode and the drafts edited in the manage-payee sheet. */
internal class ManagePayeeState(
    selectedPayeeId: MutableState<String?>,
    mode: MutableState<String>,
    sheetVisible: MutableState<Boolean>,
    nameDraft: MutableState<String>,
    mergeTargetId: MutableState<String?>,
    defaultCategoryDraft: MutableState<String>,
    mergeReturnMode: MutableState<String>,
) {
    var selectedPayeeId by selectedPayeeId
    var mode by mode
    var sheetVisible by sheetVisible
    var nameDraft by nameDraft
    var mergeTargetId by mergeTargetId
    var defaultCategoryDraft by defaultCategoryDraft

    /** The sheet mode a merge alert goes back to when dismissed: the payee list, or the rename that found the same name. */
    var mergeReturnMode by mergeReturnMode
}

@Composable
internal fun rememberManagePayeeState(budgetId: String): ManagePayeeState {
    val selectedPayeeId = rememberSaveable(budgetId) { mutableStateOf<String?>(null) }
    val mode = rememberSaveable(budgetId) { mutableStateOf("menu") }
    val sheetVisible = rememberSaveable(budgetId) { mutableStateOf(false) }
    val nameDraft = rememberSaveable(budgetId, selectedPayeeId.value) { mutableStateOf("") }
    val mergeTargetId = rememberSaveable(budgetId, selectedPayeeId.value) { mutableStateOf<String?>(null) }
    val defaultCategoryDraft = rememberSaveable(budgetId, selectedPayeeId.value) { mutableStateOf("") }
    val mergeReturnMode = rememberSaveable(budgetId, selectedPayeeId.value) { mutableStateOf(MERGE_ACTION) }
    return ManagePayeeState(selectedPayeeId, mode, sheetVisible, nameDraft, mergeTargetId, defaultCategoryDraft, mergeReturnMode)
}

/** Another payee whose name matches [name] once trimmed, ignoring case, so saving it would make a duplicate. */
internal fun List<Pair<String, String>>.payeeNamed(
    name: String,
    exceptId: String? = null,
): Pair<String, String>? = firstOrNull { it.first != exceptId && it.second.trim().equals(name.trim(), ignoreCase = true) }
