import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.composeCompiler)
  alias(libs.plugins.ktlint)
}

val phoneVersionCode = providers.gradleProperty("tandemVersionCode").orNull?.toIntOrNull() ?: 1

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
  namespace = "app.tandemforactual.wear"
  compileSdk {
    version = release(37) { minorApiLevel = 1 }
  }

  defaultConfig {
    applicationId = "app.tandemforactual.android"
    minSdk = 30
    targetSdk = 37
    versionCode = 1_000_000_000 + phoneVersionCode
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
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
      if (signingChannel != null) {
        signingConfig = signingConfigs.getByName(signingChannel)
      }
      if (signingChannel == "nightly") {
        applicationIdSuffix = ".nightly"
      }
    }
  }

  buildFeatures {
    compose = true
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  packaging {
    jniLibs.keepDebugSymbols += "**/*.so"
  }

  lint {
    warningsAsErrors = true
  }
}

dependencies {
  implementation(project(":watch-protocol"))
  implementation(libs.activityCompose)
  implementation(libs.composeUiAndroid)
  implementation(libs.composeFoundationAndroid)
  implementation(libs.wearComposeMaterial3)
  implementation(libs.wearComposeFoundation)
  implementation(libs.wearComposeNavigation)
  implementation(libs.wearInput)
  implementation(libs.wearTiles)
  implementation(libs.wearProtolayout)
  implementation(libs.wearProtolayoutMaterial3)
  implementation(libs.wearProtolayoutExpression)
  implementation(libs.wearComplicationsDataSource)
  implementation(libs.concurrentFuturesKtx)
  implementation(libs.workRuntimeKtx)
  implementation(libs.qrcodeKotlin)
  implementation(libs.coroutinesCore)
  testImplementation(libs.junit)
  testImplementation(libs.zxingCore)
  testImplementation(libs.robolectric)
  testImplementation(libs.workTesting)
  testImplementation(libs.coroutinesTest)
  testImplementation(libs.wearTilesTesting)
  testImplementation(libs.composeUiTestJunit4)
  debugImplementation(libs.composeUiTestManifest)
  testImplementation(libs.espressoCore)
  androidTestImplementation(libs.androidxTestRunner)
  androidTestImplementation(libs.androidxTestExtJunit)
}

val robolectricSdk = configurations.create("robolectricSdk") { isTransitive = false }

dependencies {
  robolectricSdk(libs.robolectricSdk)
}

val prepareRobolectricSdk =
  tasks.register<Sync>("prepareRobolectricSdk") {
    from(robolectricSdk)
    into(layout.buildDirectory.dir("robolectric-sdk"))
  }

tasks.withType<Test>().configureEach {
  testLogging { exceptionFormat = TestExceptionFormat.FULL }
  dependsOn(prepareRobolectricSdk)
  val sdkDirectory = prepareRobolectricSdk.map { it.destinationDir.absolutePath }
  jvmArgumentProviders.add(
    CommandLineArgumentProvider {
      listOf("-Drobolectric.offline=true", "-Drobolectric.dependency.dir=${sdkDirectory.get()}")
    },
  )
}
