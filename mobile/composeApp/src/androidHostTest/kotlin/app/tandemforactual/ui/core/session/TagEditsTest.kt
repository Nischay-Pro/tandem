package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.TagDraft
import app.tandemforactual.ui.core.session.budget.createBudgetTag
import app.tandemforactual.ui.core.session.budget.deleteBudgetTag
import app.tandemforactual.ui.core.session.budget.discoverBudgetTags
import app.tandemforactual.ui.core.session.budget.saveBudgetTag
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_action_sign_in_first
import app.tandemforactual.ui.generated.resources.session_tag_name_invalid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagEditsTest {
    @Test
    fun tagNamesAreCheckedBeforeSendingAndEditsNeedSignIn() =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.TAGS, 1))
                val edits = session.budgetEdits
                for (name in listOf(" ", "two words", "a#b", "##food")) {
                    assertFalse(edits.createBudgetTag("budget-1", TagDraft(name, null, ""), null))
                    assertEquals(uiText(Res.string.session_tag_name_invalid), session.budgetActionMessage)
                    assertFalse(edits.saveBudgetTag("budget-1", "tag-1", TagDraft(name, null, ""), null))
                }
                val signIn = uiText(Res.string.session_budget_action_sign_in_first)
                assertFalse(edits.createBudgetTag("budget-1", TagDraft("#food", "#690CB0", "Meals"), null))
                assertEquals(signIn, session.budgetActionMessage)
                assertFalse(edits.saveBudgetTag("budget-1", "tag-1", TagDraft("food", null, "", hidden = true), null))
                assertFalse(edits.deleteBudgetTag("budget-1", "tag-1", null))
                assertFalse(edits.discoverBudgetTags("budget-1", null))
                assertEquals(signIn, session.budgetActionMessage)
            } finally {
                database.close()
            }
        }
}
