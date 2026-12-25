// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.androidApplication) apply false
    // Not applied in :app, AGP compiles Kotlin itself. This only sets the Kotlin version it uses
    alias(libs.plugins.jetbrainsKotlinAndroid) apply false
    alias(libs.plugins.aboutLibraries) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}