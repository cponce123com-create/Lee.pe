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
        // Only on a CI retry after Maven Central throttles Kotlin build tools.
        if (System.getenv("GITHUB_ACTIONS") == "true" && providers.gradleProperty("leeKotlinMirror").orNull == "true") {
            maven {
                name = "KotlinToolsCentralMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
                content {
                    includeModule("org.jetbrains.kotlin", "kotlin-build-tools-compat")
                    includeModule("org.jetbrains.kotlin", "kotlin-build-tools-impl")
                }
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Lee.pe"
include(
    ":app",
    ":core:database",
    ":core:datastore",
    ":core:domain",
    ":core:ui",
    ":data",
    ":feature:library",
    ":feature:notes",
    ":feature:sharecard",
    ":library:readium",
)

// Benchmarks use a dedicated, seeded app variant and are opt-in for normal builds.
if (providers.gradleProperty("enableBenchmarks").orNull == "true") include(":benchmark")
