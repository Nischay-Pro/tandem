@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.NumberLimits
import app.tandemforactual.ui.core.format.PastedNumber
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.canonicalNumber
import app.tandemforactual.ui.core.format.parsePastedNumber
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.core.format.withDigit
import app.tandemforactual.ui.core.format.withPoint
import app.tandemforactual.ui.core.format.withSignFlipped
import app.tandemforactual.ui.core.format.withoutLastCharacter
import app.tandemforactual.ui.design.inputs.AmountOperand
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_number_too_large
import app.tandemforactual.ui.generated.resources.templates_paste_refused

/**
 * What a number is, chosen for every number field and never guessed.
 * - [MONEY]: digits are minor units until a "." makes the whole sum decimals; + − × ÷ work. Decimals are the currency's.
 * - [PERCENT]: digits are what they say, so 5 is 5 and 5.25 is 5.25; no sum keys. Show the % as the field's unit.
 * - [DECIMAL]: a plain decimal such as a rate or a quantity; the same rules as [PERCENT].
 * - [WHOLE]: a count such as days, months or years: no "." and no sum keys.
 */
internal enum class NumberKind { MONEY, PERCENT, DECIMAL, WHOLE }

/** A number field's rules. [fractionDigits] is the currency's for [NumberKind.MONEY] and 0 for [NumberKind.WHOLE]. */
internal class NumberFieldSpec(
    val kind: NumberKind,
    val fractionDigits: Int,
    val integerDigits: Int = app.tandemforactual.ui.core.format.WIDE_INTEGER_DIGITS,
    val negative: Boolean = false,
    val grouped: Boolean = true,
    val unit: String? = null,
    val largestUnits: Long? = null,
) {
    fun exceeds(units: Long?): Boolean = largestUnits != null && (units == null || kotlin.math.abs(units) > largestUnits)

    val limits: NumberLimits get() = NumberLimits(integerDigits, if (kind == NumberKind.WHOLE) 0 else fractionDigits, negative)
}

/** One field as the keypad sees it: its rules, its value (null when empty) and how to change it. */
internal class NumberClient(
    val spec: NumberFieldSpec,
    val value: String?,
    val separators: DecimalSeparators,
    val write: (String?) -> Unit,
    val top: () -> Float,
)

/** The one keypad of a screen and the field it types into; fields register themselves and the keypad walks through them. */
@Stable
internal class NumberKeypadState(
    activeId: String? = null,
) {
    var activeId by mutableStateOf(activeId)
    var message by mutableStateOf<UiText?>(null)
    var selected by mutableStateOf(false)
    val money = AmountEntryState(keypadVisible = true)
    private val clients = mutableMapOf<String, NumberClient>()

    val active: NumberClient? get() = activeId?.let(clients::get)

    internal fun register(
        id: String,
        client: NumberClient,
    ) {
        clients[id] = client
    }

    internal fun unregister(id: String) {
        clients.remove(id)
        if (activeId == id) activeId = null
    }

    fun open(id: String) {
        val client = clients[id] ?: return
        money.resetCalculator()
        message = null
        selected = client.value != null
        activeId = id
        if (client.spec.kind == NumberKind.MONEY) money.amountSelected = client.value != null
    }

    fun close() {
        activeId = null
        message = null
    }

    /** Moves on to the next field below the active one, or closes the keypad after the last. */
    fun next() {
        val id = activeId ?: return
        val here = clients[id]?.top?.invoke() ?: return close()
        val following = clients.entries.filter { it.key != id && it.value.top() > here }.minByOrNull { it.value.top() }
        if (following == null) close() else open(following.key)
    }

    val hasNext: Boolean
        get() {
            val here = active?.top?.invoke() ?: return false
            return clients.entries.any { it.key != activeId && it.value.top() > here }
        }

    /** Reads [pasted] by the client's budget format into the active field, or says why not. */
    fun paste(
        id: String,
        pasted: String,
    ) {
        val client = clients[id] ?: return
        when (val read = parsePastedNumber(pasted, client.separators, client.spec.limits)) {
            is PastedNumber.Value -> {
                val units = read.text.plainNumberToUnits(client.spec.fractionDigits)
                val tooLarge = client.spec.largestUnits?.let { units == null || kotlin.math.abs(units) > it } == true
                if (tooLarge || (client.spec.kind == NumberKind.MONEY && units == null)) {
                    message = uiText(Res.string.templates_number_too_large)
                } else {
                    message = null
                    client.write(read.text)
                }
            }

            PastedNumber.Refused -> {
                message = uiText(Res.string.templates_paste_refused)
            }
        }
    }

    companion object {
        val Saver =
            androidx.compose.runtime.saveable.Saver<NumberKeypadState, String>(
                save = { it.activeId.orEmpty() },
                restore = { NumberKeypadState(it.ifEmpty { null }) },
            )
    }
}

