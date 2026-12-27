package dev.block.launcher

import java.io.File

/**
 * Prepares process-wide paths for an FCL JVM launch worker.
 * This configures the environment only; it does not start the JVM.
 */
internal class FclRuntimeEnvironment(
    private val nativeBridge: NativeBridge
) {
    interface NativeBridge {
        fun setEnvironment(name: String, value: String): String
        fun setWorkingDirectory(directory: File): String
    }

    fun prepare(
        plan: JavaLaunchPlan.Plan,
        nativeLibraryDirectory: File,
        lwjglNativeDirectory: File,
        homeDirectory: File,
        temporaryDirectory: File
    ): Result = synchronized(processStateLock) {
        prepareLocked(plan, nativeLibraryDirectory, lwjglNativeDirectory, homeDirectory, temporaryDirectory)
    }

    private fun prepareLocked(
        plan: JavaLaunchPlan.Plan,
        nativeLibraryDirectory: File,
        lwjglNativeDirectory: File,
        homeDirectory: File,
        temporaryDirectory: File
    ): Result {
        val runtimeRoot = plan.javaExecutable.canonicalFile.parentFile?.parentFile
            ?: return Result.Failure("Не удалось определить корень Java Runtime")

        val directories = listOf(
            runtimeRoot,
            plan.jliLibrary.canonicalFile.parentFile,
            plan.jvmLibrary.canonicalFile.parentFile,
            nativeLibraryDirectory.canonicalFile,
            lwjglNativeDirectory.canonicalFile,
            plan.nativesDirectory.canonicalFile
        ).distinctBy { it.path }
        if (directories.any { !it.isDirectory }) {
            return Result.Failure("Одна из директорий нативных библиотек отсутствует")
        }

        val home = homeDirectory.canonicalFile
        val temporary = temporaryDirectory.canonicalFile
        val workingDirectory = plan.workingDirectory.canonicalFile
        if (!home.isDirectory || !temporary.isDirectory) {
            return Result.Failure("HOME или TMPDIR не существует")
        }
        if (!workingDirectory.isDirectory) {
            return Result.Failure("Рабочая директория Minecraft отсутствует")
        }

        val environment = linkedMapOf(
            "JAVA_HOME" to runtimeRoot.absolutePath,
            "HOME" to home.absolutePath,
            "TMPDIR" to temporary.absolutePath,
            "PATH" to listOf(File(runtimeRoot, "bin").absolutePath, "/system/bin").joinToString(File.pathSeparator),
            "LD_LIBRARY_PATH" to directories.joinToString(File.pathSeparator) { it.absolutePath }
        )

        for ((name, value) in environment) {
            val result = runCatching { nativeBridge.setEnvironment(name, value) }
                .getOrElse { return Result.Failure("$name: ${it.message.orEmpty()}") }
            if (result != "ENV: set") return Result.Failure("$name: $result")
        }

        val changedDirectory = runCatching {
            nativeBridge.setWorkingDirectory(workingDirectory)
        }.getOrElse { return Result.Failure("CHDIR: ${it.message.orEmpty()}") }
        if (changedDirectory != workingDirectory.absolutePath) {
            return Result.Failure("CHDIR: $changedDirectory")
        }

        return Result.Ready(environment, workingDirectory)
    }

    companion object {
        private val processStateLock = Any()
    }

    sealed class Result {
        data class Ready(
            val environment: Map<String, String>,
            val workingDirectory: File
        ) : Result()

        data class Failure(val reason: String) : Result()
    }
}
