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
        versionCode = 2
        versionName = "1.1"
    }

    // One fixed key, so each new APK installs over the previous one (data kept) and so the
    // Google sign-in (OAuth client registered with this key's SHA-1) keeps working.
    signingConfigs {
        create("hisabati") {
            storeFile = file("hisabati.keystore")
            storePassword = "hisabati"
            keyAlias = "hisabati"
            keyPassword = "hisabati"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("hisabati")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("hisabati")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // Google account sign-in and permission to use the user's Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    testImplementation("junit:junit:4.13.2")
}
