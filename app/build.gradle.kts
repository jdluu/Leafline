plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

// The release tag is the version; nothing in the tree has to be bumped. The release
// workflow passes the tag as -Pleafline.versionName. Every other build takes the newest
// release tag reachable from HEAD and marks itself "+dev", and a checkout without tags
// (shallow CI clones) builds as 0.0.0+dev.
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

// MAJOR * 10000 + MINOR * 100 + PATCH, so every later tag installs over an earlier one.
// 0.5.0 is 500, above the hand-kept 27 it replaced.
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
        // SDK pinning decision (#31): min 26 covers Android 8.0+ (the README's
        // stated floor, including most e-ink readers); target 36 tracks the
        // current platform. Revisit only with a concrete device requirement.
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeFor(appVersionName)
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        // Hardcover OAuth client id. It is not a secret (PKCE carries the proof), so it
        // comes from a Gradle property or CI variable rather than being hardcoded here:
        // set leafline.hardcoverClientId in ~/.gradle/gradle.properties, or the repo
        // variable HARDCOVER_CLIENT_ID for CI. Blank means the OAuth button is hidden
        // and only the pasted-token path is offered.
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
            // Release signing (#32): credentials never live in this repo. Set
            // them in ~/.gradle/gradle.properties (or CI secrets):
            //   LEAFLINE_STORE_FILE=/absolute/path/to/leafline-release.jks
            //   LEAFLINE_STORE_PASSWORD=...
            //   LEAFLINE_KEY_ALIAS=leafline
            //   LEAFLINE_KEY_PASSWORD=...
            // When the properties are absent the release build stays unsigned,
            // which is what F-Droid/Acres recipe builds produce anyway (they
            // sign with their own keys at packaging time).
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
            // Only attach the signing config once it has actually been
            // populated, so a credential-less environment still builds an
            // unsigned release APK instead of failing.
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
    // Readium bundles a player for Divina comics; Leafline opens only EPUB, so it never runs.
    // Leafline is written in English only. Libraries ship strings in dozens of languages, which
    // would make a mixed-language UI and add weight, so only English resources are packaged.
    androidResources {
        ignoreAssetsPatterns += "<dir>divina"
        localeFilters += "en"
    }
    // Robolectric tests read the app's strings, so messages are checked as the reader sees them.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// The profile is generated on a phone by :baselineprofile and checked in, so release
// builds and F-Droid never need a device. Regenerate with
// ./gradlew :app:generateBaselineProfile after a change to startup or the reader.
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
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    implementation(libs.okhttp)
    testImplementation(libs.okhttp.mockwebserver)

    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
