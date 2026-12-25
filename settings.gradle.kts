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
rootProject.name = "muzik"
include(":app")
// Bilgisayar uygulaması; ortak kodu app içinden derler (desktop/build.gradle.kts).
include(":desktop")
