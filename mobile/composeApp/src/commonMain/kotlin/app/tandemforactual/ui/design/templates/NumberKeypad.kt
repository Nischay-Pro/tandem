@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.NumberLimits
import app.tandemforactual.ui.core.format.PasteRules
import app.tandemforactual.ui.core.format.PastedNumber
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.WIDE_FRACTION_DIGITS
import app.tandemforactual.ui.core.format.WIDE_INTEGER_DIGITS
import app.tandemforactual.ui.core.format.canonicalNumber
import app.tandemforactual.ui.core.format.parsePastedNumber
import app.tandemforactual.ui.core.format.plainNumberToRoundedUnits
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.format.typedUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.core.format.withDigit
import app.tandemforactual.ui.core.format.withPoint
import app.tandemforactual.ui.core.format.withSignFlipped
import app.tandemforactual.ui.core.format.withoutLastCharacter
import app.tandemforactual.ui.design.inputs.AmountExpression
import app.tandemforactual.ui.design.inputs.AmountOperand
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_number_decimals
import app.tandemforactual.ui.generated.resources.templates_number_too_large
import app.tandemforactual.ui.generated.resources.templates_paste_refused
import app.tandemforactual.ui.generated.resources.templates_paste_use_decimal_mark
import kotlin.math.abs

/**
 * What a number is, chosen for every number field and never guessed.
 * - [MONEY]: digits are minor units until a "." makes the whole sum decimals; + − × ÷ work, except on a field that takes
 *   negatives, which has a sign key and no sums. Decimals are the currency's, and the largest value scales with them.
 * - [PERCENT]: digits are what they say, so 5 is 5 and 5.25 is 5.25; no sum keys. Show the % as the field's unit.
 * - [DECIMAL]: a plain decimal such as a rate or a quantity; the same rules as [PERCENT].
 * - [WHOLE]: a count such as days, months or years: no "." and no sum keys.
 */
internal enum class NumberKind { MONEY, PERCENT, DECIMAL, WHOLE }

/**
 * A number field's rules. [fractionDigits] is the currency's for [NumberKind.MONEY] and 0 for [NumberKind.WHOLE]. Actual
 * stores every amount in hundredths, so a money field types at most two decimals even in a three-decimal currency, as
 * Add transaction does. Two things that both show no decimals differ: a currency without decimals (yen) has
 * [fractionDigits] 0 and 5 means 5; "Hide decimal places" only hides them, the amounts keep their cents, so a screen passes
 * the currency's own digits (as Add transaction does) and 5 means 0.05. Pasted money always reads cents, as main does, and
 * a stored 12.34 in a yen field is kept whole until the person changes it. A money field's largest value is [largestUnits],
 * else the transaction maximum in its own units.
 */
internal class NumberFieldSpec(
    val kind: NumberKind,
    fractionDigits: Int,
    val integerDigits: Int = WIDE_INTEGER_DIGITS,
    val negative: Boolean = false,
    val grouped: Boolean = true,
    val unit: String? = null,
    val largestUnits: Long? = null,
    val prefix: String? = null,
) {
    val fractionDigits: Int = if (kind == NumberKind.MONEY) fractionDigits.coerceIn(0, STORED_AMOUNT_DIGITS) else fractionDigits

    val maxUnits: Long? =
        largestUnits ?: if (kind == NumberKind.MONEY) typedUnits(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, fractionDigits) else null

    fun exceeds(units: Long?): Boolean = maxUnits != null && (units == null || abs(units) > maxUnits)

    val limits: NumberLimits get() = NumberLimits(integerDigits, if (kind == NumberKind.WHOLE) 0 else fractionDigits, negative)

    val pasteLimits: NumberLimits get() =
        NumberLimits(
            integerDigits,
            if (kind ==
                NumberKind.MONEY
            ) {
                STORED_AMOUNT_DIGITS
            } else {
                limits.fractionDigits
            },
            negative,
        )

    fun exceedsStored(hundredths: Long?): Boolean {
        if (hundredths == null) return true
        val largest = largestUnits?.let { storedHundredths(it, fractionDigits) } ?: MAX_TRANSACTION_AMOUNT_MINOR_UNITS
        return abs(hundredths) > largest
    }

    val pasteRules: PasteRules get() = PasteRules(bareGrouping = kind == NumberKind.MONEY, trailingPercent = kind == NumberKind.PERCENT)
}

/** One field as the keypad sees it: its rules, its value (null when empty), how to change it and where it sits. */
internal class NumberClient(
    val spec: NumberFieldSpec,
    val value: String?,
    val separators: DecimalSeparators,
    val write: (String?) -> Unit,
    val left: () -> Float = { 0f },
    val top: () -> Float,
)