@Composable
internal fun rememberNumberKeypadState(): NumberKeypadState = rememberSaveable(saver = NumberKeypadState.Saver) { NumberKeypadState() }

/** The keys for [client]: sums for money through the shared calculator, plain text editing for every other kind. */
internal fun NumberKeypadState.actionsFor(client: NumberClient): AmountKeypadActions {
    val spec = client.spec
    val live = { active ?: client }
    return if (spec.kind == NumberKind.MONEY) {
        val target =
            AmountTarget(
                spec.fractionDigits,
                read = { live().value?.plainNumberToUnits(spec.fractionDigits) ?: 0L },
                write = { units ->
                    live().write(
                        if (units == 0L &&
                            money.startedEmpty
                        ) {
                            null
                        } else {
                            unitsToPlainNumber(units, spec.fractionDigits)
                        },
                    )
                },
                largestAmount = spec.largestUnits ?: app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS,
                largestAmountMessage = { uiText(Res.string.templates_number_too_large) },
            )
        val keys = money.keypadActions(target, ::next)
        val zeroKeys = keys.typingZeroOnAnEmptyFieldKeepsIt(live, money)
        if (spec.fractionDigits > 0) zeroKeys else zeroKeys.withoutDecimal()
    } else {
        textActions(client)
    }
}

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

private fun NumberKeypadState.textActions(client: NumberClient): AmountKeypadActions {
    val spec = client.spec
    val live = { active ?: client }
    val limits = spec.limits
    val current = { if (selected) "" else live().value.orEmpty() }
    val change: (String?) -> Unit = { next ->
        val fits = next?.canonicalNumber()?.plainNumberToUnits(spec.fractionDigits)
        if (next != null && spec.exceeds(fits)) {
            message = uiText(Res.string.templates_number_too_large)
        } else {
            message = null
            selected = false
            live().write(next?.ifEmpty { null })
        }
    }
    return AmountKeypadActions(
        onDigit = { digit -> current().withDigit(digit, limits)?.let(change) },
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
        onSign =
            if (limits.negative) {
                (
                    {
                        live()
                            .value
                            .orEmpty()
                            .withSignFlipped(limits)
                            ?.let { change(it) }
                    }
                )
            } else {
                null
            },
        calculates = false,
        hasNext = hasNext,
    )
}

/** The number keypad of [state], showing nothing while no field is active; Ctrl+V pastes into the active field. */
@Suppress("DEPRECATION")
@Composable
internal fun NumberKeypad(
    state: NumberKeypadState,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = AMOUNT_KEYPAD_HEIGHT,
) {
    val client = state.active ?: return
    val clipboard = LocalClipboardManager.current
    val id = state.activeId ?: return
    AmountKeypad(
        actions = state.actionsFor(client),
        modifier = modifier,
        height = height,
        decimalSeparator = client.separators.decimal,
        onPaste = { clipboard.getText()?.text?.let { state.paste(id, it) } },
        onCopy = { client.value?.let { clipboard.setText(AnnotatedString(it)) } },
    )
}
