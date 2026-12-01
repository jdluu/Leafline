plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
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
        versionCode = 27
        // Pre-release: 0.y.z; MINOR bumps (0.1.0+) per the versioning policy in AGENTS.md.
        versionName = "0.5.0"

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
            isMinifyEnabled = false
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

    implementation(libs.coroutines.android)
    implementation(libs.work.runtime.ktx)

    implementation(libs.okhttp)
    testImplementation(libs.okhttp.mockwebserver)

    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
