package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.fail

/** Keeps the feature/core/design structure from eroding. Any violation fails the build; there is no allowlist. */
class ArchitectureTest {
    private val root = "app.tandemforactual.ui"
    private val files =
        Konsist
            .scopeFromProduction("composeApp")
            .files
            .filter { it.packagee?.name?.startsWith(root) == true }

    private val googlePackages = listOf("com.google.android.gms", "com.google.android.play", "com.google.firebase")

    private val moduleNames = listOf("composeApp", "data", "api-client", "androidApp", "watch-protocol", "wearApp")

    private val allModules =
        moduleNames.flatMap { module ->
            Konsist.scopeFromProduction(module).files.map { module to it }
        }

    private fun sizeKey(
        module: String,
        name: String,
    ) = if (module == "composeApp") name else "$module:$name"

    private fun KoFileDeclaration.pkg() = packagee?.name.orEmpty()

    private fun KoFileDeclaration.feature() =
        pkg().removePrefix("$root.feature.").substringBefore('.').takeIf {
            pkg().startsWith("$root.feature.")
        }

    private fun check(
        rule: String,
        violations: List<String>,
    ) {
        if (violations.isNotEmpty()) fail("$rule violations:\n" + violations.sorted().joinToString("\n"))
    }

    @Test
    fun everyFileLivesInAnAllowedArea() {
        val allowed = listOf("app", "core", "design", "feature").map { "$root.$it" }
        check(
            "area",
            files
                .filter { f ->
                    allowed.none { f.pkg() == it || f.pkg().startsWith("$it.") }
                }.map { it.path.substringAfter("kotlin/") },
        )
    }

    @Test
    fun packageMatchesFolder() {
        check(
            "package",
            files
                .filterNot {
                    it.path
                        .substringBeforeLast('/')
                        .replace('/', '.')
                        .endsWith(it.pkg())
                }.map { it.path.substringAfter("kotlin/") },
        )
    }

    @Test
    fun featuresDoNotImportOtherFeatures() {
        check(
            "cross-feature",
            files
                .mapNotNull { f -> f.feature()?.let { own -> f to own } }
                .flatMap { (f, own) ->
                    f.imports
                        .map { it.name }
                        .filter { it.startsWith("$root.feature.") && !it.startsWith("$root.feature.$own.") }
                        .map { "${f.name} -> ${it.removePrefix("$root.feature.").substringBefore('.')}" }
                }.distinct(),
        )
    }

    @Test
    fun coreAndDesignDoNotDependOnFeaturesOrTheShell() {
        check(
            "layering",
            files
                .filter { it.pkg().startsWith("$root.core") || it.pkg().startsWith("$root.design") }
                .flatMap { f ->
                    f.imports
                        .map { it.name }
                        .filter { it.startsWith("$root.feature.") || it.startsWith("$root.app.") }
                        .map { "${f.name} -> ${it.removePrefix("$root.").substringBeforeLast('.')}" }
                }.distinct(),
        )
    }

    @Test
    fun featuresDoNotWriteSessionState() {
        val write = Regex("""\bmobileSession(?:\.\w+)+\s*(?:=(?!=)|\+=|-=)""")
        check(
            "session-write",
            files
                .filter { it.feature() != null }
                .flatMap { f -> write.findAll(f.text).map { "${f.name} ${it.value.substringBefore('=').trim().trimEnd('+', '-').trim()}" } }
                .distinct(),
        )
    }

    /**
     * Number fields use Tandem's own keypad, never the phone's number keyboard; only the text field card names those keyboard
     * types, to tell number fields apart.
     */
    @Test
    fun numberFieldsDoNotUseThePhonesKeyboard() {
        val phoneKeyboard = Regex("""KeyboardType\s*\.\s*(\w+\s*\.\s*)?(Number|Decimal|NumberPassword)\b""")
        check(
            "number-keyboard",
            files
                .filter { f -> f.name != "TextFieldCard" }
                .filter { phoneKeyboard.containsMatchIn(it.text) }
                .map { it.name },
        )
    }

    /**
     * Nothing uses Google Play services, Play libraries or Firebase: no import in any source set, and no build script,
     * catalog or manifest naming them.
     */
    @Test
    fun nothingUsesGooglePlayOrFirebase() {
        val imports =
            moduleNames.flatMap { module ->
                Konsist.scopeFromModule(module).files.flatMap { file ->
                    file.imports
                        .map { it.name }
                        .filter { name -> googlePackages.any { name.startsWith("$it.") } }
                        .map { "$module:${file.name} -> $it" }
                }
            }
        val mobile = File("..").canonicalFile
        if (!mobile.resolve("settings.gradle.kts").isFile) fail("Not run from a module of the mobile build: $mobile")
        val resolutionGuard = mobile.resolve("build.gradle.kts")
        val named = Regex("""com\.google\.(android\.gms|android\.play|firebase|gms)|play-services|firebase""")
        val config =
            mobile
                .walkTopDown()
                .maxDepth(GUARDED_FILE_DEPTH)
                .onEnter { it == mobile || (it.name != "build" && !it.name.startsWith(".")) }
                .filter { it.name.endsWith(".gradle.kts") || it.name == "libs.versions.toml" || it.name == "AndroidManifest.xml" }
                .filter { it != resolutionGuard && named.containsMatchIn(it.readText()) }
                .map { it.relativeTo(mobile).path }
                .toList()
        check("google-play", imports + config)
    }

