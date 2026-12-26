plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.remote.swim.phone"
    compileSdk = 35

    defaultConfig {
        // The phone and the watch only see each other's data when both apps have
        // the same application id and the same signature.
        applicationId = "com.remote.swim"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "2.8.1"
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
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // The way to Samsung Health. The versions after this one need a newer Android Gradle plugin; what is used here is the same in them.
    implementation("androidx.health.connect:connect-client:1.1.0-alpha12")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.health.connect:connect-testing:1.0.0-alpha02")
}
