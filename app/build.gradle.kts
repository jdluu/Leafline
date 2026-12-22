plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

val appVersionName: String = providers.gradleProperty("leafline.versionName").orNull
    ?: run {
        val tag = runCatching {
            providers.exec {
                commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*.[0-9]*.[0-9]*")
                isIgnoreExitValue = true
            }.standardOutput.asText.get().trim()
        }.getOrDefault("")
        tag.removePrefix("v").ifBlank { "0.0.0" } + "+dev"
    }

fun versionCodeFor(name: String): Int {
    val (major, minor, patch) = Regex("""^(\d+)\.(\d+)\.(\d+)""").find(name)?.destructured
        ?: error("Version \"$name\" is not MAJOR.MINOR.PATCH")
    require(minor.toInt() < 100 && patch.toInt() < 100) {
        "Version $name: MINOR and PATCH must stay under 100 for the versionCode scheme"
    }
    return maxOf(1, major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt())
}

android {
    namespace = "com.jdluu.leafline"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }


    defaultConfig {
        applicationId = "com.jdluu.leafline"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeFor(appVersionName)
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        val hardcoverClientId = (project.findProperty("leafline.hardcoverClientId") as String?)
            ?: System.getenv("HARDCOVER_CLIENT_ID")
            ?: ""
        buildConfigField("String", "HARDCOVER_CLIENT_ID", "\"$hardcoverClientId\"")

    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    signingConfigs {
        create("release") {
            val storeFile = (project.findProperty("LEAFLINE_STORE_FILE") as? String)
                ?.takeIf { it.isNotBlank() }
            if (storeFile != null) {
                this.storeFile = project.file(storeFile)
                storePassword = project.findProperty("LEAFLINE_STORE_PASSWORD") as? String
                keyAlias = project.findProperty("LEAFLINE_KEY_ALIAS") as? String
                keyPassword = project.findProperty("LEAFLINE_KEY_PASSWORD") as? String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")
                ?.takeIf { it.storeFile != null }
                ?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    // Readium bundles a Divina comics player that EPUB never uses; libraries' non-English strings would mix into the English UI.
    androidResources {
        ignoreAssetsPatterns += "<dir>divina"
        localeFilters += "en"
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    // F-Droid rejects this signing block: it is encrypted with a Google Play key.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Read from disk by unit tests; undeclared, a changed file would reuse a cached pass.
tasks.withType<Test>().configureEach {
    inputs.files("src/androidTest/assets/test-book.epub", "../.github/ISSUE_TEMPLATE/problem.yml")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

baselineProfile {
    mergeIntoMain = true
    saveInSrc = true
    automaticGenerationDuringBuild = false
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.core.splashscreen)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.fragment.ktx)

    debugImplementation(libs.compose.ui.tooling)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)

    implementation(libs.room.ktx)
    implementation(libs.room.runtime)
    implementation(libs.gson)
    ksp(libs.room.compiler)

    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.readium.navigator)
    implementation(libs.readium.navigator.media.tts)
    // Compile-only: Readium brings media3 at runtime; this only exposes its types to our code.
    compileOnly(libs.media3.common)
    implementation(libs.readium.opds)
    // Already in the APK through Readium; declared to repair chapters the XML parser refuses.
    implementation(libs.jsoup)

    implementation(libs.coroutines.android)
    implementation(libs.work.runtime.ktx)

    implementation(libs.okhttp)
    testImplementation(libs.okhttp.mockwebserver)

    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
