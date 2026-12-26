package dev.block.launcher

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

internal object AndroidRuntimeInspector {
    data class Report(
        val root: File?,
        val javaExecutable: File?,
        val jliLibrary: File?,
        val jvmLibrary: File?,
        val javaMajor: Int?,
        val errors: List<String>
    ) {
        val isReady: Boolean
            get() = errors.isEmpty() && root != null &&
                javaExecutable != null && jliLibrary != null && jvmLibrary != null
    }

    fun inspect(runtimeDirectory: File): Report {
        val errors = mutableListOf<String>()
        val root = try {
            runtimeDirectory.canonicalFile
        } catch (_: Exception) {
            errors += "Runtime path cannot be resolved"
            null
        }

        val runtimeRoot = root
        if (runtimeRoot == null || !runtimeRoot.isDirectory) {
            errors += "Android Java Runtime directory is missing"
            return Report(runtimeRoot, null, null, null, null, errors.distinct())
        }

        val propertiesFile = File(runtimeRoot, "runtime.properties")
        val properties = if (propertiesFile.isFile) {
            runCatching { propertiesFile.readLines() }.getOrElse {
                errors += "runtime.properties cannot be read"
                emptyList()
            }
        } else {
            errors += "runtime.properties is missing"
            emptyList()
        }

        fun property(name: String): String? =
            properties.firstOrNull { it.startsWith("$name=") }
                ?.substringAfter("=")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        fun resolveRuntimeFile(propertyName: String, expectedName: String): File? {
            val relativePath = property(propertyName)
            val candidate = if (relativePath != null) {
                runCatching { File(runtimeRoot, relativePath).canonicalFile }.getOrNull()
            } else {
                runCatching {
                    runtimeRoot.walkTopDown().firstOrNull { it.isFile && it.name == expectedName }?.canonicalFile
                }.getOrNull()
            }

            if (candidate == null || !candidate.path.startsWith(runtimeRoot.path + File.separator) ||
                !candidate.isFile || candidate.name != expectedName) {
                errors += "Missing or unsafe $expectedName"
                return null
            }
            if (!isArm64Elf(candidate)) {
                errors += "$expectedName is not a valid Android ARM64 ELF library"
                return null
            }
            return candidate
        }

        val javaRelative = property("java")
        val javaExecutable = if (javaRelative.isNullOrBlank()) {
            errors += "Java executable path is missing"
            null
        } else {
            val candidate = runCatching { File(runtimeRoot, javaRelative).canonicalFile }.getOrNull()
            if (candidate == null || !candidate.path.startsWith(runtimeRoot.path + File.separator) ||
                !candidate.isFile || candidate.name != "java") {
                errors += "Java executable is missing or outside the Runtime directory"
                null
            } else if (!hasExecutePermission(candidate)) {
                errors += "Java executable does not have execute permission"
                null
            } else if (!isArm64Elf(candidate)) {
                errors += "Java executable is not a valid Android ARM64 ELF binary"
                null
            } else candidate
        }

        val jliLibrary = resolveRuntimeFile("libjli", "libjli.so")
        val jvmLibrary = resolveRuntimeFile("libjvm", "libjvm.so")
        val javaVersion = property("javaVersion")
        val javaMajor = javaVersion?.let(::parseJavaMajor)
        if (javaMajor == null) errors += "Java major version is missing or invalid"

        val architecture = property("architecture")?.lowercase()
        if (architecture == null) {
            errors += "Runtime architecture metadata is missing"
        } else if (architecture !in setOf("aarch64", "arm64", "arm64-v8a")) {
            errors += "Runtime metadata reports unsupported architecture: $architecture"
        }

        return Report(
            runtimeRoot,
            javaExecutable,
            jliLibrary,
            jvmLibrary,
            javaMajor,
            errors.distinct()
        )
    }

    private fun parseJavaMajor(value: String): Int? {
        val normalized = value.removeSurrounding("\"")
        val parts = normalized.split(".", "-", "_")
        return if (parts.firstOrNull() == "1") {
            parts.getOrNull(1)?.toIntOrNull()
        } else {
            parts.firstOrNull()?.toIntOrNull()
        }?.takeIf { it in 1..100 }
    }

    private fun hasExecutePermission(file: File): Boolean = runCatching {
        val permissions = Files.getPosixFilePermissions(file.toPath())
        permissions.any {
            it == PosixFilePermission.OWNER_EXECUTE ||
                it == PosixFilePermission.GROUP_EXECUTE ||
                it == PosixFilePermission.OTHERS_EXECUTE
        }
    }.getOrElse { file.canExecute() }

    private fun isArm64Elf(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { input ->
            if (input.length() < 20) return@use false
            val header = ByteArray(20)
            input.readFully(header)
            val validMagic = header[0] == 0x7f.toByte() &&
                header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            val is64Bit = header[4] == 2.toByte()
            val isLittleEndian = header[5] == 1.toByte()
            val machine = (header[18].toInt() and 0xff) or
                ((header[19].toInt() and 0xff) shl 8)
            validMagic && is64Bit && isLittleEndian && machine == 183
        }
    }.getOrDefault(false)
}