/**
 * The one keypad of a screen and the field it types into. Fields register themselves and the keypad walks through them
 * top to bottom, left to right; only fields on screen can be reached. A field only ever receives canonical text such as
 * "5" or "-12.5" or null; what is mid-typing, such as "5." or "-", stays in [draft]. A sum waiting on a money field is
 * finished by [commit], which closing, moving on, saving and leaving the screen all call.
 *
 * Two engines sit behind it: the money calculator (AmountEntryState, in whole units of the currency's last decimal,
 * with sums) and exact decimal text (PlainNumberText) for every other kind, which keeps up to 15 + 18 digits.
 */
@Stable
internal class NumberKeypadState(
    activeId: String? = null,
    val money: AmountEntryState = AmountEntryState(keypadVisible = true),
    selected: Boolean = false,
    moneyNegative: Boolean = false,
) {
    var activeId by mutableStateOf(activeId)
    private var fieldMessage by mutableStateOf<UiText?>(null)

    /** How many digits were refused so far; a repeat of the same refusal counts again, so its hint is shown anew. */
    var refusals by mutableIntStateOf(0)
        private set

    /** Why the last key was refused: a message of this field, or the one the calculator of a money field gives. */
    var message: UiText?
        get() = fieldMessage ?: money.amountEntryMessage
        set(value) {
            fieldMessage = value
            if (value == null) money.amountEntryMessage = null else refusals++
        }
    var selected by mutableStateOf(selected)
    var draft by mutableStateOf<String?>(null)
    var top by mutableFloatStateOf(0f)
    internal var moneyNegative by mutableStateOf(moneyNegative)
    private val clients = mutableMapOf<String, NumberClient>()
    internal var sumBase: String? = null

    val active: NumberClient? get() = activeId?.let(clients::get)

    val sumWaiting: Boolean get() = money.sumWaiting

    /** What the field [id] holds as typed so far, such as "5." while the point has just been pressed, else its [value]. */
    fun shown(
        id: String,
        value: String?,
    ): String? = draft?.takeIf { id == activeId && it.canonicalNumber() == value } ?: value

    internal fun register(
        id: String,
        client: NumberClient,
    ) {
        clients[id] = client
    }

    internal fun unregister(id: String) {
        if (activeId == id) {
            if (!commit()) clients[id]?.write?.invoke(sumBase)
            money.resetCalculator()
            activeId = null
            draft = null
        }
        clients.remove(id)
    }

    fun open(id: String) {
        val client = clients[id] ?: return
        if (id == activeId) return
        if (!commit()) return
        money.resetCalculator()
        message = null
        draft = null
        selected = client.value != null
        moneyNegative = client.value?.startsWith("-") == true
        activeId = id
        if (client.spec.kind == NumberKind.MONEY) money.amountSelected = client.value != null
    }

    /** Takes a refusal's hint away; what the calculator says stays, because the sum still can't be saved. */
    fun forgetRefusal() {
        fieldMessage = null
    }

    /** Works out a sum waiting on the active money field; false, with the reason shown, when it can't be. */
    fun commit(): Boolean {
        val client = active ?: return true
        return client.spec.kind != NumberKind.MONEY || !money.sumWaiting || money.finishAmountSum(targetFor(client))
    }

    /** The action for a form's Save: it works out a waiting sum first and saves nothing while that can't be done. */
    fun saving(save: () -> Unit): () -> Unit =
        {
            if (commit()) {
                close()
                save()
            }
        }

    fun close() {
        if (!commit()) return
        activeId = null
        message = null
        draft = null
    }

    private fun after(
        id: String,
        here: Pair<Float, Float>,
    ) = clients.entries
        .filter { it.key != id }
        .map { it to (it.value.top() to it.value.left()) }
        .filter { (_, at) -> at.first > here.first || (at.first == here.first && at.second > here.second) }
        .sortedWith(compareBy({ it.second.first }, { it.second.second }))

    /** Moves on to the next field, below or to the right of the active one, or closes the keypad after the last. */
    fun next() {
        val id = activeId ?: return
        val client = clients[id] ?: return close()
        val following = after(id, client.top() to client.left()).firstOrNull()?.first?.key
        if (following == null) close() else open(following)
    }

    val hasNext: Boolean
        get() = active?.let { here -> after(activeId.orEmpty(), here.top() to here.left()).isNotEmpty() } == true

    /** Reads [pasted] by the client's budget format into the field [id], or says why not. */
    fun paste(
        id: String,
        pasted: String,
    ) {
        val client = clients[id] ?: return
        when (val read = parsePastedNumber(pasted, client.separators, client.spec.pasteLimits, client.spec.pasteRules)) {
            is PastedNumber.Value -> {
                val isMoney = client.spec.kind == NumberKind.MONEY
                val tooLarge =
                    if (isMoney) {
                        client.spec.exceedsStored(read.text.plainNumberToUnits(STORED_AMOUNT_DIGITS))
                    } else {
                        client.spec.exceeds(read.text.plainNumberToUnits(client.spec.fractionDigits))
                    }
                if (tooLarge) {
                    message = uiText(Res.string.templates_number_too_large)
                } else {
                    message = null
                    selected = false
                    draft = null
                    money.resetCalculator()
                    moneyNegative = read.text.startsWith("-")
                    if (isMoney && read.text.substringAfter('.', "").length <= client.spec.fractionDigits) {
                        money.expression = pastedExpression(read.text, client.spec.fractionDigits)
                    }
                    client.write(read.text)
                }
            }

            PastedNumber.Refused -> {
                message = refusalFor(pasted, client)
            }
        }
    }

    companion object {
        val Saver =
            listSaver<NumberKeypadState, Any>(
                save = {
                    listOf(
                        it.activeId.orEmpty(),
                        with(AmountEntryState.Saver) { save(it.money) } ?: "",
                        it.selected,
                        it.moneyNegative,
                        it.sumBase.orEmpty(),
                        it.draft.orEmpty(),
                    )
                },
                restore = {
                    NumberKeypadState(
                        (it[0] as String).ifEmpty { null },
                        (it[1] as? List<*>)?.let(AmountEntryState.Saver::restore) ?: AmountEntryState(keypadVisible = true),
                        it[2] as Boolean,
                        it[3] as Boolean,
                    ).also { state ->
                        state.sumBase = (it[4] as String).ifEmpty { null }
                        state.draft = (it[5] as String).ifEmpty { null }
                    }
                },
            )
    }
}

