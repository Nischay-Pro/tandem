import java.lang.module.ModuleDescriptor.Version
import org.gradle.api.artifacts.VersionCatalogsExtension

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

gradle.allprojects {
    val catalog by lazy { extensions.getByType<VersionCatalogsExtension>().named("libs") }
    val floors by lazy {
        catalog
            .findBundle("dependencyFloors")
            .get()
            .get()
            .associate { "${it.group}:${it.name}" to it.version.orEmpty() }
    }
    val lz4 by lazy { catalog.findLibrary("lz4Java").get().get() }
    listOf(buildscript.configurations, configurations).forEach { container ->
        container.configureEach {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.lz4" && requested.name == "lz4-java") {
                    useTarget("${lz4.group}:${lz4.name}:${lz4.version}")
                    because("org.lz4:lz4-java is unmaintained; its security fixes ship as at.yawk.lz4:lz4-java")
                    return@eachDependency
                }
                val floor = floors["${requested.group}:${requested.name}"] ?: return@eachDependency
                val version = requested.version.orEmpty()
                val outdated = runCatching { Version.parse(version) < Version.parse(floor) }.getOrDefault(false)
                if (version.isEmpty() || outdated) {
                    useVersion(floor)
                    because("older versions have known vulnerabilities")
                }
            }
        }
    }
}

rootProject.name = "tandem-for-actual-mobile"

include(":api-client")
include(":data")
include(":composeApp")
include(":androidApp")
include(":baselineprofile")
include(":watch-protocol")
include(":wearable-play")
include(":wearApp")
