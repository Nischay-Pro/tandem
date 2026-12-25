package app.tandemforactual.ui.core.navigation

import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_account
import app.tandemforactual.ui.generated.resources.currency_rate_title

internal fun openGeneralActivitySearch(
    state: AppState,
    navigation: AppNavigation,
) {
    state.activitySearchQuery = ""
    state.activitySearchFocusRequest += 1
    state.activitySearchFilters = emptyList()
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}

internal fun openAccountActivity(
    state: AppState,
    navigation: AppNavigation,
    accountId: String,
    accountName: String,
    dates: Pair<String, String>? = null,
) {
    state.activitySearchQuery = ""
    state.activitySearchResultCache = null
    val account =
        ActivitySearchFilter(
            ActivitySearchField.ACCOUNT,
            accountId.ifBlank { accountName },
            uiText(Res.string.activity_search_account, named(accountName)),
        )
    val range =
        dates?.let { (from, to) ->
            ActivitySearchFilter(ActivitySearchField.DATE_RANGE, "$from..$to", uiText(Res.string.currency_rate_title, from, to))
        }
    state.activitySearchFilters = listOfNotNull(account, range)
    navigation.open(AppRoute.ACTIVITY_SEARCH)
}
