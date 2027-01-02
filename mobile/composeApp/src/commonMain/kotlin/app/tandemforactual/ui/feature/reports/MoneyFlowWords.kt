@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.flow.FlowDrill
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowNode
import app.tandemforactual.data.flow.FlowNodeKind
import app.tandemforactual.data.flow.FlowSides
import app.tandemforactual.data.flow.FlowTone
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.core.format.formatReportPercentage
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.SideBySideOrStacked
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.money_flow_band
import app.tandemforactual.ui.generated.resources.money_flow_band_description
import app.tandemforactual.ui.generated.resources.money_flow_for
import app.tandemforactual.ui.generated.resources.money_flow_from
import app.tandemforactual.ui.generated.resources.money_flow_hint
import app.tandemforactual.ui.generated.resources.money_flow_in
import app.tandemforactual.ui.generated.resources.money_flow_includes
import app.tandemforactual.ui.generated.resources.money_flow_net
import app.tandemforactual.ui.generated.resources.money_flow_node_available
import app.tandemforactual.ui.generated.resources.money_flow_node_budgeted
import app.tandemforactual.ui.generated.resources.money_flow_node_description
import app.tandemforactual.ui.generated.resources.money_flow_node_description_parts
import app.tandemforactual.ui.generated.resources.money_flow_node_income
import app.tandemforactual.ui.generated.resources.money_flow_node_no_payee
import app.tandemforactual.ui.generated.resources.money_flow_node_other
import app.tandemforactual.ui.generated.resources.money_flow_node_overbudgeted
import app.tandemforactual.ui.generated.resources.money_flow_node_overspent
import app.tandemforactual.ui.generated.resources.money_flow_node_saved
import app.tandemforactual.ui.generated.resources.money_flow_node_to_budget
import app.tandemforactual.ui.generated.resources.money_flow_node_uncategorized
import app.tandemforactual.ui.generated.resources.money_flow_out
import app.tandemforactual.ui.generated.resources.money_flow_share
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.report_view_transactions
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** How a flow's amounts read: money in the budget's currency, or each node's share of the total. */
internal data class MoneyFlowFormat(
    val displaySettings: BudgetDisplaySettings?,
    val hideAmounts: Boolean,
    val showPercentages: Boolean,
) {
    fun money(amount: Long): String = formatReportCurrency(amount, displaySettings)

    fun share(
        amount: Long,
        total: Long,
    ): String = formatReportPercentage(if (total <= 0L) 0.0 else amount.toDouble() / total.toDouble())

    /** A node label's second line: its [share] when the chart shows percentages, else its amount, masked while amounts are hidden. */
    fun label(
        amount: Long,
        share: Double,
    ): String =
        when {
            showPercentages -> formatReportPercentage(share)
            hideAmounts -> HIDDEN_AMOUNT
            else -> money(amount)
        }
}

/** Every word a flow chart shows or reads out, worked out once per flow, names masked while names are hidden. */
internal data class MoneyFlowWords(
    val names: Map<String, String>,
    val values: Map<String, String>,
    val parts: Map<String, List<String>>,
    val nodeDescriptions: Map<String, String>,
    val bandDescriptions: List<String>,
)

@Composable
internal fun moneyFlowWords(
    flow: MoneyFlow,
    format: MoneyFlowFormat,
): MoneyFlowWords {
    val hidden = stringResource(Res.string.privacy_amount_hidden)
    val spoken = { amount: Long -> if (format.hideAmounts) hidden else format.money(amount) }
    val names = flow.nodes.associate { it.id to flowName(it.kind, it.name) }
    val parts = flow.nodes.associate { node -> node.id to node.parts.map { flowName(it.kind, it.name) } }
    val nodeDescriptions =
        flow.nodes.associate { node ->
            val value = flow.value(node.id)
            val share = format.share(value, flow.total)
            val name = names.getValue(node.id)
            node.id to
                if (node.parts.isEmpty()) {
                    stringResource(Res.string.money_flow_node_description, name, spoken(value), share)
                } else {
                    stringResource(
                        Res.string.money_flow_node_description_parts,
                        name,
                        spoken(value),
                        share,
                        parts.getValue(node.id).joinToString(),
                    )
                }
        }
    val bandDescriptions =
        flow.links.map { link ->
            stringResource(
                Res.string.money_flow_band_description,
                names.getValue(link.from),
                names.getValue(link.to),
                spoken(link.amount),
                format.share(link.amount, flow.total),
            )
        }
    val values = flow.nodes.associate { it.id to format.label(flow.value(it.id), flow.share(it.id)) }
    return MoneyFlowWords(names, values, parts, nodeDescriptions, bandDescriptions)
}

/** A node's name as the chart shows it: the payee, category or account, or what a total stands for. */
@Composable
internal fun flowName(
    kind: FlowNodeKind,
    name: String,
): String =
    when (kind) {
        FlowNodeKind.PAYEE, FlowNodeKind.INCOME_CATEGORY, FlowNodeKind.ACCOUNT, FlowNodeKind.CATEGORY_GROUP, FlowNodeKind.CATEGORY -> {
            maskedName(name)
        }

        FlowNodeKind.FROM_CATEGORY -> {
            stringResource(Res.string.money_flow_from, maskedName(name))
        }

        FlowNodeKind.FROM_MONTH -> {
            stringResource(Res.string.money_flow_from, reportMonthLabel(name))
        }

        FlowNodeKind.FOR_MONTH -> {
            stringResource(Res.string.money_flow_for, reportMonthLabel(name))
        }

        else -> {
            stringResource(totalNodeName(kind))
        }
    }

