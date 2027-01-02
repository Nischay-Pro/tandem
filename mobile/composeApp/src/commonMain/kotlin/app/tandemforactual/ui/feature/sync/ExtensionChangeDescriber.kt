package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.ISO_DATE
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_pair
import app.tandemforactual.ui.generated.resources.sync_history_added
import app.tandemforactual.ui.generated.resources.sync_history_changed_items
import app.tandemforactual.ui.generated.resources.sync_history_changed_on
import app.tandemforactual.ui.generated.resources.sync_history_deleted
import app.tandemforactual.ui.generated.resources.sync_history_extension_changed_for
import app.tandemforactual.ui.generated.resources.sync_history_extension_changed_from
import app.tandemforactual.ui.generated.resources.sync_history_extension_changed_from_a
import app.tandemforactual.ui.generated.resources.sync_history_fields_list_more
import app.tandemforactual.ui.generated.resources.sync_history_no
import app.tandemforactual.ui.generated.resources.sync_history_restored
import app.tandemforactual.ui.generated.resources.sync_history_subject_for
import app.tandemforactual.ui.generated.resources.sync_history_target_snoozed
import app.tandemforactual.ui.generated.resources.sync_history_target_unsnoozed
import app.tandemforactual.ui.generated.resources.sync_history_title_many
import app.tandemforactual.ui.generated.resources.sync_history_value_details
import app.tandemforactual.ui.generated.resources.sync_history_verb_added
import app.tandemforactual.ui.generated.resources.sync_history_verb_changed
import app.tandemforactual.ui.generated.resources.sync_history_verb_deleted
import app.tandemforactual.ui.generated.resources.sync_history_yes
import app.tandemforactual.ui.generated.resources.sync_value_none
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Describes changes to Tandem extension records in plain sentences, with each kind of record's own names and fields. */
internal class ExtensionChangeDescriber(
    private val names: Map<String, String>,
    private val state: AppState,
) {
    @Composable
    fun title(set: ChangeSet): String {
        val rows = set.rows
        val kinds = rows.map { it.dataset }.distinct()
        if (rows.size > 1 && kinds.size == 1) {
            return stringResource(Res.string.sync_history_title_many, verb(rows), rows.size, noun(kinds.single(), rows.size))
        }
        if (rows.size > 1) return pluralStringResource(Res.plurals.sync_history_changed_items, rows.size, formatInteger(rows.size))
        return title(rows.single())
    }

    @Composable
    fun title(row: RowChange): String {
        snoozeTitle(row)?.let { return it }
        val subject = subject(row)
        val owner = owner(row)?.let(names::get)
        val named =
            when {
                subject != null -> "${noun(row.dataset)} $subject"
                owner != null -> stringResource(Res.string.sync_history_subject_for, noun(row.dataset), owner)
                else -> noun(row.dataset)
            }
        val fields = visible(row)
        val only = fields.singleOrNull()
        return when {
            row.isCreated() -> stringResource(Res.string.sync_history_added, named)
            row.deleted -> stringResource(Res.string.sync_history_deleted, named)
            row.isRestored() -> stringResource(Res.string.sync_history_restored, named)
            only != null && simple(only.before) && simple(only.after) -> changedFrom(row, only, subject, owner)
            else -> changedFields(fields, subject ?: named)
        }
    }

    @Composable
    fun details(row: RowChange): List<Pair<String, String>> =
        visible(row).mapNotNull { field ->
            val after = format(row.dataset, field.column, field.after)
            val before = field.before?.takeUnless { it == CrdtValue.Null }?.let { format(row.dataset, field.column, it) }
            val empty = after.isBlank() && before.isNullOrBlank()
            (label(field.column) to (before?.let { "$it → $after" } ?: after)).takeUnless { empty || field.before == field.after }
        }

    /** "Snoozed target for Groceries in December 2026"; null for other records or a category no longer known. */
    @Composable
    private fun snoozeTitle(row: RowChange): String? {
        if (row.dataset != TargetSnooze.TYPE) return null
        val category = names[TargetSnooze.categoryOf(row.row)] ?: return null
        val month =
            (
                row.fields.firstOrNull { it.column == MONTH_FIELD }?.let {
                    text(
                        it.after,
                    )
                } ?: row.current[MONTH_FIELD]
            )?.let(::monthWords)
        return if (row.deleted || month == null) {
            stringResource(Res.string.sync_history_target_unsnoozed, category)
        } else {
            stringResource(Res.string.sync_history_target_snoozed, category, month)
        }
    }

    @Composable
    private fun changedFrom(
        row: RowChange,
        field: FieldChange,
        subject: String?,
        owner: String?,
    ): String {
        val kind = noun(row.dataset).replaceFirstChar(Char::uppercaseChar)
        val label = label(field.column)
        val before = format(row.dataset, field.column, field.before)
        val after = format(row.dataset, field.column, field.after)
        return when {
            subject != null -> {
                stringResource(Res.string.sync_history_extension_changed_from, kind, subject, label.lowercase(), before, after)
            }

            owner != null -> {
                stringResource(Res.string.sync_history_extension_changed_for, label, owner, before, after)
            }

            else -> {
                stringResource(Res.string.sync_history_extension_changed_from_a, kind, label.lowercase(), before, after)
            }
        }
    }

    @Composable
    private fun changedFields(
        fields: List<FieldChange>,
        subject: String,
    ): String {
        val labels = fields.map { label(it.column).lowercase() }.distinct()
        val changed =
            when (labels.size) {
                0, 1 -> labels.firstOrNull().orEmpty()
                2 -> stringResource(Res.string.sync_conflict_fields_pair, labels[0], labels[1])
                else -> stringResource(Res.string.sync_history_fields_list_more, labels[0], labels[1])
            }
        return stringResource(Res.string.sync_history_changed_on, changed, subject)
    }

    @Composable
    private fun noun(
        recordType: String,
        count: Int = 1,
    ): String = pluralStringResource(extensionNoun(recordType), count)

    /** The record's name, from the record as it is now or, once deleted, from the change itself. */
    private fun subject(row: RowChange): String? {
        val key = NAME_FIELDS.firstOrNull { row.current[it] != null || row.fields.any { field -> field.column == it } }
        val named =
            key?.let { field ->
                row.current[field] ?: row.fields.firstOrNull { it.column == field }?.let { text(it.after) ?: text(it.before) }
            }
        return named?.takeIf { it.isNotBlank() }?.let(state.conflictPrivacy::name)
    }

    @Composable
    private fun format(
        dataset: String,
        field: String,
        value: CrdtValue?,
    ): String {
        if (value == null || value == CrdtValue.Null) return stringResource(Res.string.sync_value_none)
        if (value is CrdtValue.Number) return yesNo(value.value == 1.0)
        return formatJson(dataset, field, (value as? CrdtValue.Text)?.let { runCatching { Json.parseToJsonElement(it.value) }.getOrNull() })
    }

    @Composable
    private fun formatJson(
        dataset: String,
        field: String,
        json: JsonElement?,
    ): String {
        val primitive = json as? JsonPrimitive
        val numberText = primitive?.longOrNull?.let { numberText(field, it, state) }
        val flag = primitive?.booleanOrNull
        val valueLabel = primitive?.takeIf { it.isString }?.let { extensionValueLabel(field, it.content) }
        return when {
            flag != null -> {
                yesNo(flag)
            }

            numberText != null -> {
                numberText
            }

            valueLabel != null -> {
                stringResource(valueLabel)
            }

            primitive != null && primitive.isString -> {
                readable(dataset, field, primitive.content)
            }

            primitive != null -> {
                primitive.content
            }

            json is JsonArray && json.all { it is JsonPrimitive } -> {
                json.joinToString(", ") {
                    (it as JsonPrimitive).let { item ->
                        if (item.isString) readable(dataset, field, item.content) else item.content
                    }
                }
            }

            else -> {
                stringResource(Res.string.sync_history_value_details)
            }
        }
    }

    /** An id as the name it stands for, and a date as the app shows dates. */
    private fun readable(
        dataset: String,
        field: String,
        content: String,
    ) = names[content]
        ?: content.takeUnless(ISO_DATE::matches)?.let { state.conflictPrivacy.value(dataset, field, it) }
        ?: formatLiveDate(content)

    private companion object {
        val NAME_FIELDS = listOf(NAME_FIELD, PAYEE_NAME_FIELD, "label", "title", "retailer")
    }
}

