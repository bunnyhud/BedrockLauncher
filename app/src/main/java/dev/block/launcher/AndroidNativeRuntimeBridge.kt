package dev.block.launcher

import java.io.File

/**
 * Minimal process-wide bridge for FCL-style environment preparation.
 * Call only from the dedicated game-launch worker thread.
 */
internal class AndroidNativeRuntimeBridge {
    companion object {
        init {
            System.loadLibrary("nexora_window")
        }
    }

    private external fun nativeSetEnvironment(name: String, value: String): String
    private external fun nativeSetWorkingDirectory(path: String): String
    private external fun nativeLoadLibrary(path: String): String

    fun setEnvironment(name: String, value: String): String {
        require(NativeRuntimeRequest.isValidEnvironmentName(name)) {
            "Invalid environment variable name"
        }
        require(NativeRuntimeRequest.isValidEnvironmentValue(value)) {
            "Invalid environment variable value"
        }
        return nativeSetEnvironment(name, value)
    }

    fun setWorkingDirectory(directory: File): String {
        val canonical = directory.canonicalFile
        require(canonical.isDirectory) { "Working directory does not exist" }
        return nativeSetWorkingDirectory(canonical.absolutePath)
    }

    fun loadLibrary(library: File): String {
        val canonical = library.canonicalFile
        require(canonical.isFile && canonical.extension == "so") {
            "Native library must be an existing .so file"
        }
        return nativeLoadLibrary(canonical.absolutePath)
    }
}

internal object NativeRuntimeRequest {
    fun isValidEnvironmentName(name: String): Boolean =
        name.matches(Regex("[A-Z_][A-Z0-9_]{0,127}"))

    fun isValidEnvironmentValue(value: String): Boolean =
        value.length <= 32768 && '\u0000' !in value
}
