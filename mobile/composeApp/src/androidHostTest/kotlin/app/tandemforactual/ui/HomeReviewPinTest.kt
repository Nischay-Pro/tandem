package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.HomeEntry
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.HomePlan
import app.tandemforactual.ui.feature.home.pinReviewInbox
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeReviewPinTest {
    @Test
    fun takesTheReviewInboxOutOfTheArrangedModules() {
        val plan =
            HomePlan(
                listOf(HomeEntry.Ready(HomeModule.ACCOUNTS), HomeEntry.Ready(HomeModule.REVIEW_INBOX)),
                listOf(HomeEntry.Ready(HomeModule.REVIEW_INBOX), HomeEntry.Ready(HomeModule.RECENT_ACTIVITY)),
            )
        assertEquals(
            HomePlan(listOf(HomeEntry.Ready(HomeModule.ACCOUNTS), HomeEntry.Ready(HomeModule.RECENT_ACTIVITY)), emptyList()),
            pinReviewInbox(plan),
        )
    }

    @Test
    fun theReviewInboxComingOrGoingLeavesTheOtherCardsInPlace() {
        val withReview =
            HomePlan(
                ready(HomeModule.REVIEW_INBOX, HomeModule.ACCOUNTS, HomeModule.RECENT_ACTIVITY),
                ready(HomeModule.MONTH_SUMMARY, HomeModule.SAFE_TO_SPEND),
            )
        val withoutReview =
            HomePlan(ready(HomeModule.ACCOUNTS, HomeModule.RECENT_ACTIVITY, HomeModule.MONTH_SUMMARY), ready(HomeModule.SAFE_TO_SPEND))
        assertEquals(withoutReview, pinReviewInbox(withReview))
        assertEquals(withoutReview, pinReviewInbox(withoutReview))
    }

    private fun ready(vararg modules: HomeModule) = modules.map { HomeEntry.Ready(it) }
}
