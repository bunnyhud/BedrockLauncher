plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "dev.block.launcher"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.block.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.9.4"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "xz" }
}

dependencies {
    implementation(project(":MobileGlues"))
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}