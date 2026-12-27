plugins {
    id("com.android.application")
}

android {
    namespace = "app.blank.surface"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.blank.surface"
        minSdk = 23
        targetSdk = 28
        versionCode = 1
        versionName = "0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt")
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
