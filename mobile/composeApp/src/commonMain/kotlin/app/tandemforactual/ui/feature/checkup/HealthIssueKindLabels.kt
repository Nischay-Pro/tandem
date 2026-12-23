package app.tandemforactual.ui.feature.checkup

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.checkup_issue_duplicates
import app.tandemforactual.ui.generated.resources.checkup_issue_duplicates_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_future_dated
import app.tandemforactual.ui.generated.resources.checkup_issue_future_dated_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_missing_payee
import app.tandemforactual.ui.generated.resources.checkup_issue_missing_payee_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_not_reconciled
import app.tandemforactual.ui.generated.resources.checkup_issue_not_reconciled_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_old_uncleared
import app.tandemforactual.ui.generated.resources.checkup_issue_old_uncleared_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_uncategorized
import app.tandemforactual.ui.generated.resources.checkup_issue_uncategorized_detail
import app.tandemforactual.ui.generated.resources.checkup_issue_unused_payees
import app.tandemforactual.ui.generated.resources.checkup_issue_unused_payees_detail
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.UserX
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

internal fun HealthIssueKind.icon(): ImageVector =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> ConceptIcons.category
        HealthIssueKind.POSSIBLE_DUPLICATES -> Lucide.Copy
        HealthIssueKind.FUTURE_DATED -> Lucide.CalendarClock
        HealthIssueKind.OLD_UNCLEARED -> Lucide.CircleDashed
        HealthIssueKind.NOT_RECONCILED -> Lucide.Scale
        HealthIssueKind.MISSING_PAYEE -> Lucide.UserX
        HealthIssueKind.UNUSED_PAYEES -> ConceptIcons.payee
    }

internal fun HealthIssueKind.title(): PluralStringResource =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> Res.plurals.checkup_issue_uncategorized
        HealthIssueKind.POSSIBLE_DUPLICATES -> Res.plurals.checkup_issue_duplicates
        HealthIssueKind.FUTURE_DATED -> Res.plurals.checkup_issue_future_dated
        HealthIssueKind.OLD_UNCLEARED -> Res.plurals.checkup_issue_old_uncleared
        HealthIssueKind.NOT_RECONCILED -> Res.plurals.checkup_issue_not_reconciled
        HealthIssueKind.MISSING_PAYEE -> Res.plurals.checkup_issue_missing_payee
        HealthIssueKind.UNUSED_PAYEES -> Res.plurals.checkup_issue_unused_payees
    }

internal fun HealthIssueKind.detail(): StringResource =
    when (this) {
        HealthIssueKind.UNCATEGORIZED -> Res.string.checkup_issue_uncategorized_detail
        HealthIssueKind.POSSIBLE_DUPLICATES -> Res.string.checkup_issue_duplicates_detail
        HealthIssueKind.FUTURE_DATED -> Res.string.checkup_issue_future_dated_detail
        HealthIssueKind.OLD_UNCLEARED -> Res.string.checkup_issue_old_uncleared_detail
        HealthIssueKind.NOT_RECONCILED -> Res.string.checkup_issue_not_reconciled_detail
        HealthIssueKind.MISSING_PAYEE -> Res.string.checkup_issue_missing_payee_detail
        HealthIssueKind.UNUSED_PAYEES -> Res.string.checkup_issue_unused_payees_detail
    }
