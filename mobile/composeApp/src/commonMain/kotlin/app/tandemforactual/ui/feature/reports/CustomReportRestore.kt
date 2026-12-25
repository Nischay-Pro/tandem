@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.ui.FormSnapshotEffect
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_changed_elsewhere
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal const val CUSTOM_REPORT_FORM = "custom-report"

/** The report being edited when the system ended the app: the report as opened and as edited. */
internal class RestoredReport(
    val id: String,
    val base: CustomReport,
    val draft: CustomReport,
) {
    companion object {
        fun decode(saved: List<Any?>): RestoredReport? =
            readSaved(saved) {
                val id = string()
                val base = reportOf(id, string())
                val draft = reportOf(id, string())
                if (base != null && draft != null) RestoredReport(id, base, draft) else null
            }

        private fun reportOf(
            id: String,
            json: String,
        ): CustomReport? {
            val body =
                try {
                    Json.parseToJsonElement(json) as? JsonObject
                } catch (_: SerializationException) {
                    null
                }
            return body?.let { CustomReport.fromJson(id, it) }
        }
    }
}

private fun CustomReport.asSaved(): CustomReport = CustomReport.fromJson(id, toJson())

/** The draft to start from: the restored edit while the report is as it was when opened, else [baseline]. */
internal fun RestoredReport?.draftOr(
    selectedId: String,
    saved: CustomReport?,
    baseline: CustomReport,
): CustomReport = this?.takeIf { it.id == selectedId && it.base == (saved ?: baseline).asSaved() }?.draft ?: baseline

/** Whether a restored edit belongs to this report but the report changed on another device meanwhile. */
internal fun RestoredReport?.changedElsewhere(
    selectedId: String,
    saved: CustomReport?,
): Boolean = this != null && saved != null && id == selectedId && base != saved.asSaved()

/** Keeps an edited report for the system to restore, and tells when a restored edit was dropped for a changed report. */
@Composable
internal fun CustomReportRestoreEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: CustomReport,
    baseline: CustomReport,
    dropped: Boolean,
) {
    FormSnapshotEffect(state, CUSTOM_REPORT_FORM) {
        if (draft == baseline) null else listOf(draft.id, baseline.toJson().toString(), draft.toJson().toString())
    }
    LaunchedEffect(dropped) {
        if (dropped) {
            mobileSession.feedback.setBudgetActionMessage(uiText(Res.string.form_changed_elsewhere), InlineMessageKind.INFO)
        }
    }
}