@Composable
private fun verb(rows: List<RowChange>): String =
    stringResource(
        when {
            rows.all { it.isCreated() } -> Res.string.sync_history_verb_added
            rows.all { it.deleted } -> Res.string.sync_history_verb_deleted
            else -> Res.string.sync_history_verb_changed
        },
    )

@Composable
private fun label(field: String): String = extensionFieldLabel(field)?.let { stringResource(it) } ?: extensionFieldWords(field)

@Composable
private fun yesNo(value: Boolean): String = stringResource(if (value) Res.string.sync_history_yes else Res.string.sync_history_no)

private fun simple(value: CrdtValue?) =
    (value as? CrdtValue.Text)?.let { runCatching { Json.parseToJsonElement(it.value) is JsonPrimitive }.getOrNull() } == true

private fun text(value: CrdtValue?): String? =
    (value as? CrdtValue.Text)?.let { runCatching { (Json.parseToJsonElement(it.value) as? JsonPrimitive)?.contentOrNull }.getOrNull() }

private fun visible(row: RowChange) = row.fields.filter { it.column !in HIDDEN_FIELDS }

private val HIDDEN_FIELDS = setOf(TOMBSTONE_FIELD, PRIVATE)

/** An amount or a rate as the app shows it, by the field's suffix; null for other numbers. */
private fun numberText(
    field: String,
    number: Long,
    state: AppState,
): String? =
    when {
        field.endsWith("Minor") -> state.maskedCurrency(number)
        field.endsWith("BasisPoints") -> formatRateBasisPoints(number.toInt())
        else -> null
    }

/** The account a record without a name of its own belongs to, such as a debt's. */
private fun owner(row: RowChange): String? =
    row.current[ACCOUNT_ID_FIELD] ?: row.fields.firstOrNull { it.column == ACCOUNT_ID_FIELD }?.let { text(it.after) ?: text(it.before) }

/** A record the change set brought into being: its deletion flag went from unset to live. */
internal fun RowChange.isCreated(): Boolean =
    fields.any { it.column == TOMBSTONE_FIELD && it.before == CrdtValue.Null && it.after == CrdtValue.Number(0.0) } ||
        (fields.none { it.column == TOMBSTONE_FIELD } && fields.all { it.before == CrdtValue.Null })

private fun RowChange.isRestored(): Boolean =
    fields.any { it.column == TOMBSTONE_FIELD && it.before == CrdtValue.Number(1.0) && it.after == CrdtValue.Number(0.0) }

/** A "yyyy-MM" month written out, such as “December 2026”. */
private fun monthWords(month: String): String? {
    val parts = month.split('-').mapNotNull(String::toIntOrNull)
    return if (parts.size == 2 && parts[1] in 1..MONTHS_PER_YEAR) formatMonth(parts[0], parts[1]) else null
}
