package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.module_net_worth
import app.tandemforactual.ui.generated.resources.reports_age_of_money
import app.tandemforactual.ui.generated.resources.reports_kind_budgeted_and_spent
import app.tandemforactual.ui.generated.resources.reports_kind_income_and_spending
import app.tandemforactual.ui.generated.resources.reports_kind_spending_by_category
import app.tandemforactual.ui.generated.resources.reports_kind_spending_over_time
import org.jetbrains.compose.resources.StringResource

internal enum class ReportKind(
    val title: StringResource,
) {
    SPENDING_BY_CATEGORY(Res.string.reports_kind_spending_by_category),
    SPENDING_OVER_TIME(Res.string.reports_kind_spending_over_time),
    INCOME_AND_SPENDING(Res.string.reports_kind_income_and_spending),
    BUDGETED_AND_SPENT(Res.string.reports_kind_budgeted_and_spent),
    NET_WORTH(Res.string.module_net_worth),
}

/** Cards on the Reports screen with one figure worked out from the whole budget rather than the chosen period. */
internal enum class ReportInsight(
    val title: StringResource,
) {
    AGE_OF_MONEY(Res.string.reports_age_of_money),
}

internal enum class ReportPeriodMode {
    MONTH,
    RANGE,
}
