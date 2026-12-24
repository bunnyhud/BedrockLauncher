plugins {
    id("com.android.application") version "8.10.1" apply false
    id("com.android.library") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}

subprojects {
    if (name == "MobileGlues") {
        plugins.withId("com.android.library") {
            extensions.configure<com.android.build.gradle.LibraryExtension> {
                defaultConfig {
                    ndk {
                        abiFilters.clear()
                        abiFilters.add("arm64-v8a")
                    }
                }
            }
        }
    }
}
