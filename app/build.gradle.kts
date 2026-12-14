plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.megatey.flirtkey"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.megatey.flirtkey"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.6.1"
    }

    // A fixed key so each new build installs over the old one.
    signingConfigs {
        create("personal") {
            storeFile = file("flirtkey.keystore")
            storePassword = "flirtkey"
            keyAlias = "flirtkey"
            keyPassword = "flirtkey"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("personal")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("personal")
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
