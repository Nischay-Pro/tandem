package app.tandemforactual.wear

import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import app.tandemforactual.watch.HIDDEN_AMOUNT
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchCategory
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.complications.WatchComplications
import app.tandemforactual.wear.data.Headline
import app.tandemforactual.wear.data.WatchText
import app.tandemforactual.wear.tiles.leftToSpendLayout
import app.tandemforactual.wear.tiles.nextBillLayout
import java.time.Instant
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WatchSurfacesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val res = context.resources
    private val device =
        DeviceParametersBuilders.DeviceParameters
            .Builder()
            .setScreenWidthDp(192)
            .setScreenHeightDp(192)
            .setScreenDensity(2f)
            .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND)
            .setDevicePlatform(DeviceParametersBuilders.DEVICE_PLATFORM_WEAR_OS)
            .build()

    private fun summary(state: WatchState = WatchState.VISIBLE) =
        WatchSummary(
            version = WatchSummary.VERSION,
            state = state,
            budgetName = "Home",
            sentAtEpochMs = 0,
            toBudgetMinor = 7_500,
            leftToSpendMinor = 123_456,
            categories =
                listOf(
                    WatchCategory("food", "Groceries", budgetedMinor = 40_000, spentMinor = 30_000, leftMinor = 10_000),
                    WatchCategory("fun", "Fun", budgetedMinor = 5_000, spentMinor = 7_000, leftMinor = -2_000),
                ),
            bills = listOf(WatchBill("Internet", "2026-12-01", -6_000)),
        )

    @Test
    fun theLeftToSpendTileShowsTheAmountAndAnAddButton() {
        val texts = texts(leftToSpendLayout(context, device, summary()))

        assertTrue(texts.toString(), "$1234" in texts)
        assertTrue(texts.toString(), LEFT_TO_SPEND in texts)
        assertTrue(texts.toString(), "+ Add" in texts)
    }

    @Test
    fun theGlanceSplitsWhatIsLeftOverTheDaysLeft() {
        assertEquals("$93.62 a day · 9 days left", WatchText.perDay(res, summary().copy(perDayMinor = 9_362, daysLeft = 9)))
        assertEquals("$10.00 for today", WatchText.perDay(res, summary().copy(perDayMinor = 1_000, daysLeft = 1)))
        assertNull(WatchText.perDay(res, summary(WatchState.AMOUNTS_HIDDEN).copy(perDayMinor = 1_000, daysLeft = 3)))
        assertNull(WatchText.perDay(res, summary()))
    }

    @Test
    fun theGlanceLeadsWithTheAmountADayUnlessThePhoneSaysOtherwise() {
        val split = summary().copy(perDayMinor = 9_362, daysLeft = 9)
        assertEquals(Headline(9_362, "A day · 9 days left", "$1,234.56 left this month", "A day"), WatchText.headline(res, split))
        assertEquals("Left for today", WatchText.headline(res, split.copy(daysLeft = 1)).label)
        assertEquals(
            Headline(123_456, LEFT_TO_SPEND, "$93.62 a day · 9 days left", LEFT_TO_SPEND, perDayFirst = false),
            WatchText.headline(res, split.copy(perDayFirst = false)),
        )
        val hidden = summary(WatchState.AMOUNTS_HIDDEN).copy(perDayMinor = 1, daysLeft = 3)
        assertEquals(LEFT_TO_SPEND, WatchText.headline(res, hidden).label)
    }

    @Test
    fun theTileAndComplicationLeadWithTheSameFigureAsTheGlance() {
        val split = summary().copy(perDayMinor = 9_362, daysLeft = 9)
        val tile = texts(leftToSpendLayout(context, device, split))
        assertTrue(tile.toString(), "A day" in tile && "$93" in tile)
        val monthTile = texts(leftToSpendLayout(context, device, split.copy(perDayFirst = false)))
        assertTrue(monthTile.toString(), LEFT_TO_SPEND in monthTile && "$1234" in monthTile)

        val complication = WatchComplications.leftToSpend(res, split, null, ComplicationType.SHORT_TEXT, null) as ShortTextComplicationData
        assertEquals("$93", text(complication))
        assertEquals("A day", shown(complication.title))
    }

    @Test
    fun theTileOffersAddOnlyOnceThePhoneAllowsIt() {
        assertFalse("+ Add" in texts(leftToSpendLayout(context, device, null)))
        assertFalse("+ Add" in texts(leftToSpendLayout(context, device, summary().copy(quickAdd = false))))
    }

    @Test
    fun tilesNeverShowHiddenOrLockedAmounts() {
        val hidden = texts(leftToSpendLayout(context, device, summary(WatchState.AMOUNTS_HIDDEN)))
        val locked = texts(leftToSpendLayout(context, device, summary(WatchState.LOCKED)))
        val bill = texts(nextBillLayout(context, device, summary(WatchState.AMOUNTS_HIDDEN)))

        assertTrue(hidden.toString(), HIDDEN_AMOUNT in hidden)
        assertFalse(hidden.toString(), hidden.any { "1,234" in it })
        assertTrue(locked.toString(), LOCKED in locked)
        assertFalse(locked.toString(), locked.any { "1,234" in it })
        assertTrue(bill.toString(), "Internet" in bill && HIDDEN_AMOUNT in bill)
        assertTrue(texts(leftToSpendLayout(context, device, null)).contains(NO_BUDGET))
    }

    @Test
    fun datesKeepTheOrderTheDeviceWritesThem() {
        assertEquals("Dec 2", WatchText.billDate("2026-12-02", Locale.US, weekday = false))
        assertEquals("2 Dec", WatchText.billDate("2026-12-02", Locale.UK, weekday = false))
        assertEquals("Wed, Dec 2", WatchText.billDate("2026-12-02", Locale.US))
        assertEquals("soon", WatchText.billDate("soon", Locale.US))
    }

    @Test
    fun theNextBillTileNamesTheBill() {
        val texts = texts(nextBillLayout(context, device, summary()))

        assertTrue(texts.toString(), "Internet" in texts && "$60.00" in texts)
    }

    @Test
    fun complicationsFollowTheChosenCategory() {
        val whole = leftToSpend(null, ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        val overspent = leftToSpend("fun", ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        val ranged = leftToSpend(null, ComplicationType.RANGED_VALUE) as RangedValueComplicationData

        assertEquals("$1234", text(whole))
        assertEquals("Left", shown(whole.title))
        assertEquals("Left to spend: $1234", shown(whole.contentDescription))
        assertEquals("−$20", text(overspent))
        assertEquals(10_000f, ranged.value)
        assertEquals(40_000f, ranged.max)
    }

    @Test
    fun complicationsHideAmountsTheWayTheAppDoes() {
        val hidden = toBudget(summary(WatchState.AMOUNTS_HIDDEN)) as ShortTextComplicationData
        val locked = toBudget(locked()) as ShortTextComplicationData

        assertEquals(HIDDEN_AMOUNT, text(hidden))
        assertEquals("Locked", text(locked))
        assertTrue(toBudget(null) is NoDataComplicationData)
    }

    @Test
    fun theNextBillComplicationNamesTheBillAndHidesItsAmountTheWayTheAppDoes() {
        val short = WatchComplications.nextBill(res, summary(), ComplicationType.SHORT_TEXT, null) as ShortTextComplicationData
        val long = WatchComplications.nextBill(res, summary(), ComplicationType.LONG_TEXT, null) as LongTextComplicationData
        val hidden = WatchComplications.nextBill(res, summary(WatchState.AMOUNTS_HIDDEN), ComplicationType.SHORT_TEXT, null)
        val locked = WatchComplications.nextBill(res, locked(), ComplicationType.SHORT_TEXT, null)
        val none = WatchComplications.nextBill(res, summary().copy(bills = emptyList()), ComplicationType.SHORT_TEXT, null)

        assertEquals("$60", text(short))
        assertEquals("Internet", shown(short.title))
        assertTrue(shown(long.text).startsWith("Internet · $60.00 · "))
        assertEquals(HIDDEN_AMOUNT, text(hidden as ShortTextComplicationData))
        assertEquals("Locked", text(locked as ShortTextComplicationData))
        assertEquals("Bills", shown(locked.title))
        assertEquals("None", text(none as ShortTextComplicationData))
        assertEquals("Next bill: None", shown(none.contentDescription))
        assertTrue(WatchComplications.nextBill(res, null, ComplicationType.SHORT_TEXT, null) is NoDataComplicationData)
    }

    @Test
    fun everyComplicationAnswersWithTheRequestedTypeOrNoData() {
        val summaries =
            listOf(
                null,
                summary(),
                summary(WatchState.AMOUNTS_HIDDEN),
                locked(),
                summary().copy(categories = emptyList(), bills = emptyList()),
            )
        for (type in ComplicationType.entries) {
            for (summary in summaries) {
                listOf(
                    WatchComplications.leftToSpend(res, summary, null, type, null),
                    WatchComplications.leftToSpend(res, summary, "fun", type, null),
                    WatchComplications.toBudget(res, summary, type, null),
                    WatchComplications.nextBill(res, summary, type, null),
                ).forEach { data -> assertTrue("$type for $summary gave ${data.type}", data.type in setOf(type, ComplicationType.NO_DATA)) }
            }
        }
    }

    @Test
    fun aLockedOrEmptySummaryStillAnswersEachSupportedType() {
        val ranged = WatchComplications.leftToSpend(res, locked(), null, ComplicationType.RANGED_VALUE, null) as RangedValueComplicationData
        val hidden = WatchComplications.leftToSpend(res, summary(WatchState.AMOUNTS_HIDDEN), null, ComplicationType.RANGED_VALUE, null)
        val lockedBill = WatchComplications.nextBill(res, locked(), ComplicationType.LONG_TEXT, null) as LongTextComplicationData
        val noBill = WatchComplications.nextBill(res, summary().copy(bills = emptyList()), ComplicationType.LONG_TEXT, null)
        val noCategories = summary().copy(categories = emptyList())

        assertEquals("Locked", shown(ranged.text))
        assertEquals(0f, ranged.value)
        assertEquals(HIDDEN_AMOUNT, shown((hidden as RangedValueComplicationData).text))
        assertEquals(0f, hidden.value)
        assertEquals("Next bill: Locked", shown(lockedBill.text))
        assertEquals("Next bill: None", shown((noBill as LongTextComplicationData).text))
        assertEquals("Next bill: None", shown(noBill.contentDescription))
        assertTrue(WatchComplications.leftToSpend(res, noCategories, null, ComplicationType.RANGED_VALUE, null) is NoDataComplicationData)
        assertTrue(WatchComplications.leftToSpend(res, summary(), null, ComplicationType.LONG_TEXT, null) is NoDataComplicationData)
        assertTrue(WatchComplications.nextBill(res, summary(), ComplicationType.RANGED_VALUE, null) is NoDataComplicationData)
        assertTrue(toBudget(summary(), ComplicationType.LONG_TEXT) is NoDataComplicationData)
        assertTrue(WatchComplications.leftToSpend(res, null, null, ComplicationType.RANGED_VALUE, null) is NoDataComplicationData)
    }

    private fun locked() = summary(WatchState.LOCKED).copy(categories = emptyList(), bills = emptyList())

    private fun toBudget(
        summary: WatchSummary?,
        type: ComplicationType = ComplicationType.SHORT_TEXT,
    ) = WatchComplications.toBudget(res, summary, type, null)

    private fun leftToSpend(
        categoryId: String?,
        type: ComplicationType,
    ) = WatchComplications.leftToSpend(res, summary(), categoryId, type, null)

    private fun shown(text: ComplicationText?) = text?.getTextAt(context.resources, Instant.now()).toString()

    private fun text(data: ShortTextComplicationData) = data.text.getTextAt(context.resources, Instant.now()).toString()

    private fun texts(element: LayoutElement): List<String> =
        when (element) {
            is LayoutElementBuilders.Text -> listOfNotNull(element.text?.value)
            is LayoutElementBuilders.Box -> element.contents.flatMap(::texts)
            is LayoutElementBuilders.Column -> element.contents.flatMap(::texts)
            is LayoutElementBuilders.Row -> element.contents.flatMap(::texts)
            else -> emptyList()
        }

    private companion object {
        const val LEFT_TO_SPEND = "Left to spend"
        const val LOCKED = "Locked · open Tandem on your phone"
        const val NO_BUDGET = "Open Tandem on your phone to choose a budget"
    }
}