private fun totalNodeName(kind: FlowNodeKind): StringResource =
    when (kind) {
        FlowNodeKind.NO_PAYEE -> Res.string.money_flow_node_no_payee
        FlowNodeKind.UNCATEGORIZED -> Res.string.money_flow_node_uncategorized
        FlowNodeKind.ALL_ACCOUNTS, FlowNodeKind.INCOME -> Res.string.money_flow_node_income
        FlowNodeKind.AVAILABLE_FUNDS -> Res.string.money_flow_node_available
        FlowNodeKind.BUDGETED -> Res.string.money_flow_node_budgeted
        FlowNodeKind.SAVED -> Res.string.money_flow_node_saved
        FlowNodeKind.OVERSPENT -> Res.string.money_flow_node_overspent
        FlowNodeKind.TO_BUDGET -> Res.string.money_flow_node_to_budget
        FlowNodeKind.OVERBUDGETED -> Res.string.money_flow_node_overbudgeted
        else -> Res.string.money_flow_node_other
    }

/** A node's colour from the theme: income green, totals in the accent, spending in the category colours, Other muted. */
internal fun flowColor(
    flow: MoneyFlow,
    node: FlowNode,
    palette: TandemPalette,
): Color =
    when (flow.tone(node)) {
        FlowTone.INCOME, FlowTone.SAVED -> palette.positive
        FlowTone.HUB -> palette.accent
        FlowTone.SERIES -> palette.categories[flow.colorIndex(node).mod(palette.categories.size)]
        FlowTone.NEGATIVE -> palette.negative
        FlowTone.OTHER -> palette.muted
    }

/** What a selection shows: its name, amount, the names folded into it and the transactions it opens, if any. */
private class FlowPick(
    val title: String,
    val amount: Long,
    val drill: FlowDrill?,
    val parts: List<String>,
    val sides: FlowSides? = null,
)

@Composable
private fun flowPick(
    flow: MoneyFlow,
    words: MoneyFlowWords,
    selection: FlowHit,
): FlowPick? =
    when (selection) {
        is FlowHit.Node -> {
            flow.node(selection.id)?.let { node ->
                FlowPick(
                    words.names.getValue(node.id),
                    flow.value(node.id),
                    flow.drill(node),
                    words.parts.getValue(node.id),
                    flow.sides[node.id],
                )
            }
        }

        is FlowHit.Link -> {
            flow.links.getOrNull(selection.index)?.let { link ->
                val title = stringResource(Res.string.money_flow_band, words.names.getValue(link.from), words.names.getValue(link.to))
                FlowPick(title, link.amount, flow.drill(link), emptyList())
            }
        }
    }

/** The selected node or band's amount and share under the chart, with a way to its transactions; a hint before any is picked. */
@Composable
internal fun MoneyFlowSelection(
    flow: MoneyFlow,
    words: MoneyFlowWords,
    selection: FlowHit?,
    format: MoneyFlowFormat,
    onOpen: ((FlowDrill) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    Column(
        modifier.fillMaxWidth().animateContentSize(tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS)),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        val pick = selection?.let { flowPick(flow, words, it) }
        if (pick == null) {
            Text(stringResource(Res.string.money_flow_hint), color = palette.muted, fontSize = TandemTypography.label)
            return@Column
        }
        Text(pick.title, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        if (pick.sides == null) FlowAmount(pick, flow.total, format) else AccountSides(pick.sides, format, onOpen)
        if (pick.parts.isNotEmpty()) {
            Text(
                stringResource(Res.string.money_flow_includes, pick.parts.joinToString()),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
        }
        val drill = pick.drill
        if (pick.sides == null && drill != null && onOpen != null) ViewTransactionsLink { onOpen(drill) }
    }
}

@Composable
private fun FlowAmount(
    pick: FlowPick,
    total: Long,
    format: MoneyFlowFormat,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        PrivacyAmountText(
            format.money(pick.amount),
            format.hideAmounts,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(Res.string.money_flow_share, format.share(pick.amount, total)),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
        )
    }
}

/** An account's money in, out and what's left of it, as Actual 27.1 shows them; in and out open their transactions. */
@Composable
private fun AccountSides(
    sides: FlowSides,
    format: MoneyFlowFormat,
    onOpen: ((FlowDrill) -> Unit)?,
) {
    val palette = tandemPalette
    val open = { drill: FlowDrill? -> if (drill != null && onOpen != null) ({ onOpen(drill) }) else null }
    val inLabel = stringResource(Res.string.money_flow_in)
    val outLabel = stringResource(Res.string.money_flow_out)
    val netLabel = stringResource(Res.string.money_flow_net)
    SideBySideOrStacked(
        listOf(
            { box -> MoneyFlowTotal(inLabel, sides.into, format, palette.positive, box, open(sides.intoDrill)) },
            { box -> MoneyFlowTotal(outLabel, -sides.out, format, palette.negative, box, open(sides.outDrill)) },
            { box -> MoneyFlowTotal(netLabel, sides.into - sides.out, format, palette.text, box, null) },
        ),
    )
}

@Composable
private fun ViewTransactionsLink(onClick: () -> Unit) {
    val label = stringResource(Res.string.report_view_transactions)
    Row(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = tandemPalette.accent, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.small), tint = tandemPalette.accent)
    }
}
