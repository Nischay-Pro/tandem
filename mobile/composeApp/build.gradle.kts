import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.w3c.dom.Element

plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.androidKmpLibrary)
  alias(libs.plugins.jetbrainsCompose)
  alias(libs.plugins.composeCompiler)
  alias(libs.plugins.ktlint)
}

val repositoryRoot = rootProject.projectDir.parentFile
val generatedTheSvgResources = layout.buildDirectory.dir("generated/thesvg-icon-pack/composeResources")
val combinedComposeResources =
  tasks.register<Sync>("combineCommonComposeResources") {
    dependsOn("generateTheSvgIconPack")
    from(generatedTheSvgResources)
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    into(layout.buildDirectory.dir("generated/combinedComposeResources"))
  }
val usePreGeneratedIconPack =
  providers.environmentVariable("TANDEM_PREGENERATED_ICON_PACK").map { it == "true" }.orElse(false)
val isMacOsHost = providers.systemProperty("os.name").map { it.startsWith("Mac") }.orElse(false)
val generateTheSvgIconPack =
  tasks.register<Exec>("generateTheSvgIconPack") {
    group = "build setup"
    description = "Creates offline Compose merchant resources from pinned catalogs and documented brand sources."
    val requirePreGeneratedIconPack = isMacOsHost.get()
    enabled = requirePreGeneratedIconPack || !usePreGeneratedIconPack.get()
    if (requirePreGeneratedIconPack) {
      val catalog = generatedTheSvgResources.get().file("files/merchant-icon-catalog.json").asFile
      val missingPackMessage =
        "On macOS the merchant icon pack must be generated on Linux and downloaded into " +
          "${generatedTheSvgResources.get().asFile}. See the merchant_icon_pack job in .github/workflows/ci.yml."
      onlyIf("the pregenerated merchant icon pack is missing") { !catalog.exists() }
      doFirst { throw GradleException(missingPackMessage) }
    }
    workingDir = repositoryRoot
    commandLine(
      "node",
      repositoryRoot.resolve("scripts/generate-thesvg-icon-pack.mjs").absolutePath,
      "--output",
      generatedTheSvgResources.get().asFile.absolutePath,
    )
    inputs.files(
      repositoryRoot.resolve("scripts/generate-thesvg-icon-pack.mjs"),
      repositoryRoot.resolve("mobile/branding/tandem-mark.svg"),
      repositoryRoot.resolve("mobile/branding/tandem-mark-light.svg"),
      repositoryRoot.resolve("mobile/composeApp/third_party/merchant-icons/panera-bread-wordmark.svg"),
      repositoryRoot.resolve("mobile/composeApp/third_party/Apache-2.0.txt"),
      repositoryRoot.resolve("package.json"),
      repositoryRoot.resolve("pnpm-lock.yaml"),
    )
    inputs.files(
      fileTree(repositoryRoot.resolve("node_modules/.pnpm/@thesvg+icons@4.0.4/node_modules/@thesvg/icons")),
      fileTree(repositoryRoot.resolve("node_modules/.pnpm/@rei+cedar-icons@2.6.1/node_modules/@rei/cedar-icons")),
      fileTree(repositoryRoot.resolve("node_modules/.pnpm/@resvg+resvg-js@2.6.2/node_modules/@resvg/resvg-js")),
    )
    outputs.dir(generatedTheSvgResources)
  }

@CacheableTask
abstract class GenerateTranslationCoverage : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val stringFiles: ConfigurableFileCollection

  @get:OutputDirectory
  abstract val outputDirectory: DirectoryProperty

  @TaskAction
  fun generate() {
    val keys = stringFiles.files.associate { it.parentFile.name to resourceNames(it) }
    val english = keys.getValue("values")
    val coverage =
      keys
        .filterKeys { it != "values" }
        .mapKeys { (folder, _) -> folder.removePrefix("values-").replace("-r", "-") }
        .filterKeys { !Regex("^en(-|$)").containsMatchIn(it) }
        .mapValues { (_, names) -> english.intersect(names).size * 100 / english.size }
        .toSortedMap()
    val entries = coverage.entries.joinToString("") { (tag, percent) -> """        "$tag" to $percent,""" + "\n" }
    val file = outputDirectory.file("app/tandemforactual/ui/core/format/TranslationCoverage.kt").get().asFile
    file.parentFile.mkdirs()
    val header =
      """
      package app.tandemforactual.ui.core.format

      /** Generated during the build: the share of English strings each language translates. */
      internal val TRANSLATION_COVERAGE: Map<String, Int> =
          mapOf(

      """.trimIndent()
    file.writeText(header + entries + "    )\n")
  }

  private fun resourceNames(file: File): Set<String> {
    val nodes =
      DocumentBuilderFactory
        .newInstance()
        .newDocumentBuilder()
        .parse(file)
        .documentElement.childNodes
    return (0 until nodes.length)
      .map { nodes.item(it) }
      .filterIsInstance<Element>()
      .filter { it.tagName == "string" || it.tagName == "plurals" }
      .map { it.getAttribute("name") }
      .toSet()
  }
}

