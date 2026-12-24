package app.tandemforactual.architecture

import kotlin.test.Test
import kotlin.test.assertEquals

class NumberKeypadScannerTest {
    @Test
    fun scannerFollowsCallersToTheKeypad() {
        val sources =
            mapOf(
                "A.kt" to
                    """
                    fun Screen() {
                        ProvideNumberKeypad(separators) { Card() }
                    }

                    fun Card() {
                        Field()
                    }

                    fun Field() {
                        FormNumberField("id")
                    }
                    """.trimIndent(),
                "B.kt" to
                    """
                    fun Lonely() {
                        FormNumberField("other")
                    }

                    fun Mixed() {
                        Shared()
                    }

                    fun Shared() {
                        AmountTextField(settings)
                    }

                    fun Page() {
                        NumberKeypadPage(separators) { Shared() }
                    }
                    """.trimIndent(),
            )
        assertEquals(listOf("B.kt: Lonely", "B.kt: Shared"), NumberKeypadScanner.violations(sources).sorted())
    }
}