/** Why [pasted] was refused: too many decimals for this field, or not a number in the budget's format. */
private fun refusalFor(
    pasted: String,
    client: NumberClient,
): UiText {
    val limits = client.spec.pasteLimits
    val wide = NumberLimits(limits.integerDigits, WIDE_FRACTION_DIGITS, limits.negative)
    val tooLong = parsePastedNumber(pasted, client.separators, wide, client.spec.pasteRules) is PastedNumber.Value
    return when {
        tooLong -> {
            pluralUiText(Res.plurals.templates_number_decimals, limits.fractionDigits, limits.fractionDigits)
        }

        client.separators.grouping.toString() in pasted -> {
            uiText(Res.string.templates_paste_use_decimal_mark, client.separators.decimal.toString())
        }

        else -> {
            uiText(Res.string.templates_paste_refused)
        }
    }
}

/** Typing carries on after a pasted amount: 7.5 goes on as 7.51, so a pasted whole amount keeps its point. */
private fun pastedExpression(
    text: String,
    fractionDigits: Int,
): AmountExpression {
    val magnitude = text.removePrefix("-")
    return AmountExpression(listOf(AmountOperand.Typed(if (fractionDigits == 0 || '.' in magnitude) magnitude else "$magnitude.")))
}

@Composable
internal fun rememberNumberKeypadState(): NumberKeypadState = rememberSaveable(saver = NumberKeypadState.Saver) { NumberKeypadState() }

private fun NumberKeypadState.targetFor(client: NumberClient): AmountTarget {
    val spec = client.spec
    val live = { active ?: client }
    return AmountTarget(
        spec.fractionDigits,
        read = { live().value?.plainNumberToRoundedUnits(spec.fractionDigits) ?: 0L },
        write = { units ->
            val magnitude = abs(units)
            val signed = if (spec.negative && moneyNegative) -magnitude else magnitude
            live().write(
                if (magnitude == 0L &&
                    money.startedEmpty
                ) {
                    null
                } else {
                    unitsToPlainNumber(signed, spec.fractionDigits).canonicalNumber()
                },
            )
        },
        largestAmount = requireNotNull(spec.maxUnits),
        largestAmountMessage = { uiText(Res.string.templates_number_too_large) },
    )
}

/** The keys for [client]: sums for money through the shared calculator, plain text editing for every other kind. */
internal fun NumberKeypadState.actionsFor(client: NumberClient): AmountKeypadActions {
    val spec = client.spec
    val live = { active ?: client }
    return if (spec.kind == NumberKind.MONEY) {
        val plain = money.keypadActions(targetFor(client), ::next).typingZeroOnAnEmptyFieldKeepsIt(live, money)
        val keys =
            plain.withOperator(hasNext) { operator ->
                val before = live().value
                val waiting = money.sumWaiting
                plain.onOperator(operator)
                if (!waiting && money.sumWaiting) sumBase = before
            }
        val signed = if (spec.negative) keys.withSign { flipMoneySign(live()) } else keys
        if (spec.fractionDigits > 0) signed else signed.withoutDecimal()
    } else {
        textActions(client)
    }
}

