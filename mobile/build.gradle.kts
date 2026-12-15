plugins {
  alias(libs.plugins.kotlinMultiplatform) apply false
  alias(libs.plugins.kotlinSerialization) apply false
  alias(libs.plugins.androidKmpLibrary) apply false
  alias(libs.plugins.androidApplication) apply false
  alias(libs.plugins.androidLibrary) apply false
  alias(libs.plugins.androidTest) apply false
  alias(libs.plugins.baselineProfile) apply false
  alias(libs.plugins.jetbrainsCompose) apply false
  alias(libs.plugins.composeCompiler) apply false
  alias(libs.plugins.openapiKmpGen) apply false
  alias(libs.plugins.ktlint) apply false
  alias(libs.plugins.detekt) apply false
  alias(libs.plugins.kover) apply false
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.room3) apply false
  alias(libs.plugins.cyclonedx) apply false
}

val fuzzTestTasks =
  mapOf(
    "api-client" to "jvmTest",
    "composeApp" to "testAndroidHostTest",
    "data" to "jvmTest",
    "watch-protocol" to "jvmTest",
  )

subprojects {
  configurations.configureEach {
    val playCore = listOf("ai-delivery", "asset-delivery", "core-common")
    playCore.forEach { exclude(group = "com.google.android.play", module = it) }
    resolutionStrategy.eachDependency {
      val group = requested.group
      val google = listOf("com.google.android.gms", "com.google.android.play", "com.google.firebase")
      val banned = google.any { group == it || group.startsWith("$it.") }
      if (banned && !(group == "com.google.android.play" && requested.name in playCore)) {
        throw GradleException("$group:${requested.name} is from Google Play or Firebase, which Tandem never uses")
      }
    }
  }
  fuzzTestTasks[name]?.let { testTask ->
    tasks.register<Sync>("fuzzBundle") {
      group = "verification"
      description = "Collects the fuzz targets and the classpath they run on, for scripts/fuzz-parsers.sh."
      val classpath = tasks.named<Test>(testTask).get().classpath
      from(classpath.filter { it.isFile }) {
        into("lib")
        eachFile { name = "${Integer.toHexString(file.path.hashCode())}-$name" }
      }
      from(classpath.filter { it.isDirectory }) { into("classes") }
      duplicatesStrategy = DuplicatesStrategy.EXCLUDE
      into(layout.buildDirectory.dir("fuzz-bundle"))
    }
  }
  tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    compilerOptions {
      allWarningsAsErrors.set(true)
      freeCompilerArgs.add("-Xexpect-actual-classes")
    }
  }
  tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
  }
  plugins.withId("org.jlleitschuh.gradle.ktlint") {
    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
      version.set(libs.versions.ktlint.get())
    }
    apply(plugin = "dev.detekt")
    extensions.configure<dev.detekt.gradle.extensions.DetektExtension> {
      buildUponDefaultConfig.set(true)
      source.setFrom("src", "build.gradle.kts")
    }
    tasks.named("ktlintCheck") { dependsOn("detekt") }
  }
}

val ktlintCliDependencies = configurations.dependencyScope("ktlintCliDependencies")
val ktlintCli =
  configurations.resolvable("ktlintCli") {
    extendsFrom(ktlintCliDependencies.get())
    attributes {
      attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
      attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
      attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
      attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
      attribute(
        TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE,
        objects.named(TargetJvmEnvironment.STANDARD_JVM),
      )
    }
  }

dependencies {
  add(ktlintCliDependencies.name, "com.pinterest.ktlint:ktlint-cli:${libs.versions.ktlint.get()}")
}

tasks.register<JavaExec>("ktlint") {
  group = "verification"
  description = "Checks all mobile Kotlin with the pinned ktlint, as scripts/ktlint.sh does."
  classpath(ktlintCli)
  mainClass.set("com.pinterest.ktlint.Main")
  workingDir = rootDir.parentFile
  jvmArgs("--sun-misc-unsafe-memory-access=allow")
  args("--relative", "mobile/**/src/**/*.kt", "mobile/**/*.kts", "!**/build/**", "!mobile/settings.gradle.kts")
}
