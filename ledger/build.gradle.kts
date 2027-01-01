plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.remote.ledger"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.remote.ledger"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "2.0"
    }

    // No signing key here, and never commit one: this repository is public.
    // CI builds an unsigned release APK; it is signed afterwards with the owner's private key.
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // Unlocking with the phone's fingerprint or screen lock.
    implementation("androidx.biometric:biometric:1.1.0")
    // Google account sign-in and permission to use the user's Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
