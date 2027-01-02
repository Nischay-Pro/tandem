package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Keeps Compose naming checked for every source set, even where Android lint cannot analyze the source. */
class ComposableNamingTest {
    @Test
    fun unitAndValueComposablesUseTheirDistinctNamingStyles() {
        assertNull(namingProblem("BudgetScreen", ReturnKind.UNIT))
        assertNotNull(namingProblem("budgetScreen", ReturnKind.UNIT))
        assertNull(namingProblem("rememberBudget", ReturnKind.VALUE))
        assertNotNull(namingProblem("RememberBudget", ReturnKind.VALUE))
        assertNotNull(namingProblem("budget_screen", ReturnKind.VALUE))
    }

    @Test
    fun inferredReturnTypesAreAcceptedOnlyWhenKotlinMakesThemUnit() {
        assertEquals(ReturnKind.UNIT, returnKind(null, false, false, false))
        assertEquals(ReturnKind.UNIT, returnKind("kotlin.Unit", false, false, true))
        assertEquals(ReturnKind.VALUE, returnKind("kotlin.String", false, false, true))
        assertEquals(ReturnKind.VALUE, returnKind("kotlin.Unit", false, true, true))
        assertNull(returnKind(null, false, false, true))
        assertNull(returnKind("kotlin.Unit", true, false, false))
    }

    @Test
    fun everyComposableFunctionInTheModuleHasAValidName() {
        val composables =
            Konsist
                .scopeFromModule("composeApp")
                .files
                .flatMap { file ->
                    file
                        .functions(includeNested = true, includeLocal = true)
                        .filter { function -> function.annotations.any { it.fullyQualifiedName == COMPOSABLE } }
                        .map { file to it }
                }
        assertTrue(composables.isNotEmpty(), "No Compose functions were found in composeApp")

        val violations =
            composables.mapNotNull { (file, function) ->
                val kind = function.returnKind()
                if (kind == null) {
                    return@mapNotNull "${file.path}:${function.location} ${function.name} needs an explicit return type"
                }
                namingProblem(function.name, kind)?.let { "${file.path}:${function.location} ${function.name}: $it" }
            }
        assertTrue(violations.isEmpty(), violations.sorted().joinToString("\n"))
    }

    private fun KoFunctionDeclaration.returnKind(): ReturnKind? {
        val type = returnType ?: return returnKind(null, false, false, hasExpressionBody)
        val sourceDeclaration = type.sourceDeclaration
        return returnKind(
            if (hasReturnTypeOf(Unit::class)) "kotlin.Unit" else type.name,
            sourceDeclaration?.isTypeAlias == true || sourceDeclaration?.isImportAlias == true,
            type.isNullable,
            hasExpressionBody,
        )
    }

    private fun returnKind(
        sourceType: String?,
        isAlias: Boolean,
        isNullable: Boolean,
        hasExpressionBody: Boolean,
    ): ReturnKind? =
        when {
            sourceType == null && !hasExpressionBody -> ReturnKind.UNIT
            sourceType == null || isAlias -> null
            !isNullable && sourceType in setOf("Unit", "kotlin.Unit") -> ReturnKind.UNIT
            else -> ReturnKind.VALUE
        }

    private fun namingProblem(
        name: String,
        kind: ReturnKind,
    ): String? {
        val pattern =
            when (kind) {
                ReturnKind.UNIT -> PASCAL_CASE
                ReturnKind.VALUE -> CAMEL_CASE
            }
        return if (pattern.matches(name)) null else "must use ${kind.style}"
    }

    private enum class ReturnKind(
        val style: String,
    ) {
        UNIT("PascalCase for a Unit composable"),
        VALUE("camelCase for a value-returning composable"),
    }

    private companion object {
        const val COMPOSABLE = "androidx.compose.runtime.Composable"
        val PASCAL_CASE = Regex("[A-Z][A-Za-z0-9]*")
        val CAMEL_CASE = Regex("[a-z][A-Za-z0-9]*")
    }
}
