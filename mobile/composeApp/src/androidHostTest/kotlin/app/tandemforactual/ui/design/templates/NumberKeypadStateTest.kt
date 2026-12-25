package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.canonicalNumber
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_number_decimals
import app.tandemforactual.ui.generated.resources.templates_number_too_large
import app.tandemforactual.ui.generated.resources.templates_paste_refused
import app.tandemforactual.ui.generated.resources.templates_paste_use_decimal_mark
import app.tandemforactual.ui.generated.resources.transactions_amount_below_zero
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NumberKeypadStateTest {
    private val separators = DecimalSeparators(decimal = '.', grouping = ',')

    private class Field(
        val keypad: NumberKeypadState,
        val id: String,
        val spec: NumberFieldSpec,
        var value: String? = null,
        val top: Float = 0f,
        val left: Float = 0f,
        val separators: DecimalSeparators = DecimalSeparators(decimal = '.', grouping = ','),
    ) {
        var writes = 0

        init {
            register()
        }

        fun register(): Unit =
            keypad.register(
                id,
                NumberClient(
                    spec,
                    value,
                    separators,
                    {
                        value = it
                        writes++
                        register()
                    },
                    { left },
                ) { top },
            )

        fun keys(): AmountKeypadActions {
            keypad.open(id)
            return keypad.actionsFor(keypad.active!!)
        }
    }

    private fun field(
        spec: NumberFieldSpec,
        value: String? = null,
        keypad: NumberKeypadState = NumberKeypadState(),
    ) = Field(keypad, "f", spec, value)

    private fun AmountKeypadActions.type(vararg keys: Char) = keys.forEach { if (it == '.') onDecimal?.invoke() else onDigit(it - '0') }

    @Test
    fun percentDigitsAreWhatTheySay() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, integerDigits = 3, unit = "%"))
        val keys = field.keys()
        keys.type('5')
        assertEquals("5", field.value)
        keys.type('.', '2', '5')
        assertEquals("5.25", field.value)
        keys.type('9')
        assertEquals("5.25", field.value)
        assertFalse(keys.calculates)
    }

    @Test
    fun emptyAndZeroAreDifferentForEveryKind() {
        NumberKind.entries.forEach { kind ->
            val field = field(NumberFieldSpec(kind, fractionDigits = if (kind == NumberKind.WHOLE) 0 else 2))
            val keys = field.keys()
            keys.type('0')
            assertEquals("0", field.value, "$kind typed zero")
            keys.onDelete()
            assertNull(field.value, "$kind emptied")
        }
    }

    @Test
    fun openingAndLeavingWritesNothing() {
        NumberKind.entries.forEach { kind ->
            val field = field(NumberFieldSpec(kind, fractionDigits = if (kind == NumberKind.WHOLE) 0 else 3), "12.3456789")
            field.keys().onDone()
            assertEquals("12.3456789", field.value)
            assertEquals(0, field.writes, "$kind")
        }
    }

    @Test
    fun aSelectedValueIsReplacedByTheFirstDigit() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4), "5.25")
        val keys = field.keys()
        keys.type('7')
        assertEquals("7", field.value)
        keys.type('1')
        assertEquals("71", field.value)
    }

    @Test
    fun wholeNumbersHaveNoPointAndNoSums() {
        val field = field(NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0, grouped = false))
        val keys = field.keys()
        assertNull(keys.onDecimal)
        assertFalse(keys.calculates)
        keys.type('2', '0', '2', '6')
        assertEquals("2026", field.value)
    }

    @Test
    fun aCryptoAmountHoldsEighteenDecimalsExactly() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 18))
        val keys = field.keys()
        keys.type('1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '1', '2', '3', '4', '5', '.')
        "123456789012345678".forEach { keys.onDigit(it - '0') }
        assertEquals("123456789012345.123456789012345678", field.value)
    }

    @Test
    fun onlyFieldsThatTakeNegativesGetASignKey() {
        assertNull(field(NumberFieldSpec(NumberKind.DECIMAL, 2)).keys().onSign)
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, 2, negative = true))
        val keys = field.keys()
        keys.type('5')
        keys.onSign?.invoke()
        assertEquals("-5", field.value)
        keys.onSign?.invoke()
        assertEquals("5", field.value)
    }

    @Test
    fun moneyDigitsAreMinorUnitsAndADotMakesDecimals() {
        val spec = NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2)
        val cents = field(spec)
        cents.keys().type('1', '2', '5')
        assertEquals("1.25", cents.value)
        val decimals = field(spec)
        decimals.keys().type('1', '2', '.', '5')
        assertEquals("12.5", decimals.value)
        val yen = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 0))
        val yenKeys = yen.keys()
        assertNull(yenKeys.onDecimal)
        yenKeys.type('1', '5', '0', '0')
        assertEquals("1500", yen.value)
    }

    @Test
    fun moneyTakesSumsAndEmptiesWhenDeleted() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2))
        val keys = field.keys()
        keys.type('1', '0', '0')
        keys.onOperator("+")
        keys.type('2', '5', '0')
        keys.onEquals()
        assertEquals("3.5", field.value)
        assertTrue(keys.calculates)
        keys.onClear?.invoke()
        assertNull(field.value)
    }

    @Test
    fun nextWalksDownTheFieldsAndClosesAfterTheLast() {
        val keypad = NumberKeypadState()
        val spec = NumberFieldSpec(NumberKind.WHOLE, 0)
        val first = Field(keypad, "a", spec, top = 10f)
        val second = Field(keypad, "b", spec, top = 20f)
        keypad.open("a")
        assertTrue(keypad.hasNext)
        keypad.next()
        assertEquals("b", keypad.activeId)
        assertFalse(keypad.hasNext)
        keypad.next()
        assertNull(keypad.activeId)
        assertEquals(0, first.writes + second.writes)
    }

    @Test
    fun pastingReadsTheBudgetsFormatAndRefusesTheRest() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 8))
        field.keys()
        field.keypad.paste("f", "1,234.5")
        assertEquals("1234.5", field.value)
        field.keypad.paste("f", "1.234,5")
        assertEquals("1234.5", field.value)
        assertNotNull(field.keypad.message)
    }

    @Test
    fun aLargestValueRefusesWhatWouldPassIt() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, largestUnits = 10_000L))
        val keys = field.keys()
        keys.type('1', '0', '0')
        keys.type('1')
        assertEquals("100", field.value)
        assertNotNull(field.keypad.message)
    }

    @Test
    fun aFieldOnlyEverReceivesCanonicalTextWhileTheDraftKeepsWhatIsTyped() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4))
        val keys = field.keys()
        keys.type('0', '.', '0', '0')
        assertEquals("0", field.value)
        assertEquals("0.00", field.keypad.shown("f", field.value))
        keys.type('5')
        assertEquals("0.005", field.value)
        repeat(4) { keys.onDelete() }
        assertEquals("0", field.value)
        keys.onDelete()
        assertNull(field.value)
        keys.type('5', '.')
        assertEquals("5", field.value)
        assertEquals("5.", field.keypad.shown("f", field.value))
    }

    @Test
    fun aDraftSurvivesSavingTheKeypadSoTheNextDigitFollowsIt() {
        val first = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4))
        first.keys().type('5', '.')
        val saved = with(NumberKeypadState.Saver) { SaverScope { true }.save(first.keypad) }

        val restored = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4), "5", NumberKeypadState.Saver.restore(saved!!)!!)
        assertEquals("5.", restored.keypad.shown("f", restored.value))
        restored.keys().type('1')

        assertEquals("5.1", restored.value)
    }

    @Test
    fun aDraftForADifferentValueIsIgnored() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, fractionDigits = 4))
        field.keys().type('5', '.')

        assertEquals("5.", field.keypad.shown("f", "5"))
        assertEquals("7", field.keypad.shown("f", "7"))
        assertEquals("5.0", field.keypad.shown("f", "5.0"))
        assertNull(field.keypad.shown("f", null))
    }

    @Test
    fun theSignKeyOnAnEmptyFieldStoresNothing() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, 2, negative = true))
        val keys = field.keys()
        keys.onSign?.invoke()
        keys.onSign?.invoke()
        assertNull(field.value)
        assertEquals(null, field.keypad.shown("f", field.value))
    }

    @Test
    fun aMoneyFieldStopsAtTheLargestAmountOfItsOwnCurrency() {
        val yen = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 0))
        val keys = yen.keys()
        "99999999".forEach { keys.onDigit(it - '0') }
        assertEquals("9999999", yen.value)
        assertNotNull(yen.keypad.money.amountEntryMessage)
        val dollars = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2))
        dollars.keys()
        dollars.keypad.paste("f", "99,999,999,999")
        assertNull(dollars.value)
        assertNotNull(dollars.keypad.message)
    }

    @Test
    fun aSumNeverLeavesANegativeInAFieldThatTakesNone() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2))
        val keys = field.keys()
        keys.onDigit(5)
        keys.onOperator("−")
        keys.onDigit(8)
        val typed = field.value
        keys.onEquals()

        assertEquals(typed, field.value)
        assertEquals(uiText(Res.string.transactions_amount_below_zero), field.keypad.money.amountEntryMessage)

        keys.onClear?.invoke()
        assertNull(field.keypad.money.amountEntryMessage)
    }

    @Test
    fun aSignedMoneyFieldHasASignKeyAndNoSums() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, fractionDigits = 2, negative = true))
        val keys = field.keys()
        assertFalse(keys.calculates)
        keys.type('1', '2', '5', '0')
        keys.onSign?.invoke()
        assertEquals("-12.5", field.value)
        keys.onDigit(1)
        assertEquals("-125.01", field.value)
        keys.onSign?.invoke()
        assertEquals("125.01", field.value)
    }

    @Test
    fun aWaitingSumIsFinishedByCommitAndByMovingOn() {
        val keypad = NumberKeypadState()
        val spec = NumberFieldSpec(NumberKind.MONEY, 2)
        val first = Field(keypad, "a", spec, top = 10f)
        val second = Field(keypad, "b", spec, top = 20f)
        keypad.open("a")
        val keys = keypad.actionsFor(keypad.active!!)
        keys.type('1', '5')
        keys.onOperator("+")
        keys.onDigit(2)
        assertTrue(keypad.sumWaiting)
        assertTrue(keypad.commit())
        assertEquals("0.17", first.value)
        keys.onOperator("+")
        keys.onDigit(3)
        keypad.open("b")
        assertEquals("0.2", first.value)
        assertEquals("b", keypad.activeId)
        assertNull(second.value)
    }

    @Test
    fun aSumThatCannotBeWorkedOutKeepsTheKeypadOpenWithItsMessage() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, 2))
        val keys = field.keys()
        keys.onDigit(5)
        keys.onOperator("÷")
        keys.onDigit(0)
        assertFalse(field.keypad.commit())
        field.keypad.close()
        assertEquals("f", field.keypad.activeId)
        assertNotNull(field.keypad.money.amountEntryMessage)
    }

    @Test
    fun aStoredValueWithMoreDecimalsThanTheCurrencyIsNotLostByOpeningOrSumming() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, 2), "1.234")
        val keys = field.keys()
        assertEquals(0, field.writes)
        assertEquals("1.234", numberDisplay("1.234", field.spec, separators))
        keys.onOperator("+")
        keys.onDigit(5)
        keys.onEquals()
        assertEquals("1.28", field.value)
    }

    @Test
    fun moneyIsShownWithEveryDecimalOfTheCurrency() {
        val spec = NumberFieldSpec(NumberKind.MONEY, 2)
        assertEquals("12.50", numberDisplay("12.5", spec, separators))
        assertEquals("1,000.00", numberDisplay("1000", spec, separators))
        assertEquals("1,000", numberDisplay("1000", NumberFieldSpec(NumberKind.MONEY, 0), separators))
        assertEquals("12.5", numberDisplay("12.5", NumberFieldSpec(NumberKind.DECIMAL, 2), separators))
    }

    @Test
    fun theDigitAfterAPasteStartsAtTheEndOfThePastedNumber() {
        val field = field(NumberFieldSpec(NumberKind.DECIMAL, 4), "9")
        val keys = field.keys()
        field.keypad.paste("f", "7.5")
        keys.onDigit(1)
        assertEquals("7.51", field.value)
        val money = field(NumberFieldSpec(NumberKind.MONEY, 2), "9")
        val moneyKeys = money.keys()
        money.keypad.paste("f", "7.5")
        moneyKeys.onDigit(1)
        assertEquals("7.51", money.value)
    }

    @Test
    fun aPercentPasteMayEndInThePercentSign() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, 2, unit = "%"))
        field.keys()
        field.keypad.paste("f", "5%")
        assertEquals("5", field.value)
        field.keypad.paste("f", " 7.5 %")
        assertEquals("7.5", field.value)
        val decimal = field(NumberFieldSpec(NumberKind.DECIMAL, 2))
        decimal.keys()
        decimal.keypad.paste("f", "5%")
        assertNull(decimal.value)
    }

    @Test
    fun aRateOrQuantityRefusesNumbersThatCouldBeReadWithAThousandTimesTheValue() {
        val dotComma = DecimalSeparators(decimal = ',', grouping = '.')
        listOf("1.234", "1,234.5").forEach { text ->
            val field = Field(NumberKeypadState(), "f", NumberFieldSpec(NumberKind.DECIMAL, 8), separators = dotComma)
            field.keys()
            field.keypad.paste("f", text)
            assertNull(field.value, text)
            assertNotNull(field.keypad.message, text)
        }
        val field = Field(NumberKeypadState(), "f", NumberFieldSpec(NumberKind.DECIMAL, 8), separators = dotComma)
        field.keys()
        field.keypad.paste("f", "1.234,5")
        assertEquals("1234.5", field.value)
        field.keypad.paste("f", "1,08")
        assertEquals("1.08", field.value)
        val money = Field(NumberKeypadState(), "f", NumberFieldSpec(NumberKind.MONEY, 2), separators = dotComma)
        money.keys()
        money.keypad.paste("f", "1.234")
        assertEquals("1234", money.value)
    }

    @Test
    fun nextGoesLeftToRightWithinARow() {
        val keypad = NumberKeypadState()
        val spec = NumberFieldSpec(NumberKind.WHOLE, 0)
        Field(keypad, "a", spec, top = 10f, left = 0f)
        Field(keypad, "b", spec, top = 10f, left = 200f)
        Field(keypad, "c", spec, top = 40f, left = 0f)
        keypad.open("a")
        keypad.next()
        assertEquals("b", keypad.activeId)
        keypad.next()
        assertEquals("c", keypad.activeId)
    }

    @Test
    fun aThreeDecimalCurrencyTypesTwoDecimalsAsAddTransactionDoes() {
        assertEquals(2, NumberFieldSpec(NumberKind.MONEY, 3).fractionDigits)
        assertEquals(0, NumberFieldSpec(NumberKind.MONEY, 0).fractionDigits)
        val field = field(NumberFieldSpec(NumberKind.MONEY, 3))
        val keys = field.keys()
        keys.type('1', '2', '3', '4')
        assertEquals("12.34", field.value)
    }

    @Test
    fun openingTheActiveFieldAgainKeepsAWaitingSum() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, 2))
        val keys = field.keys()
        keys.onDigit(5)
        keys.onOperator("+")
        field.keypad.open("f")
        assertTrue(field.keypad.sumWaiting)
    }

    @Test
    fun theKeypadSurvivesARotationWithItsWaitingSum() {
        val keypad = NumberKeypadState()
        val field = Field(keypad, "f", NumberFieldSpec(NumberKind.MONEY, 2))
        keypad.open("f")
        val keys = keypad.actionsFor(keypad.active!!)
        keys.onDigit(5)
        keys.onOperator("+")
        val saved = with(NumberKeypadState.Saver) { SaverScope { true }.save(keypad) }
        val restored = NumberKeypadState.Saver.restore(checkNotNull(saved))
        assertEquals("f", restored?.activeId)
        assertTrue(restored?.sumWaiting == true)
        assertEquals("0.05", field.value)
    }

    @Test
    fun whateverIsTypedANonMoneyFieldIsAlwaysCanonicalOrEmpty() {
        val specs =
            listOf(
                NumberFieldSpec(NumberKind.PERCENT, 2, 3, unit = "%"),
                NumberFieldSpec(NumberKind.DECIMAL, 18),
                NumberFieldSpec(NumberKind.WHOLE, 0, 4, grouped = false),
                NumberFieldSpec(NumberKind.DECIMAL, 6, negative = true),
                NumberFieldSpec(NumberKind.MONEY, 2),
                NumberFieldSpec(NumberKind.MONEY, 0, negative = true),
            )
        val random = kotlin.random.Random(3)
        specs.forEach { spec ->
            repeat(2_000) {
                val start =
                    if (random.nextInt(3) ==
                        0
                    ) {
                        listOf("5", "0", "12.5", "-3").random(random).takeIf { spec.negative || !it.startsWith("-") }
                    } else {
                        null
                    }
                val field = field(spec, start)
                val keys = field.keys()
                repeat(random.nextInt(1, 10)) {
                    when (val key = random.nextInt(0, 13)) {
                        in 0..9 -> keys.onDigit(key)
                        10 -> keys.onDecimal?.invoke()
                        11 -> keys.onDelete()
                        else -> keys.onSign?.invoke()
                    }
                    val stored = field.value
                    assertEquals(stored?.canonicalNumber(), stored, "${spec.kind}: '$stored'")
                    assertTrue(stored == null || !Regex("^-?0[0-9]").containsMatchIn(stored), "${spec.kind}: '$stored'")
                }
            }
        }
    }

    @Test
    fun noDecimalsMeansYenButHiddenDecimalsKeepTheirCents() {
        val yen = field(NumberFieldSpec(NumberKind.MONEY, 0))
        yen.keys().type('5')
        assertEquals("5", yen.value)
        val hidden = field(NumberFieldSpec(NumberKind.MONEY, 2))
        hidden.keys().type('5')
        assertEquals("0.05", hidden.value)
        val pastedYen = field(NumberFieldSpec(NumberKind.MONEY, 0))
        pastedYen.keys()
        pastedYen.keypad.paste("f", "5,825,453.68")
        assertEquals("5825453.68", pastedYen.value)
    }

    @Test
    fun aPasteOverTheLimitIsRefusedAndLeavesTheField() {
        val yen = field(NumberFieldSpec(NumberKind.MONEY, 0))
        yen.keys()
        yen.keypad.paste("f", "56,825,453.68")
        assertNull(yen.value)
        assertNotNull(yen.keypad.message)
    }

    @Test
    fun aWholeCurrencyKeepsCentsUntilTheyAreChanged() {
        val pasted = field(NumberFieldSpec(NumberKind.MONEY, 0))
        pasted.keys()
        pasted.keypad.paste("f", "12.34")
        assertEquals("12.34", pasted.value)
        pasted.keypad.close()
        assertEquals("12.34", pasted.value)

        val stored = field(NumberFieldSpec(NumberKind.MONEY, 0), "12.34")
        stored.keys()
        stored.keypad.close()
        assertEquals("12.34", stored.value)

        listOf(pasted, stored).forEach { field ->
            field.keys().type('5')
            assertEquals("5", field.value)
        }
        val typedAfterPaste = field(NumberFieldSpec(NumberKind.MONEY, 0))
        val pasteKeys = typedAfterPaste.keys()
        typedAfterPaste.keypad.paste("f", "12.34")
        pasteKeys.type('5')
        assertEquals("125", typedAfterPaste.value)
        val deleted = field(NumberFieldSpec(NumberKind.MONEY, 0), "12.34")
        deleted.keys().onDelete()
        assertEquals("1", deleted.value)
        val summed = field(NumberFieldSpec(NumberKind.MONEY, 0), "12.34")
        val sumKeys = summed.keys()
        sumKeys.onOperator("+")
        sumKeys.onDigit(1)
        sumKeys.onEquals()
        assertEquals("13", summed.value)
    }

    @Test
    fun saveWorksOutAWaitingSumFirstAndSavesNothingWhileItCannot() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, 2))
        val keys = field.keys()
        keys.type('1', '5')
        keys.onOperator("+")
        keys.onDigit(2)
        var saved: String? = "none"
        field.keypad.saving { saved = field.value }()
        assertEquals("0.17", saved)
        assertNull(field.keypad.activeId)

        val broken = field(NumberFieldSpec(NumberKind.MONEY, 2))
        val brokenKeys = broken.keys()
        brokenKeys.type('1', '5')
        brokenKeys.onOperator("÷")
        brokenKeys.onDigit(0)
        var calls = 0
        broken.keypad.saving { calls++ }()
        assertEquals(0, calls)
        assertEquals("f", broken.keypad.activeId)
    }

    @Test
    fun aFieldThatLeavesWhileADivisionByZeroWaitsGetsItsValueBack() {
        val field = field(NumberFieldSpec(NumberKind.MONEY, 2))
        val keys = field.keys()
        keys.type('1', '5')
        keys.onOperator("÷")
        keys.onDigit(0)
        assertNull(field.value)
        field.keypad.unregister("f")
        assertEquals("0.15", field.value)
        assertNull(field.keypad.activeId)
    }

    @Test
    fun aRefusedPasteSaysWhichMarkToUse() {
        val dotComma = DecimalSeparators(decimal = ',', grouping = '.')
        val field = Field(NumberKeypadState(), "f", NumberFieldSpec(NumberKind.DECIMAL, 8), separators = dotComma)
        field.keys()
        field.keypad.paste("f", "1.234")
        assertEquals(uiText(Res.string.templates_paste_use_decimal_mark, ","), field.keypad.message)
        field.keypad.paste("f", "abc")
        assertEquals(uiText(Res.string.templates_paste_refused), field.keypad.message)
    }

    @Test
    fun aDigitPastTheDecimalsSaysWhereTheFieldStops() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, integerDigits = 3, unit = "%"))
        val keys = field.keys()
        keys.type('5', '.', '2', '5', '5')
        assertEquals("5.25", field.value)
        assertEquals(pluralUiText(Res.plurals.templates_number_decimals, 2, 2), field.keypad.message)
        keys.type('1')
        assertEquals(pluralUiText(Res.plurals.templates_number_decimals, 2, 2), field.keypad.message)
        keys.onDelete()
        assertNull(field.keypad.message)
    }

    @Test
    fun aDigitPastTheWholeDigitsSaysTheNumberIsTooLarge() {
        val field = field(NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0, integerDigits = 2))
        val keys = field.keys()
        keys.type('1', '2', '3')
        assertEquals("12", field.value)
        assertEquals(uiText(Res.string.templates_number_too_large), field.keypad.message)
    }

    @Test
    fun aPastedRateWithTooManyDecimalsNamesTheLimitAndAnythingElseIsNotANumber() {
        val field = field(NumberFieldSpec(NumberKind.PERCENT, fractionDigits = 2, integerDigits = 3, unit = "%"))
        field.keys()
        field.keypad.paste("f", "5.255")
        assertNull(field.value)
        assertEquals(pluralUiText(Res.plurals.templates_number_decimals, 2, 2), field.keypad.message)
        field.keypad.paste("f", "five")
        assertEquals(uiText(Res.string.templates_paste_refused), field.keypad.message)
    }

    @Test
    fun aFieldLeavingAfterARotationDuringADivisionByZeroGetsItsOldValueBack() {
        val keypad = NumberKeypadState()
        val field = Field(keypad, "f", NumberFieldSpec(NumberKind.MONEY, 2), "50")
        keypad.open("f")
        val keys = keypad.actionsFor(keypad.active!!)
        keys.type('1', '5')
        keys.onOperator("÷")
        keys.onDigit(0)
        assertNull(field.value)
        assertTrue(keypad.sumWaiting, "sum waiting before saving")
        val saved = with(NumberKeypadState.Saver) { SaverScope { true }.save(keypad) }
        assertNotNull(saved, "saved")
        val restored = NumberKeypadState.Saver.restore(saved)
        assertNotNull(restored, "restored")
        assertEquals("f", restored.activeId, "active field restored")
        assertTrue(restored.sumWaiting, "sum waiting after restoring")
        val again = Field(restored, "f", NumberFieldSpec(NumberKind.MONEY, 2), field.value)
        restored.unregister("f")
        assertEquals("0.15", again.value)
    }
}
