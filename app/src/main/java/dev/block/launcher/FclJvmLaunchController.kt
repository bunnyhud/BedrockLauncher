package dev.block.launcher

import android.content.Context
import java.io.File

/**
 * Narrow adapter for the real FCL VMLauncher JNI entry point.
 *
 * Call launch() from a dedicated worker thread. This adapter does not build
 * Minecraft arguments or install FCL native dependencies; those must already
 * be present in the APK's nativeLibraryDir.
 */
internal class FclJvmLaunchController(context: Context) {
    private val nativeDirectory = File(context.applicationInfo.nativeLibraryDir).canonicalFile

    sealed class Result {
        data class Exited(val code: Int) : Result()
        data class NotReady(val reason: String) : Result()
    }

    fun launch(arguments: Array<String>): Result {
        if (arguments.isEmpty()) {
            return Result.NotReady("Список аргументов JVM пуст")
        }
        if (arguments.any { it.indexOf('\u0000') >= 0 }) {
            return Result.NotReady("Аргументы JVM содержат недопустимый нулевой символ")
        }

        val requiredLibraries = listOf(
            "libfcl.so",
            "libpojavexec_awt.so",
            "libpojavexec.so"
        )
        val missing = requiredLibraries.filterNot { File(nativeDirectory, it).isFile }
        if (missing.isNotEmpty()) {
            return Result.NotReady(
                "FCL native runtime не установлен: ${missing.joinToString()}"
            )
        }

        return try {
            loadNativeLibraries()
            Result.Exited(com.oracle.dalvik.VMLauncher.launchJVM(arguments))
        } catch (error: UnsatisfiedLinkError) {
            Result.NotReady(
                "Не удалось загрузить FCL JNI: ${error.message.orEmpty()}"
            )
        } catch (error: SecurityException) {
            Result.NotReady(
                "Android запретил загрузку FCL JNI: ${error.message.orEmpty()}"
            )
        }
    }

    private fun loadNativeLibraries() {
        synchronized(loadLock) {
            if (loaded) return
            System.load(File(nativeDirectory, "libfcl.so").absolutePath)
            System.load(File(nativeDirectory, "libpojavexec_awt.so").absolutePath)
            System.load(File(nativeDirectory, "libpojavexec.so").absolutePath)
            loaded = true
        }
    }

    private companion object {
        val loadLock = Any()
        @Volatile var loaded = false
    }
}
