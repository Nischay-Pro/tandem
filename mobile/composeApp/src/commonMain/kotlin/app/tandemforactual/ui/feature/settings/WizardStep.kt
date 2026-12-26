package app.tandemforactual.ui.feature.settings

internal enum class WizardStep {
    SOURCE,
    FILE,
    REVIEW,
    DONE,
    ;

    val number: Int get() = ordinal + 1
}
