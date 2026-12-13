package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.routes.aboutScreens
import app.tandemforactual.ui.app.routes.accountsScreens
import app.tandemforactual.ui.app.routes.activityScreens
import app.tandemforactual.ui.app.routes.bankingScreens
import app.tandemforactual.ui.app.routes.budgetScreens
import app.tandemforactual.ui.app.routes.checkupScreens
import app.tandemforactual.ui.app.routes.cryptoScreens
import app.tandemforactual.ui.app.routes.currencyScreens
import app.tandemforactual.ui.app.routes.exportScreens
import app.tandemforactual.ui.app.routes.homeScreens
import app.tandemforactual.ui.app.routes.householdScreens
import app.tandemforactual.ui.app.routes.insightsScreens
import app.tandemforactual.ui.app.routes.onboardingScreens
import app.tandemforactual.ui.app.routes.planningScreens
import app.tandemforactual.ui.app.routes.reimbursementsScreens
import app.tandemforactual.ui.app.routes.reportsScreens
import app.tandemforactual.ui.app.routes.residenceScreens
import app.tandemforactual.ui.app.routes.retailOrdersScreens
import app.tandemforactual.ui.app.routes.retirementScreens
import app.tandemforactual.ui.app.routes.reviewScreens
import app.tandemforactual.ui.app.routes.rulesScreens
import app.tandemforactual.ui.app.routes.schedulesScreens
import app.tandemforactual.ui.app.routes.selectorScreens
import app.tandemforactual.ui.app.routes.settingsScreens
import app.tandemforactual.ui.app.routes.sharedBillsScreens
import app.tandemforactual.ui.app.routes.syncScreens
import app.tandemforactual.ui.app.routes.tagsScreens
import app.tandemforactual.ui.app.routes.transactionsScreens
import app.tandemforactual.ui.core.state.AppRoute

/** Every route's screen, gathered from the per-feature route files in `app/routes`. */
internal val screenRoutes: List<Map<AppRoute, @Composable (ScreenContext) -> Unit>> =
    listOf(
        aboutScreens,
        accountsScreens,
        activityScreens,
        bankingScreens,
        budgetScreens,
        checkupScreens,
        cryptoScreens,
        currencyScreens,
        exportScreens,
        homeScreens,
        householdScreens,
        insightsScreens,
        onboardingScreens,
        planningScreens,
        reimbursementsScreens,
        reviewScreens,
        sharedBillsScreens,
        reportsScreens,
        retirementScreens,
        residenceScreens,
        retailOrdersScreens,
        rulesScreens,
        schedulesScreens,
        selectorScreens,
        settingsScreens,
        syncScreens,
        tagsScreens,
        transactionsScreens,
    )

internal val screenRegistry: Map<AppRoute, @Composable (ScreenContext) -> Unit> = screenRoutes.fold(emptyMap()) { all, next -> all + next }