    /** The watch app shows what the phone sends; it never reaches the budget, its database or the server. */
    @Test
    fun theWatchAppOnlyKnowsTheSummary() {
        check(
            "watch-scope",
            allModules
                .filter { (module, _) -> module == "wearApp" || module == "watch-protocol" }
                .flatMap { (module, file) ->
                    file.imports
                        .map { it.name }
                        .filter { it.startsWith("app.tandemforactual.") }
                        .filterNot { it.startsWith("app.tandemforactual.wear.") || it.startsWith("app.tandemforactual.watch.") }
                        .map { "$module:${file.name} -> $it" }
                }.distinct(),
        )
    }

    /** The library's own accessors throw an index error on text such as `"8`; the ones in data.json don't. */
    @Test
    fun jsonNumbersAreReadThroughTheSharedAccessors() {
        val libraryAccessors = listOf("int", "intOrNull", "long", "longOrNull").map { "kotlinx.serialization.json.$it" }
        check(
            "json-numbers",
            allModules
                .filterNot { (_, file) -> file.pkg() == "app.tandemforactual.data.json" }
                .flatMap { (module, file) ->
                    file.imports
                        .map { it.name }
                        .filter { it in libraryAccessors }
                        .map { "$module:${file.name} -> $it" }
                },
        )
    }

    @Test
    fun featuresDoNotRedefineDesignPartsOrUseRawMaterialOnes() {
        val designParts =
            files
                .filter { it.pkg().startsWith("$root.design") }
                .flatMap { f -> f.functions(includeNested = false, includeLocal = false) }
                .filter { it.hasAnnotationWithName("Composable") && !it.hasPrivateModifier }
                .map { it.name }
                .toSet()
        val outsideDesign = files.filterNot { it.pkg().startsWith("$root.design") }
        check(
            "design-parts",
            outsideDesign.flatMap { f ->
                f
                    .functions(includeNested = false, includeLocal = false)
                    .filter { it.hasAnnotationWithName("Composable") && it.name in designParts }
                    .map { "${f.name} defines ${it.name}, which design/ already has" } +
                    f.imports
                        .map { it.name }
                        .filter { import ->
                            RAW_MATERIAL_PARTS.any {
                                import == "androidx.compose.material.$it" ||
                                    import == "androidx.compose.material3.$it"
                            }
                        }.map { "${f.name} uses ${it.substringAfterLast('.')}, which a design part replaces" }
            },
        )
    }

    @Test
    fun filesStaySmall() {
        check(
            "size",
            allModules.filter { (_, f) -> codeLines(f.text, countHeader = false) > MAX_FILE_LINES }.map { (m, f) -> sizeKey(m, f.name) },
        )
    }

    @Test
    fun functionsStaySmall() {
        check(
            "function-size",
            allModules
                .flatMap { (m, f) ->
                    f
                        .functions(
                            includeNested = true,
                            includeLocal = false,
                        ).filter { codeLines(it.text, countHeader = true) > MAX_FUNCTION_LINES }
                        .map { "${sizeKey(m, f.name)}.${it.name}" }
                }.distinct(),
        )
    }

    @Test
    fun budgetMathsOracleStaysIndependentOfTheEngine() {
        val oracle = "app.tandemforactual.data.oracle"
        val oracleFiles = Konsist.scopeFromModule("data").files.filter { it.pkg() == oracle || it.pkg().startsWith("$oracle.") }
        if (oracleFiles.isEmpty()) fail("No files found in $oracle")
        val app = Regex("""\bapp\.tandemforactual\.[\w.]+""")
        check(
            "oracle-independence",
            oracleFiles.flatMap { f ->
                app
                    .findAll(f.text)
                    .map { it.value }
                    .filterNot { it == oracle || it.startsWith("$oracle.") }
                    .map { "${f.name} -> $it" }
            } +
                allModules.filter { (_, f) -> f.text.contains(oracle) }.map { (m, f) -> "$m:${f.name} -> $oracle" },
        )
    }

