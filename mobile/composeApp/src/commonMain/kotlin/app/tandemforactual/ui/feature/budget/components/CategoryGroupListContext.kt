package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState

/** What the category group list sections need from the screen. */
internal class CategoryGroupListContext(
    val state: AppState,
    val navigation: AppNavigation,
    val mobileSession: TandemMobileSession,
    val screen: CategoryGroupScreenState,
    val reorder: CategoryGroupReorder,
    val isLiveBudget: Boolean,
    val isTrackingBudget: Boolean,
)
