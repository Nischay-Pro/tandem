plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.androidKmpLibrary)
  alias(libs.plugins.ktlint)
  alias(libs.plugins.kover)
}

kotlin {
  applyDefaultHierarchyTemplate()
  jvm()
  android {
    namespace = "app.tandemforactual.watch"
    compileSdk {
      version = release(37) { minorApiLevel = 1 }
    }
    minSdk = 26

    withHostTest {}
  }
  iosArm64()
  iosSimulatorArm64()

  sourceSets {
    commonMain.dependencies {
      api(libs.serializationJson)
    }
    commonTest.dependencies {
      implementation(kotlin("test"))
    }
    val jvmAndAndroidMain =
      create("jvmAndAndroidMain") {
        dependsOn(commonMain.get())
        dependencies {
          api(libs.coroutinesCore)
          implementation(libs.cryptographyCore)
          implementation(libs.cryptographyOptimal)
          implementation(libs.bouncyCastle)
        }
      }
    jvmMain.get().dependsOn(jvmAndAndroidMain)
    getByName("androidMain").dependsOn(jvmAndAndroidMain)
    jvmTest.dependencies {
      implementation(kotlin("test"))
      implementation(libs.coroutinesTest)
      runtimeOnly(libs.jazzer)
    }
    getByName("androidHostTest") {
      dependencies {
        implementation(kotlin("test"))
      }
    }
  }
}

tasks.configureEach {
  if (name == "koverGenerateArtifactAndroid") {
    dependsOn("testAndroidHostTest")
  }
}

ktlint {
  filter {
    include("**/src/**/*.kt", "**/*.kts")
  }
}

kover {
  reports {
    verify {
      rule {
        minBound(100)
      }
    }
  }
}