    /** Every store that can change the budget is opened with an explicit write lock, so read-only mode can't be skipped. */
    @Test
    fun budgetStoresAreOpenedWithTheWriteLock() {
        val guarded = Regex("""(?<![\w.])(LocalBudgetRepository|PlanningStore|PlanningSync|TandemApiClient)\(""")
        check(
            "write-lock",
            allModules
                .flatMap { (module, file) ->
                    guarded
                        .findAll(file.text)
                        .filterNot {
                            file.text
                                .substring(0, it.range.first)
                                .trimEnd()
                                .endsWith("class")
                        }.filterNot { "writeLock" in arguments(file.text, it.range.last) }
                        .map { "$module:${file.name} ${it.groupValues[1]}" }
                }.distinct(),
        )
    }

    /** Planning sync opens its transport only through PlanningSyncRoute, so every path honours the device's choice. */
    @Test
    fun planningTransportsOpenOnlyThroughTheRoute() {
        val opens = Regex("""\bplanningTransport\(|(?<![\w.])FolderPlanningTransport\(""")
        check(
            "planning-route",
            allModules
                .filter { (module, file) -> module != "data" && module != "api-client" && !file.path.endsWith("/PlanningSyncRoute.kt") }
                .filter { (_, file) -> opens.containsMatchIn(file.text) }
                .map { (module, file) -> "$module:${file.name}" },
        )
    }

    /** Only the guarded chokepoints touch the outbox, the planning records and Actual's CRDT writer directly. */
    @Test
    fun rawBudgetWritesStayBehindTheGuard() {
        val outbox = Regex("""\boutboxDao\(\)""")
        val writer = Regex("""(?<![\w.])(ActualWriter|ActualBudgetEdits)\(""")
        val planning =
            Regex(
                """planningRecordDao\(\)\s*\??\.\s*(upsert|insertMessage|replaceOlderMessage|storeIfNewer|markSent|saveClock|requeue\w*)\(""",
            )
        val writerFiles = setOf("api-client:ActualDirectBudget", "api-client:DemoBudgetBuilder")
        check(
            "raw-write",
            allModules.flatMap { (module, file) ->
                val pkg = file.pkg()
                listOfNotNull(
                    "outbox".takeIf {
                        outbox.containsMatchIn(file.text) && pkg != "app.tandemforactual.data.store" &&
                            pkg != "app.tandemforactual.data.database"
                    },
                    "crdt-writer".takeIf {
                        writer.containsMatchIn(file.text.replace(Regex("""class\s+(ActualWriter|ActualBudgetEdits)\("""), "")) &&
                            pkg != "app.tandemforactual.data.actual" &&
                            "$module:${file.name}" !in writerFiles
                    },
                    "planning-records".takeIf { planning.containsMatchIn(file.text) && pkg != "app.tandemforactual.data.planning" },
                ).map { "$module:${file.name} $it" }
            },
        )
    }

    /**
     * On a driver with its own connection pool a transaction belongs to a thread, so one that suspends into another
     * database can wait for ever. They stay in the store package, and out of any function that is given two databases.
     */
    @Test
    fun transactionsNeverSpanTwoDatabases() {
        val transaction = Regex("""\b(withWriteTransaction|withReadTransaction|useWriterConnection|useReaderConnection)\b""")
        val receiver = Regex("""\bfun\s+(<[^>]*>\s*)?TandemDatabase\??\.""")
        val parameter = Regex(""":\s*TandemDatabase\b""")
        check(
            "transaction",
            allModules.flatMap { (module, file) ->
                val outside =
                    "$module:${file.name} outside the store".takeIf {
                        transaction.containsMatchIn(file.text) && file.pkg() != "app.tandemforactual.data.store"
                    }
                val spanning =
                    file
                        .functions(includeNested = true, includeLocal = true)
                        .filter { transaction.containsMatchIn(it.text) }
                        .filter { function ->
                            val declared = function.text.substring(function.text.indexOf("fun "))
                            val given = parameter.findAll(arguments(declared, declared.indexOf('('))).count()
                            given + (if (receiver.containsMatchIn(declared)) 1 else 0) > 1
                        }.map { "$module:${file.name}.${it.name} has two databases" }
                listOfNotNull(outside) + spanning
            },
        )
    }

    /** The text between the parenthesis at [open] and the one that closes it. */
    private fun arguments(
        text: String,
        open: Int,
    ): String {
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return text.substring(open, index)
            }
        }
        return text.substring(open)
    }

    /** Lines that hold code: blank lines, comments, and a file's package and imports don't count. */
    private fun codeLines(
        text: String,
        countHeader: Boolean,
    ): Int =
        text.lines().count { line ->
            val trimmed = line.trim()
            trimmed.isNotEmpty() &&
                !trimmed.startsWith("//") &&
                !trimmed.startsWith("/*") &&
                !trimmed.startsWith("*") &&
                (countHeader || !(trimmed.startsWith("import ") || trimmed.startsWith("package ")))
        }

    private companion object {
        const val MAX_FILE_LINES = 600
        const val MAX_FUNCTION_LINES = 80
        const val GUARDED_FILE_DEPTH = 4
        val RAW_MATERIAL_PARTS = listOf("TextButton", "CircularProgressIndicator")
    }
}
