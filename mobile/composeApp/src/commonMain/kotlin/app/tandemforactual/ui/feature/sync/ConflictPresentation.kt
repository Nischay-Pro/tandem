package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.IMPORTED_PAYEE_COLUMN
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.core.ui.noteForDisplay
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_checking
import app.tandemforactual.ui.generated.resources.sync_conflict_not_checked
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_cleared
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_value_cleared
import app.tandemforactual.ui.generated.resources.sync_value_deleted
import app.tandemforactual.ui.generated.resources.sync_value_no_notes
import app.tandemforactual.ui.generated.resources.sync_value_no_payee
import app.tandemforactual.ui.generated.resources.sync_value_reconciled
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import app.tandemforactual.ui.generated.resources.sync_value_uncleared
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** A field of a conflict as shown. [differs] comes from the real values, so a hidden difference still counts. */
internal data class ConflictFieldComparison(
    val label: String,
    val editedValue: String,
    val actualValue: String,
    val differs: Boolean = editedValue != actualValue,
) {
    val hiddenDifference: Boolean get() = differs && editedValue == actualValue
}

/** What Hide budget amounts, and Hide names too, hide in a conflict's values. */
internal data class ConflictPrivacy(
    private val hideAmounts: Boolean,
    private val hideNames: Boolean,
) {
    fun amount(text: String): String = if (hideAmounts) HIDDEN_AMOUNT else text

    fun name(text: String): String = if (hideNames) MASKED_NAME else text

    fun note(text: String): String = if (hideNames) MASKED_NAME else noteForDisplay(text, hideAmounts)
}

internal val AppState.conflictPrivacy: ConflictPrivacy
    get() = ConflictPrivacy(privacyModeEnabled, namesHidden)

internal data class ConflictFieldNameLookup(
    val payees: Map<String, String> = emptyMap(),
    val accounts: Map<String, String> = emptyMap(),
    val categories: Map<String, String> = emptyMap(),
)

@Composable
internal fun conflictActualAmountText(
    serverConfirmed: Boolean,
    isSyncing: Boolean,
    actualDeleted: Boolean,
    amount: Long?,
    formatAmount: (Long) -> String,
): String =
    when {
        serverConfirmed && actualDeleted -> stringResource(Res.string.sync_value_deleted)
        !serverConfirmed && isSyncing -> stringResource(Res.string.sync_conflict_checking)
        !serverConfirmed -> stringResource(Res.string.sync_conflict_not_checked)
        amount != null -> formatAmount(amount)
        else -> stringResource(Res.string.sync_value_unavailable)
    }

/** What keeping this device leaves in Actual: the edited fields laid over Actual's latest version. */
internal fun conflictKeptVersion(
    deviceVersion: JsonObject?,
    actualVersion: JsonObject?,
    patch: JsonObject?,
): JsonObject? =
    when {
        actualVersion != null && patch != null -> JsonObject(actualVersion + patch)
        else -> deviceVersion
    }

@Composable
internal fun conflictCategoryValue(
    version: JsonObject,
    categories: Map<String, String>,
): String = conflictNamedValue(version.stringValue(CATEGORY_FIELD), categories, stringResource(Res.string.sync_value_uncategorized))

@Composable
internal fun conflictFieldComparisons(
    edited: JsonObject,
    actual: JsonObject,
    names: ConflictFieldNameLookup,
    formatAmount: (Long) -> String,
    formatDate: (String) -> String,
    userEditedFields: Set<String>? = null,
    privacy: ConflictPrivacy = ConflictPrivacy(hideAmounts = false, hideNames = false),
): List<ConflictFieldComparison> {
    val editedValues = conflictFieldValues(edited, names, formatAmount, formatDate)
    val actualFields = conflictFieldValues(actual, names, formatAmount, formatDate)
    val editedShown = conflictFieldValues(edited, names, formatAmount, formatDate, privacy)
    val actualShown = conflictFieldValues(actual, names, formatAmount, formatDate, privacy)
    val visibleLabels = userEditedFields?.let { conflictDisplayLabels(it) }
    return editedValues.mapNotNull { (label, editedValue) ->
        if (visibleLabels != null && label !in visibleLabels) return@mapNotNull null
        val actualValue = actualFields.getValue(label)
        if (editedValue == actualValue) {
            null
        } else {
            ConflictFieldComparison(label, editedShown.getValue(label), actualShown.getValue(label), differs = true)
        }
    }
}

