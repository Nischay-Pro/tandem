package app.tandemforactual.data.formula

/** How much work one formula function may spend, so that a pattern that would run for ages is left uncalculated. */
private const val WORK_LIMIT = 300_000

/** Matches [program] against [text] by trying each choice in turn, as JavaScript does, without using the call stack. */
internal class RegexMatcher(
    private val program: RegexProgram,
    private val text: String,
    private val ignoreCase: Boolean,
    private val multiline: Boolean,
) {
    private var work = 0

    /** The positions of the match starting at [start], two for each group and -1 for one that took no part, or null. */
    fun matchAt(start: Int): IntArray? {
        val slots = IntArray(program.slots) { -1 }
        spend(slots.size)
        return if (run(0, start, slots)) slots else null
    }

    private fun spend(amount: Int) {
        work += amount
        if (work > WORK_LIMIT) throw RegexUnsupportedException()
    }

    /** What to go back to: a choice not yet tried, or a slot's earlier value. */
    private class Trail(
        val step: Int,
        val slot: Int,
        val value: Int,
    )

    private inner class Attempt(
        var step: Int,
        var position: Int,
        val slots: IntArray,
    ) {
        private val trail = ArrayList<Trail>()

        fun store(
            slot: Int,
            value: Int,
        ) {
            if (slots[slot] == value) return
            trail += Trail(-1, slot, slots[slot])
            slots[slot] = value
        }

        fun fork(other: Int) {
            trail += Trail(other, -1, position)
        }

        fun backtrack(): Boolean {
            while (trail.isNotEmpty()) {
                val last = trail.removeAt(trail.lastIndex)
                if (last.step < 0) {
                    slots[last.slot] = last.value
                } else {
                    step = last.step
                    position = last.value
                    return true
                }
            }
            return false
        }

        /** Runs [step], moving on to the next one, or says that this way of matching failed. */
        fun take(step: RegexStep): Boolean {
            val next = nextStep(step)
            if (!takeStep(step)) return false
            this.step = next
            return true
        }

        private fun nextStep(step: RegexStep): Int =
            when (step) {
                is RegexStep.Fork -> step.first
                is RegexStep.Jump -> step.to
                is RegexStep.Look -> step.end
                else -> this.step + 1
            }

        private fun takeStep(step: RegexStep): Boolean =
            when (step) {
                is RegexStep.Read -> read(step.set)
                is RegexStep.Fork, is RegexStep.Jump -> controlStep(step)
                is RegexStep.Store, is RegexStep.Clear -> slotStep(step)
                is RegexStep.Moved -> slots[step.slot] != position
                is RegexStep.Reference -> reference(step.group)
                is RegexStep.Assert -> holds(step.kind, position)
                is RegexStep.Look -> look(step)
                RegexStep.Done -> true
            }

        private fun controlStep(step: RegexStep): Boolean =
            when (step) {
                is RegexStep.Fork -> true.also { fork(step.second) }
                is RegexStep.Jump -> true
                else -> error("Not a control-flow step")
            }

        private fun slotStep(step: RegexStep): Boolean =
            when (step) {
                is RegexStep.Store -> true.also { store(step.slot, position) }
                is RegexStep.Clear -> true.also { step.slots.forEach { store(it, -1) } }
                else -> error("Not a slot step")
            }
    }

    private fun run(
        from: Int,
        start: Int,
        slots: IntArray,
    ): Boolean {
        val attempt = Attempt(from, start, slots)
        while (true) {
            spend(1)
            val step = program.steps[attempt.step]
            if (step is RegexStep.Done) return true
            if (!attempt.take(step) && !attempt.backtrack()) return false
        }
    }

    private fun Attempt.read(set: RegexCharSet): Boolean {
        val found = position < text.length && set.matches(text[position], ignoreCase)
        if (found) position++
        return found
    }

    private fun Attempt.reference(group: Int): Boolean {
        val from = slots[2 * group]
        val to = slots[2 * group + 1]
        if (from < 0 || to < 0) return true
        val length = to - from
        spend(length)
        if (position + length > text.length) return false
        val same =
            (0 until length).all { offset ->
                val a = text[from + offset]
                val b = text[position + offset]
                a == b || (ignoreCase && sameCase(a, b))
            }
        if (same) position += length
        return same
    }

    private fun sameCase(
        a: Char,
        b: Char,
    ): Boolean {
        if (a == b) return true
        if (!foldsAlike(a..a) && a.code >= ASCII) throw RegexUnsupportedException()
        return RegexCharSet.sameLetter(a, b)
    }

    /** A look-ahead keeps what its groups caught, but is never tried again once it has held. */
    private fun Attempt.look(look: RegexStep.Look): Boolean {
        val inner = slots.copyOf()
        spend(inner.size)
        val found = run(step + 1, position, inner)
        if (found && !look.negative) inner.indices.forEach { store(it, inner[it]) }
        return found != look.negative
    }

    private fun holds(
        kind: RegexAssert,
        position: Int,
    ): Boolean =
        when (kind) {
            RegexAssert.START -> position == 0 || (multiline && isLineEnd(position - 1))
            RegexAssert.END -> position == text.length || (multiline && isLineEnd(position))
            RegexAssert.BOUNDARY -> isWord(position - 1) != isWord(position)
            RegexAssert.NOT_BOUNDARY -> isWord(position - 1) == isWord(position)
        }

    private fun isLineEnd(index: Int): Boolean = RegexCharSet.LINE_END.matches(text[index], false)

    private fun isWord(index: Int): Boolean = index in text.indices && RegexCharSet.WORD.matches(text[index], false)
}
