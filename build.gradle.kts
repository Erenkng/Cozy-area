buildscript {
    dependencies {
        // AGP 9 Kotlin'i kendi getiriyor ama eskisini; burada libs.versions.toml'daki sürüme yükseltiliyor.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.compose.desktop) apply false
}
