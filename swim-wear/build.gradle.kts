plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.remote.swim.wear"
    compileSdk = 35

    defaultConfig {
        // The phone and the watch only see each other's data when both apps have
        // the same application id and the same signature.
        applicationId = "com.remote.swim"
        minSdk = 30
        // From 34 on, waking the screen needs a permission that only adb can grant.
        targetSdk = 33
        versionCode = 1005
        versionName = "2.3"
    }

    signingConfigs {
        // A shared debug key (standard public password) so that every build can update the last one.
        getByName("debug") {
            storeFile = rootProject.file("swim-signing/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildFeatures {
        viewBinding = true
    }

    lint {
        // Installed by hand, not from the Play Store.
        disable += "ExpiredTargetSdkVersion"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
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
    implementation(project(":swim-core"))
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity:1.8.0")
    implementation("androidx.wear:wear:1.3.0")
    implementation("androidx.wear:wear-ongoing:1.0.0")
    implementation("androidx.health:health-services-client:1.0.0")
    implementation("com.google.guava:guava:32.0.1-android")
    implementation("androidx.concurrent:concurrent-futures-ktx:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