val generateTranslationCoverage =
  tasks.register<GenerateTranslationCoverage>("generateTranslationCoverage") {
    stringFiles.from(fileTree("src/commonMain/composeResources") { include("values*/strings.xml") })
    outputDirectory.set(layout.buildDirectory.dir("generated/translationCoverage/commonMain/kotlin"))
  }

val svgIconPackConsumers =
  setOf(
    "copyAndroidMainComposeResourcesToAndroidAssets",
    "prepareComposeResourcesTaskForCommonMain",
    "copyNonXmlValueResourcesForCommonMain",
    "convertXmlValueResourcesForCommonMain",
  )

tasks.configureEach {
  if (name in svgIconPackConsumers) {
    dependsOn(generateTheSvgIconPack)
  }
}

kotlin {
  android {
    namespace = "app.tandemforactual.ui"
    compileSdk {
      version = release(37) { minorApiLevel = 1 }
    }
    minSdk = 26

    androidResources {
      enable = true
    }

    withHostTest {
      isIncludeAndroidResources = true
    }
  }
  listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
    target.binaries.framework {
      baseName = "ComposeApp"
      isStatic = true
      // The whole-program call-graph passes outgrew the macOS runners' memory: hours of garbage collection, then out of memory.
      if (buildType == NativeBuildType.RELEASE) {
        freeCompilerArgs += "-Xdisable-phases=DevirtualizationAnalysis,RemoveRedundantCallsToStaticInitializersPhase,EscapeAnalysis"
      }
    }
  }

  sourceSets {
    commonMain.configure {
      kotlin.srcDir(generateTranslationCoverage.flatMap { it.outputDirectory })
    }
    commonTest.dependencies {
      implementation(kotlin("test"))
      implementation(libs.ktorClientMock)
    }
    getByName("iosSimulatorArm64Test") {
      dependencies {
        implementation(kotlin("test"))
        implementation(libs.coroutinesTest)
      }
    }
    commonMain.dependencies {
      implementation(project(":data"))
      implementation(project(":watch-protocol"))
      implementation(libs.room3Runtime)
      implementation(project(":api-client"))
      implementation(libs.composeRuntime)
      implementation(libs.composeFoundation)
      implementation(libs.composeAnimation)
      implementation(libs.composeIconsLucide)
      implementation(libs.composeResources)
      implementation(libs.qrcodeKotlin)
      implementation(libs.composeUi)
      implementation(libs.composeMaterial)
    }
    androidMain.dependencies {
      implementation(libs.activityCompose)
      implementation(libs.litert)
      implementation(libs.zxingCore)
      implementation(libs.cameraCore)
      implementation(libs.cameraCamera2)
      implementation(libs.cameraLifecycle)
      implementation(libs.cameraCompose)
      implementation(libs.windowManager)
    }
    getByName("androidHostTest") {
      dependencies {
        implementation(kotlin("test"))
        implementation(libs.room3Runtime)
        implementation(libs.sqliteFramework)
        implementation(libs.composeUiTestJunit4)
        implementation(libs.composeUiTestManifest)
        implementation(libs.espressoCore)
        implementation(libs.robolectric)
        implementation(libs.windowTesting)
        implementation(libs.konsist)
        runtimeOnly(libs.jazzer)
      }
    }
  }
}

composeCompiler {
  stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
  if (providers.gradleProperty("composeReports").isPresent) {
    reportsDestination.set(layout.buildDirectory.dir("compose-reports"))
    metricsDestination.set(layout.buildDirectory.dir("compose-metrics"))
  }
}

ktlint {
  filter {
    exclude { element -> element.file.path.contains("/build/generated/") }
    include("**/src/**/*.kt", "**/*.kts")
  }
}

val robolectricSdk = configurations.create("robolectricSdk") { isTransitive = false }
val robolectricSdk35 = configurations.create("robolectricSdk35") { isTransitive = false }

dependencies {
  robolectricSdk(libs.robolectricSdk)
  robolectricSdk35(libs.robolectricSdk35)
}

val prepareRobolectricSdk =
  tasks.register<Sync>("prepareRobolectricSdk") {
    from(robolectricSdk, robolectricSdk35)
    into(layout.buildDirectory.dir("robolectric-sdk"))
  }

tasks.withType<Test>().configureEach {
  jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED")
  maxHeapSize = "2g"
  inputs
    .files(
      fileTree(rootDir) {
        include("*.gradle.kts", "*/build.gradle.kts", "gradle/libs.versions.toml", "*/src/*/AndroidManifest.xml")
      },
    ).withPropertyName("googleGuardFiles")
    .withPathSensitivity(PathSensitivity.RELATIVE)
  testLogging { exceptionFormat = TestExceptionFormat.FULL }
  dependsOn(prepareRobolectricSdk)
  val sdkDirectory = prepareRobolectricSdk.map { it.destinationDir.absolutePath }
  jvmArgumentProviders.add(
    CommandLineArgumentProvider {
      listOf("-Drobolectric.offline=true", "-Drobolectric.dependency.dir=${sdkDirectory.get()}")
    },
  )
}

compose.resources {
  packageOfResClass = "app.tandemforactual.ui.generated.resources"
  customDirectory(
    sourceSetName = "commonMain",
    directoryProvider = combinedComposeResources.map { it.destinationDirectory.get() },
  )
}
