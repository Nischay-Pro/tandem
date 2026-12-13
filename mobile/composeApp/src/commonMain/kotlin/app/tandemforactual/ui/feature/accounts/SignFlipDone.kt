package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.actual.SignCheckFinding

/** A reversal the person just made, kept so it can be undone; [autoFlip] says whether future imports were set to flip too. */
internal data class SignFlipDone(
    val finding: SignCheckFinding,
    val autoFlip: Boolean,
) {
    /** Flipping the same imports again restores them, and a setting turned on with the flip is turned back off. */
    val undoAutoFlip: Boolean? get() = false.takeIf { autoFlip }
}
