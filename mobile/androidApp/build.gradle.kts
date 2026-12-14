import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.baselineProfile)
  alias(libs.plugins.jetbrainsCompose)
  alias(libs.plugins.composeCompiler)
  alias(libs.plugins.ksp)
  alias(libs.plugins.ktlint)
  alias(libs.plugins.cyclonedx)
}

val tandemVersionName =
  providers.gradleProperty("tandemVersionName").orElse(
    providers
      .exec { commandLine("bash", rootDir.resolve("../scripts/version.sh").path, "local") }
      .standardOutput
      .asText
      .map { it.trim() },
  )

val signingChannel = providers.gradleProperty("tandemSigningChannel").orNull
val signingKey =
  listOf("KEYSTORE", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
    .associateWith { providers.environmentVariable("TANDEM_ANDROID_$it").orNull.orEmpty() }
if (signingChannel != null) {
  require(signingChannel == "nightly" || signingChannel == "release") {
    "tandemSigningChannel must be nightly or release."
  }
  require(signingKey.values.all { it.isNotBlank() }) {
    "Signing the $signingChannel build needs TANDEM_ANDROID_KEYSTORE, TANDEM_ANDROID_KEYSTORE_PASSWORD, " +
      "TANDEM_ANDROID_KEY_ALIAS, and TANDEM_ANDROID_KEY_PASSWORD."
  }
}

android {
  namespace = "app.tandemforactual.android"
  compileSdk = 37

  androidResources {
    noCompress += "tflite"
  }

  defaultConfig {
    applicationId = "app.tandemforactual.android"
    minSdk = 26
    targetSdk = 37
    versionCode = providers.gradleProperty("tandemVersionCode").orNull?.toIntOrNull() ?: 1
    versionName = tandemVersionName.get()
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  if (signingChannel != null) {
    signingConfigs {
      create(signingChannel) {
        storeFile = file(signingKey.getValue("KEYSTORE"))
        storePassword = signingKey.getValue("KEYSTORE_PASSWORD")
        keyAlias = signingKey.getValue("KEY_ALIAS")
        keyPassword = signingKey.getValue("KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    getByName("debug") {
      applicationIdSuffix = ".localtest"
    }

    getByName("release") {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      //noinspection ChromeOsAbiSupport
      ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
      if (signingChannel != null) {
        signingConfig = signingConfigs.getByName(signingChannel)
      }
      if (signingChannel == "nightly") {
        applicationIdSuffix = ".nightly"
      }
    }

    create("nonMinifiedRelease") {
      applicationIdSuffix = ".profile"
    }
  }

  compileOptions {
    isCoreLibraryDesugaringEnabled = true
  }

  buildFeatures {
    buildConfig = true
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }

  baselineProfile {
    saveInSrc = true
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  packaging {
    jniLibs.keepDebugSymbols += "**/*.so"
    resources.excludes += listOf("DebugProbesKt.bin", "META-INF/versions/*/OSGI-INF/MANIFEST.MF")
  }

  lint {
    warningsAsErrors = true
  }
}

dependencies {
  coreLibraryDesugaring(libs.desugarJdkLibs)
  implementation(project(":composeApp"))
  implementation(project(":data"))
  implementation(project(":api-client"))
  implementation(project(":watch-protocol"))
  implementation(project(":wearable-play"))
  implementation(libs.okhttp)
  implementation(libs.room3Runtime)
  implementation(libs.coroutinesCore)
  implementation(libs.workRuntimeKtx)
  implementation(libs.activityCompose)
  implementation(libs.windowManager)
  implementation(libs.coreSplashScreen)
  implementation(libs.biometric)
  implementation(libs.browser)
  implementation(libs.fragment)
  implementation(libs.sqlcipher)
  implementation(libs.profileInstaller)
  implementation(libs.taskerPluginLibrary)
  implementation(libs.appfunctions)
  ksp(libs.appfunctionsCompiler)
  implementation(libs.composeRuntimeAndroid)
  implementation(libs.composeUiAndroid)
  implementation(libs.composeFoundationAndroid)
  implementation(libs.composeMaterialAndroid)
  testImplementation(libs.junit)
  testImplementation(libs.coroutinesTest)
  testImplementation(libs.robolectric)
  testImplementation(libs.windowTesting)
  testImplementation(libs.appfunctionsTesting)
  testImplementation(libs.workTesting)
  testImplementation(libs.sqliteFramework)
  androidTestImplementation(libs.androidxTestRunner)
  androidTestImplementation(libs.androidxTestExtJunit)
  add("baselineProfile", project(":baselineprofile"))
}

androidComponents {
  finalizeDsl { android ->
    // The benchmark build runs on x86_64 emulators in CI, so it keeps every ABI the release build may filter out.
    val benchmark = android.buildTypes.findByName("benchmarkRelease")
    benchmark?.ndk?.abiFilters?.clear()
  }
}

configurations.configureEach {
  listOf("ai-delivery", "asset-delivery", "core-common").forEach {
    exclude(group = "com.google.android.play", module = it)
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
  systemProperty("kotlinx.coroutines.stacktrace.recovery", "false")
  dependsOn(prepareRobolectricSdk)
  val sdkDirectory = prepareRobolectricSdk.map { it.destinationDir.absolutePath }
  jvmArgumentProviders.add(
    CommandLineArgumentProvider {
      listOf("-Drobolectric.offline=true", "-Drobolectric.dependency.dir=${sdkDirectory.get()}")
    },
  )
}

tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
  includeConfigs = listOf("releaseRuntimeClasspath")
  failOnUnresolvedDependencies = true
  projectType = Component.Type.APPLICATION
  componentGroup = "app.tandemforactual"
  componentName = "Tandem"
  componentVersion = tandemVersionName
  xmlOutput.convention(null as RegularFile?)
}
