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
                    includeGroup("org.jetbrains.kotlin")
                }
            }
        }
        mavenCentral()
        // sherpa-onnx publishes its official Android library only as a release file.
        ivy {
            name = "SherpaOnnxReleases"
            url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download")
            patternLayout { artifact("v[revision]/[module]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("com.k2fsa", "sherpa-onnx") }
        }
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
    ":feature:audiobook",
    ":feature:library",
    ":feature:notes",
    ":feature:sharecard",
    ":library:readium",
)

// Benchmarks use a dedicated, seeded app variant and are opt-in for normal builds.
if (providers.gradleProperty("enableBenchmarks").orNull == "true") include(":benchmark")
