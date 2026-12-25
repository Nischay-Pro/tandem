package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.MAX_DAYS_PER_MONTH
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.debt_terms_error_apr
import app.tandemforactual.ui.generated.resources.debt_terms_error_close_day
import app.tandemforactual.ui.generated.resources.debt_terms_error_due_day
import app.tandemforactual.ui.generated.resources.debt_terms_error_limit
import app.tandemforactual.ui.generated.resources.debt_terms_error_minimum
import org.jetbrains.compose.resources.StringResource

/** What the debt terms sheet holds as typed: plain numbers, with an empty field as null. */
internal data class DebtTermsForm(
    val apr: String?,
    val minimum: String?,
    val dueDay: String?,
    val closeDay: String?,
    val limit: String?,
    val kind: DebtKind,
    val paysInFull: Boolean,
    val keepPrivate: Boolean,
    val debtCategoryId: String? = null,
) {
    companion object {
        /** The form for [terms], or for a new debt on an account of [accountKind]. */
        fun of(
            terms: DebtTerms?,
            accountKind: AccountKind?,
        ) = DebtTermsForm(
            apr = terms?.aprBasisPoints?.toLong()?.hundredthsText(),
            minimum = terms?.minimumPaymentMinor?.hundredthsText(),
            dueDay = terms?.dueDay?.toString(),
            closeDay = terms?.statementCloseDay?.toString(),
            limit = terms?.creditLimitMinor?.hundredthsText(),
            kind = terms?.kind?.takeUnless { it == DebtKind.UNSPECIFIED } ?: accountKind.debtKind(),
            paysInFull = terms?.paysInFull == true,
            keepPrivate = terms?.shared != true,
            debtCategoryId = terms?.debtCategoryId,
        )
    }
}

/** The first thing to fix in the debt terms form. */
internal class DebtTermsProblem(
    val text: StringResource,
) : IllegalArgumentException()

/** The terms the form describes, or the first thing to fix. Closing day and limit only apply to cards. */
internal fun DebtTermsForm.toTerms(
    id: String,
    accountId: String,
): Result<DebtTerms> {
    val card = kind == DebtKind.CARD
    val rate = apr.toRateBasisPoints()
    val payment = minimum.toHundredths()
    val due = dueDay?.toIntOrNull()
    val close = closeDay.takeIf { card }?.toIntOrNull()
    val creditLimit = limit.takeIf { card }.toHundredths()
    val problem = paymentProblem(rate, payment, due) ?: cardProblem(card, close, creditLimit)
    if (problem != null) return Result.failure(DebtTermsProblem(problem))
    return Result.success(
        DebtTerms(
            id,
            accountId,
            rate,
            payment,
            due,
            kind = kind,
            paysInFull = card && paysInFull,
            shared = !keepPrivate,
            statementCloseDay = close,
            creditLimitMinor = creditLimit,
            debtCategoryId = debtCategoryId.takeIf { card },
        ),
    )
}

private fun DebtTermsForm.paymentProblem(
    rate: Int?,
    payment: Long?,
    due: Int?,
): StringResource? =
    when {
        apr != null && rate == null -> Res.string.debt_terms_error_apr
        minimum != null && (payment == null || payment < 0) -> Res.string.debt_terms_error_minimum
        dueDay != null && (due == null || due !in DAYS_OF_MONTH) -> Res.string.debt_terms_error_due_day
        else -> null
    }

private fun DebtTermsForm.cardProblem(
    card: Boolean,
    close: Int?,
    creditLimit: Long?,
): StringResource? =
    when {
        card && closeDay != null && (close == null || close !in DAYS_OF_MONTH) -> Res.string.debt_terms_error_close_day
        card && limit != null && (creditLimit == null || creditLimit <= 0) -> Res.string.debt_terms_error_limit
        else -> null
    }

/** What's left to spend on a card with [limitMinor] while [owedMinor] is owed, and the share of the limit in use; null without a limit. */
internal fun creditUse(
    owedMinor: Long,
    limitMinor: Long,
): Pair<Long, Int>? {
    if (limitMinor <= 0) return null
    val owed = owedMinor.coerceAtLeast(0)
    return (limitMinor - owed).coerceAtLeast(0) to (owed * PERCENT / limitMinor).toInt()
}

private val DAYS_OF_MONTH = 1..MAX_DAYS_PER_MONTH

/** The debt terms form's fields as plain values, so it outlives the app's process. */
internal val DebtTermsFormSaver: Saver<MutableState<DebtTermsForm>, Any> =
    Saver(
        save = { state ->
            with(state.value) { listOf(apr, minimum, dueDay, closeDay, limit, kind.name, paysInFull, keepPrivate, debtCategoryId) }
        },
        restore = { saved ->
            readSaved(saved) {
                val apr = nullableString()
                val minimum = nullableString()
                val dueDay = nullableString()
                val closeDay = nullableString()
                val limit = nullableString()
                val kindName = string()
                val kind = DebtKind.entries.firstOrNull { it.name == kindName }
                val paysInFull = bool()
                val keepPrivate = bool()
                val debtCategoryId = nullableString()
                kind?.let {
                    mutableStateOf(DebtTermsForm(apr, minimum, dueDay, closeDay, limit, it, paysInFull, keepPrivate, debtCategoryId))
                }
            }
        },
    )
