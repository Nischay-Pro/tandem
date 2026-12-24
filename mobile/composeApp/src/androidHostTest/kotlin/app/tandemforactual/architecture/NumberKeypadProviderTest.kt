package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.fail

/** Every number field has a number keypad above it on every screen that shows it. There is no allowlist. */
class NumberKeypadProviderTest {
    @Test
    fun everyNumberFieldHasAKeypadAboveIt() {
        val sources =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { "/src/commonMain/kotlin/app/tandemforactual/ui/" in it.path }
                .filterNot {
                    it.path.endsWith(
                        "/design/templates/NumberContext.kt",
                    ) || it.path.endsWith("/design/templates/NumberField.kt")
                }.associate { it.path.substringAfter("/kotlin/") to it.text }
        val violations = NumberKeypadScanner.violations(sources)
        if (violations.isNotEmpty()) {
            fail(
                "Number fields without a keypad above them; wrap the screen in ProvideNumberKeypad or NumberKeypadPage:\n" +
                    violations.sorted().joinToString("\n"),
            )
        }
    }
}