/** A money field that takes negatives has a sign key and no sums; the sign is kept while digits are typed. */
private fun NumberKeypadState.flipMoneySign(client: NumberClient) {
    moneyNegative = !moneyNegative
    client.value
        ?.withSignFlipped(NumberLimits(negative = true))
        ?.canonicalNumber()
        ?.let(client.write)
}

private fun AmountKeypadActions.withOperator(
    hasNext: Boolean,
    onOperator: (String) -> Unit,
): AmountKeypadActions =
    AmountKeypadActions(onDigit, onDelete, onOperator, onEquals, onDone, onDecimal, onClear, calculates, onSign, hasNext)

private fun AmountKeypadActions.withSign(onSign: () -> Unit): AmountKeypadActions =
    AmountKeypadActions(
        onDigit,
        onDelete,
        onOperator,
        onEquals,
        onDone,
        onDecimal,
        onClear,
        calculates = false,
        onSign = onSign,
        hasNext = hasNext,
    )

private val AmountEntryState.startedEmpty: Boolean
    get() = expression.operands.lastOrNull().let { it == null || it == AmountOperand.Typed("") }

/** A zero typed into an empty field is a zero, not empty, and deleting it empties the field again. */
private fun AmountKeypadActions.typingZeroOnAnEmptyFieldKeepsIt(
    live: () -> NumberClient,
    money: AmountEntryState,
): AmountKeypadActions =
    AmountKeypadActions(
        onDigit = { digit ->
            if (digit == 0 && money.startedEmpty && live().value.isNullOrEmpty()) live().write("0") else onDigit(digit)
        },
        onDelete = { if (money.startedEmpty && live().value == "0") live().write(null) else onDelete() },
        onOperator = onOperator,
        onEquals = onEquals,
        onDone = onDone,
        onDecimal = onDecimal,
        onClear = onClear,
        calculates = calculates,
        onSign = onSign,
        hasNext = hasNext,
    )

/** Text kinds delete everything while the value is selected; money deletes one digit, as Add transaction does. */
private fun NumberKeypadState.textActions(client: NumberClient): AmountKeypadActions {
    val spec = client.spec
    val live = { active ?: client }
    val limits = spec.limits
    val typed = { shown(activeId.orEmpty(), live().value).orEmpty() }
    val current = { if (selected) "" else typed() }
    val change: (String?) -> Unit = { next ->
        val fits = next?.canonicalNumber()?.plainNumberToUnits(spec.fractionDigits)
        if (next != null && spec.exceeds(fits)) {
            message = uiText(Res.string.templates_number_too_large)
        } else {
            message = null
            selected = false
            draft = next?.ifEmpty { null }
            live().write(next?.canonicalNumber())
        }
    }
    return AmountKeypadActions(
        onDigit = { digit ->
            val next = current().withDigit(digit, limits)
            if (next != null) {
                change(next)
            } else if ('.' in current()) {
                message = pluralUiText(Res.plurals.templates_number_decimals, limits.fractionDigits, limits.fractionDigits)
            } else {
                message = uiText(Res.string.templates_number_too_large)
            }
        },
        onDelete = { change(if (selected) null else current().withoutLastCharacter().ifEmpty { null }) },
        onOperator = {},
        onEquals = {},
        onDone = ::next,
        onDecimal =
            if (spec.kind == NumberKind.WHOLE ||
                limits.fractionDigits == 0
            ) {
                null
            } else {
                ({ current().withPoint(limits)?.let(change) })
            },
        onClear = { change(null) },
        onSign = if (limits.negative) ({ typed().withSignFlipped(limits)?.let(change) }) else null,
        calculates = false,
        hasNext = hasNext,
    )
}

/** The number keypad of [state], showing nothing while no field is active; Ctrl+V pastes into the active field. */
@Composable
internal fun NumberKeypad(
    state: NumberKeypadState,
    modifier: Modifier = Modifier,
    height: Dp? = null,
) {
    val client = state.active ?: return
    val clipboard = rememberTextClipboard()
    val id = state.activeId ?: return
    AmountKeypad(
        actions = state.actionsFor(client),
        modifier = modifier.onGloballyPositioned { state.top = it.boundsInRoot().top },
        height = height,
        decimalSeparator = client.separators.decimal,
        onPaste = { clipboard.read()?.let { state.paste(id, it) } },
        onCopy = { client.value?.let(clipboard.write) },
    )
}
