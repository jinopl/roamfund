plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Release version, e.g. -Proamfund.version=1.2.3 (the release workflow passes the tag). 1.2.3 → versionCode 10203.
val releaseVersion = (findProperty("roamfund.version") as String?)?.removePrefix("v")
val releaseCode = releaseVersion?.split(".")?.map(String::toInt)?.let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }

// The release key stays outside git; builds are signed only when its path and password are given.
val keystorePath: String? = System.getenv("ROAMFUND_KEYSTORE")
val keystorePassword: String? = System.getenv("ROAMFUND_KEYSTORE_PASSWORD")

android {
    // Kotlin package. Differs from applicationId because `in` is a Kotlin keyword.
    namespace = "opsjp.roamfund"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "in.opsjp.roamfund"
        minSdk = 28
        targetSdk = 37
        versionCode = releaseCode ?: 1
        versionName = releaseVersion ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "roamfund"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            // R8: drops unused library code and resources. Libraries ship their own keep rules.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
    }
}

room {
    // Schema history in git, needed to write migrations once real trips exist.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.auth)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
}
