package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RowBleedTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rowsInASheetLineUpWithItsFields() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(400.dp)) {
                    SheetCard {
                        Box(Modifier.fillMaxWidth().height(52.dp).testTag("field"))
                        ToggleRow("Income group", checked = false, leadingIcon = Lucide.Folder, onChange = {})
                        ListRow("Icon", "Automatic", leading = RowLeading.Icon(Lucide.Folder), onClick = {})
                    }
                }
            }
        }

        val field = composeTestRule.onNodeWithTag("field").getUnclippedBoundsInRoot()
        val title = composeTestRule.onNodeWithText("Icon", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(field.left + TandemLayout.listRowLeadingSize + TandemLayout.listRowGap, title.left)
    }

    @Test
    fun rowsFillingACardKeepTheirOwnWidth() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(*rowsAmongFields) {
                    Column(Modifier.width(300.dp).padding(16.dp)) {
                        SurfaceCard(Modifier.testTag("card")) {
                            ListRow("Icon", leading = RowLeading.None)
                        }
                    }
                }
            }
        }

        val card = composeTestRule.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val title = composeTestRule.onNodeWithText("Icon", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(card.left + TandemLayout.listRowHorizontalInset, title.left)
    }

    @Test
    fun noInsetLeavesTheModifierAlone() {
        assertSame(Modifier, Modifier.bleedHorizontally(0.dp))
    }
}