@Composable
private fun conflictDisplayLabels(fields: Set<String>): Set<String> =
    buildSet {
        if (AMOUNT_FIELD in fields) add(stringResource(Res.string.sync_field_amount))
        if (fields.any {
                it in
                    setOf(
                        PAYEE_FIELD,
                        IMPORTED_PAYEE_FIELD,
                        IMPORTED_PAYEE_COLUMN,
                    )
            }
        ) {
            add(stringResource(Res.string.sync_field_payee))
        }
        if (CATEGORY_FIELD in fields) add(stringResource(Res.string.sync_field_category))
        if (DATE_FIELD in fields) add(stringResource(Res.string.sync_field_date))
        if (ACCOUNT_FIELD in fields) add(stringResource(Res.string.sync_field_account))
        if (NOTES_FIELD in fields) add(stringResource(Res.string.sync_field_notes))
        if (fields.any { it in setOf(CLEARED_FIELD, RECONCILED_FIELD) }) add(stringResource(Res.string.sync_field_cleared))
    }

@Composable
private fun conflictFieldValues(
    snapshot: JsonObject,
    names: ConflictFieldNameLookup,
    formatAmount: (Long) -> String,
    formatDate: (String) -> String,
    privacy: ConflictPrivacy = ConflictPrivacy(hideAmounts = false, hideNames = false),
): LinkedHashMap<String, String> {
    val unavailable = stringResource(Res.string.sync_value_unavailable)
    val uncategorized = stringResource(Res.string.sync_value_uncategorized)
    val amount = snapshot.longValue(AMOUNT_FIELD)?.let { privacy.amount(formatAmount(it)) } ?: unavailable
    val category = conflictNamedValue(snapshot.stringValue(CATEGORY_FIELD), names.categories, uncategorized)
    return linkedMapOf(
        stringResource(Res.string.sync_field_amount) to amount,
        stringResource(Res.string.sync_field_payee) to privacy.name(conflictPayeeValue(snapshot, names)),
        stringResource(Res.string.sync_field_category) to privacy.name(category),
        stringResource(Res.string.sync_field_date) to (snapshot.stringValue(DATE_FIELD)?.let(formatDate) ?: unavailable),
        stringResource(Res.string.sync_field_account) to
            privacy.name(conflictNamedValue(snapshot.stringValue(ACCOUNT_FIELD), names.accounts, unavailable)),
        stringResource(Res.string.sync_field_notes) to
            (snapshot.stringValue(NOTES_FIELD)?.let(privacy::note) ?: stringResource(Res.string.sync_value_no_notes)),
        stringResource(Res.string.sync_field_cleared) to conflictClearedValue(snapshot),
    )
}

@Composable
private fun conflictPayeeValue(
    snapshot: JsonObject,
    names: ConflictFieldNameLookup,
): String {
    val importedPayee = snapshot.stringValue(IMPORTED_PAYEE_FIELD) ?: snapshot.stringValue(IMPORTED_PAYEE_COLUMN)
    if (importedPayee != null) return importedPayee
    val payeeId = snapshot.stringValue(PAYEE_FIELD) ?: return stringResource(Res.string.sync_value_no_payee)
    return names.payees[payeeId] ?: stringResource(Res.string.sync_value_unavailable)
}

@Composable
private fun conflictNamedValue(
    id: String?,
    names: Map<String, String>,
    missingValue: String,
): String =
    when {
        id == null -> missingValue
        else -> names[id] ?: stringResource(Res.string.sync_value_unavailable)
    }

@Composable
private fun conflictClearedValue(snapshot: JsonObject): String =
    when {
        snapshot.booleanValue(RECONCILED_FIELD) == true -> stringResource(Res.string.sync_value_reconciled)
        snapshot.booleanValue(CLEARED_FIELD) == true -> stringResource(Res.string.sync_value_cleared)
        snapshot.booleanValue(CLEARED_FIELD) == false -> stringResource(Res.string.sync_value_uncleared)
        else -> stringResource(Res.string.sync_value_unavailable)
    }

/** The name of record [id] as a conflict screen may show it, or null when there is none. */
internal fun List<BudgetRecordEntity>.shownName(
    id: String,
    privacy: ConflictPrivacy,
): String? =
    firstOrNull { it.recordId == id }
        ?.recordName()
        ?.let(privacy::name)
