package dev.block.launcher

import android.view.Surface

/**
 * Minimal JNI bridge to Android's reference-counted ANativeWindow.
 * It deliberately does not pretend to provide GLFW or an OpenGL context.
 */
class AndroidNativeWindowBridge {
    companion object {
        init {
            System.loadLibrary("nexora_window")
        }
    }

    external fun nativeAcquire(surface: Surface?): Boolean
    external fun nativeRelease()
    external fun nativeWidth(): Int
    external fun nativeHeight(): Int
    external fun nativeEglSmokeTest(surface: Surface?): String
    external fun nativeProbeJli(libraryPath: String): String
    external fun nativeProbeJvm(jliPath: String, jvmPath: String): String
    external fun nativeProbeSharedLibrary(libraryPath: String): String
}
