package dev.block.launcher

import java.io.File

/**
 * Checks whether the pinned FCL native bridge pieces are present and loadable.
 *
 * A successful report is only a prerequisite for wiring FCL into the game
 * lifecycle. It is not proof that LWJGL, the renderer, or Minecraft can launch.
 */
internal object FclRuntimeInspector {
    private val requiredBridgeLibraries = listOf(
        "libfcl.so",
        "libpojavexec_awt.so",
        "libpojavexec.so"
    )

    data class LibraryResult(
        val name: String,
        val path: File,
        val loaded: Boolean,
        val message: String
    )

    data class Report(
        val bridgeLibraries: List<LibraryResult>,
        val lwjglNativeDirectory: File,
        val lwjglNativeLibraries: List<File>,
        val javaRuntime: AndroidRuntimeInspector.Report?
    ) {
        val bridgeReady: Boolean
            get() = bridgeLibraries.size == FclRuntimeInspector.requiredBridgeLibraries.size &&
                bridgeLibraries.all { it.loaded }

        val lwjglNativesPresent: Boolean
            get() = lwjglNativeLibraries.isNotEmpty()

        val javaRuntimeReady: Boolean
            get() = javaRuntime?.isReady == true

        val readyForBridgeIntegration: Boolean
            get() = bridgeReady && lwjglNativesPresent && javaRuntimeReady
    }

    fun inspect(
        nativeLibraryDirectory: File,
        lwjglNativeDirectory: File,
        javaRuntimeDirectory: File,
        nativeBridge: AndroidNativeWindowBridge
    ): Report {
        val nativeRoot = nativeLibraryDirectory.canonicalFile
        val bridgeResults = requiredBridgeLibraries.map { name ->
            val library = File(nativeRoot, name).canonicalFile
            if (!library.path.startsWith(nativeRoot.path + File.separator) || !library.isFile) {
                LibraryResult(name, library, false, "Файл не найден в nativeLibraryDir")
            } else {
                val result = runCatching {
                    nativeBridge.nativeProbeSharedLibrary(library.absolutePath)
                }.getOrElse { error ->
                    "LOAD FAILED: ${error.javaClass.simpleName}: ${error.message.orEmpty()}"
                }
                LibraryResult(name, library, result.startsWith("LOAD OK:"), result)
            }
        }

        val lwjglRoot = lwjglNativeDirectory.canonicalFile
        val lwjglFiles = if (lwjglRoot.isDirectory) {
            lwjglRoot.listFiles()
                ?.filter { it.isFile && it.extension.equals("so", ignoreCase = true) }
                ?.sortedBy { it.name }
                .orEmpty()
        } else {
            emptyList()
        }

        return Report(
            bridgeLibraries = bridgeResults,
            lwjglNativeDirectory = lwjglRoot,
            lwjglNativeLibraries = lwjglFiles,
            javaRuntime = runCatching {
                AndroidRuntimeInspector.inspect(javaRuntimeDirectory)
            }.getOrNull()
        )
    }
}
