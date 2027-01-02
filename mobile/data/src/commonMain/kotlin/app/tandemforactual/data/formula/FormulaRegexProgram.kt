package app.tandemforactual.data.formula

internal sealed interface RegexStep {
    sealed interface Action : RegexStep

    sealed interface Control : Action

    sealed interface Slot : Action

    class Read(
        val set: RegexCharSet,
    ) : Action

    /** Tries [first], and [second] if that fails. */
    class Fork(
        var first: Int = 0,
        var second: Int = 0,
    ) : Control

    class Jump(
        var to: Int = 0,
    ) : Control

    class Store(
        val slot: Int,
    ) : Slot

    class Clear(
        val slots: IntRange,
    ) : Slot

    /** Fails when nothing was read since the position was stored in [slot]. */
    class Moved(
        val slot: Int,
    ) : Action

    class Reference(
        val group: Int,
    ) : Action

    class Assert(
        val kind: RegexAssert,
    ) : Action

    class Look(
        val negative: Boolean,
        var end: Int = 0,
    ) : Action

    data object Done : RegexStep
}

private const val MAX_STEPS = 4000

/** A [RegexPattern] as the steps [RegexMatcher] runs; [slots] holds two positions for each group and one for each loop. */
internal class RegexProgram private constructor(
    pattern: RegexPattern,
) {
    val steps = mutableListOf<RegexStep>()
    val groups = pattern.groups
    var slots = 2 * (pattern.groups + 1)
        private set

    private fun add(step: RegexStep) {
        if (steps.size >= MAX_STEPS) throw RegexUnsupportedException()
        steps += step
    }

    private fun alternatives(alternatives: List<List<RegexNode>>) {
        val ends = mutableListOf<RegexStep.Jump>()
        alternatives.forEachIndexed { index, nodes ->
            if (index == alternatives.lastIndex) {
                nodes.forEach(::node)
            } else {
                val fork = RegexStep.Fork(first = steps.size + 1)
                add(fork)
                nodes.forEach(::node)
                ends += RegexStep.Jump().also(::add)
                fork.second = steps.size
            }
        }
        ends.forEach { it.to = steps.size }
    }

    private fun node(node: RegexNode) {
        when (node) {
            is RegexNode.Chars -> add(RegexStep.Read(node.set))
            is RegexNode.Assert -> add(RegexStep.Assert(node.kind))
            is RegexNode.Backref -> add(RegexStep.Reference(node.index))
            is RegexNode.Group -> group(node)
            is RegexNode.Look -> look(node)
            is RegexNode.Repeat -> repeat(node)
        }
    }

    private fun group(group: RegexNode.Group) {
        group.index?.let { add(RegexStep.Store(2 * it)) }
        alternatives(group.alternatives)
        group.index?.let { add(RegexStep.Store(2 * it + 1)) }
    }

    private fun look(look: RegexNode.Look) {
        val step = RegexStep.Look(look.negative)
        add(step)
        alternatives(look.alternatives)
        add(RegexStep.Done)
        step.end = steps.size
    }

    private fun repeat(repeat: RegexNode.Repeat) {
        val captures = captures(repeat.node)

        fun once() {
            if (captures != null) add(RegexStep.Clear(2 * captures.first..2 * captures.last + 1))
            node(repeat.node)
        }

        // An optional turn that reads nothing fails, as JavaScript has it, so loops end.
        fun optional() {
            val slot = slots++
            add(RegexStep.Store(slot))
            once()
            add(RegexStep.Moved(slot))
        }

        fun RegexStep.Fork.prefer(end: Int) {
            val body = first
            if (!repeat.greedy) first = end
            second = if (repeat.greedy) end else body
        }

        repeat(repeat.min) { once() }
        val max = repeat.max
        if (max == null) {
            val start = steps.size
            val fork = RegexStep.Fork(first = start + 1)
            add(fork)
            optional()
            add(RegexStep.Jump(start))
            fork.prefer(steps.size)
        } else {
            val forks =
                List(max - repeat.min) {
                    RegexStep.Fork(first = steps.size + 1).also { fork ->
                        add(fork)
                        optional()
                    }
                }
            forks.forEach { it.prefer(steps.size) }
        }
    }

    /** The numbers of the groups inside [node], which each turn of a loop starts without. */
    private fun captures(node: RegexNode): IntRange? {
        val found = mutableListOf<Int>()

        fun visit(node: RegexNode) {
            val alternatives =
                when (node) {
                    is RegexNode.Group -> node.alternatives.also { node.index?.let(found::add) }
                    is RegexNode.Look -> node.alternatives
                    is RegexNode.Repeat -> listOf(listOf(node.node))
                    else -> emptyList()
                }
            alternatives.forEach { it.forEach(::visit) }
        }
        visit(node)
        return if (found.isEmpty()) null else found.min()..found.max()
    }

    companion object {
        fun of(pattern: RegexPattern): RegexProgram =
            RegexProgram(pattern).apply {
                add(RegexStep.Store(0))
                alternatives(pattern.alternatives)
                add(RegexStep.Store(1))
                add(RegexStep.Done)
            }
    }
}
