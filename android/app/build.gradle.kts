plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ns.gatetracker"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ns.gatetracker"
        minSdk = 26
        ndk { abiFilters += "arm64-v8a" }
        targetSdk = 34
        versionCode = 0 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // Same signing key every build, so new versions install over old ones
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { jniLibs { useLegacyPackaging = true } }   // compressed native libraries: smaller APK
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xskip-metadata-version-check")   // same as Google's AI Edge Gallery
    }
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")   // offline AI
}
