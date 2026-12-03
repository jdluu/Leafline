plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

allprojects {
    group = "com.jdluu.leafline"
    version = "0.0.1-SNAPSHOT"
}

tasks.register<Delete>("clean") {
    delete(layout.buildDirectory)
}
