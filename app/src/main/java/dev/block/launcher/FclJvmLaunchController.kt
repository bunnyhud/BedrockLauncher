package dev.block.launcher

import android.content.Context
import java.io.File

/**
 * Narrow adapter for the real FCL VMLauncher JNI entry point.
 * Call launch() from a dedicated worker thread.
 */
internal class FclJvmLaunchController(context: Context) {
    private val nativeDirectory = File(context.applicationInfo.nativeLibraryDir).canonicalFile

    sealed class Result {
        data class Exited(val code: Int) : Result()
        data class NotReady(val reason: String) : Result()
    }

    fun launch(arguments: Array<String>): Result {
        validateArguments(arguments)?.let { return Result.NotReady(it) }

        val missing = requiredLibraryNames.filterNot { File(nativeDirectory, it).isFile }
        if (missing.isNotEmpty()) {
            return Result.NotReady("FCL native runtime не установлен: ${missing.joinToString()}")
        }

        return try {
            loadNativeLibraries()
            val launcherClass = Class.forName("com.oracle.dalvik.VMLauncher")
            val launchMethod = launcherClass.getMethod("launchJVM", Array<String>::class.java)
            val exitCode = launchMethod.invoke(null, arrayOf<Any>(arguments)) as? Number
                ?: return Result.NotReady("FCL JVM entry point returned no exit code")
            Result.Exited(exitCode.toInt())
        } catch (error: UnsatisfiedLinkError) {
            Result.NotReady("Не удалось загрузить FCL JNI: ${error.message.orEmpty()}")
        } catch (error: ReflectiveOperationException) {
            Result.NotReady("FCL JVM entry point is unavailable: ${error.message.orEmpty()}")
        } catch (error: LinkageError) {
            Result.NotReady("FCL runtime has an incompatible native dependency: ${error.message.orEmpty()}")
        } catch (error: SecurityException) {
            Result.NotReady("Android запретил загрузку FCL JNI: ${error.message.orEmpty()}")
        }
    }

    private fun loadNativeLibraries() {
        synchronized(loadLock) {
            for (name in requiredLibraryNames) {
                if (name in loadedLibraries) continue
                System.load(File(nativeDirectory, name).absolutePath)
                loadedLibraries += name
            }
        }
    }

    companion object {
        val requiredLibraryNames = listOf(
            "libfcl.so",
            "libpojavexec_awt.so",
            "libpojavexec.so"
        )
        val loadLock = Any()
        val loadedLibraries = mutableSetOf<String>()

        internal fun validateArguments(arguments: Array<String>): String? {
            if (arguments.isEmpty()) return "Список аргументов JVM пуст"
            if (arguments.any { it.indexOf('\u0000') >= 0 }) {
                return "Аргументы JVM содержат недопустимый нулевой символ"
            }
            return null
        }
    }
}
