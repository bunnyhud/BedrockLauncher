package dev.block.launcher

import android.content.Context
import android.net.Uri
import android.os.Build
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.util.Locale

/** Imports Android OpenJDK archives. Runtime storage only; JVM game backend is still required. */
object JavaRuntimeManager {
    data class RuntimeInfo(val directory: File, val version: String, val architecture: String)
    private const val MAX_UNPACKED_BYTES = 1024L * 1024L * 1024L
    private const val MAX_ARCHIVE_ENTRIES = 100_000

    fun list(context: Context): List<RuntimeInfo> {
        val root = File(context.filesDir, "java_runtimes").apply { mkdirs() }
        return root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.mapNotNull { dir ->
            val runtime = findRuntimeRoot(dir) ?: return@mapNotNull null
            val data = parseRelease(File(runtime, "release"))
            RuntimeInfo(dir, data.first, data.second)
        }?.sortedBy { it.version } ?: emptyList()
    }

    fun remove(context: Context, directoryName: String) {
        require(directoryName.matches(Regex("jre-[A-Za-z0-9._-]+"))) { "Недопустимое имя runtime" }
        val root = File(context.filesDir, "java_runtimes").canonicalFile
        val target = File(root, directoryName).canonicalFile
        require(target.parentFile == root && target.isDirectory && !Files.isSymbolicLink(target.toPath())) {
            "Runtime не найден"
        }
        check(target.deleteRecursively()) { "Не удалось удалить runtime" }
    }

    fun importTarXz(context: Context, uri: Uri, displayName: String): RuntimeInfo {
        require(displayName.lowercase(Locale.ROOT).endsWith(".tar.xz")) { "Выбери Android JRE в формате .tar.xz" }
        val parent = File(context.filesDir, "java_runtimes").apply { mkdirs() }
        val staging = File(parent, ".import-${System.currentTimeMillis()}").apply {
            check(mkdirs()) { "Не удалось создать временную папку" }
        }
        try {
            val source = context.contentResolver.openInputStream(uri) ?: error("Не удалось открыть архив")
            source.use { raw ->
                XZCompressorInputStream(raw).use { xz ->
                    TarArchiveInputStream(xz).use { tar ->
                        var unpacked = 0L
                        var entryCount = 0
                        while (true) {
                            val entry = tar.nextTarEntry ?: break
                            entryCount++
                            require(entryCount <= MAX_ARCHIVE_ENTRIES) { "В архиве слишком много файлов" }
                            var relative = entry.name.replace('\\', '/')
                            while (relative.startsWith("./")) relative = relative.removePrefix("./")
                            if (relative.isBlank() || relative == ".") {
                                require(entry.isDirectory) { "В архиве обнаружен пустой путь" }
                                continue
                            }
                            require(!relative.startsWith("/") && !relative.split('/').any { it == ".." }) {
                                "В архиве обнаружен небезопасный путь"
                            }
                            val out = File(staging, relative).canonicalFile
                            require(out.path.startsWith(staging.canonicalPath + File.separator)) {
                                "Путь архива выходит за пределы папки runtime"
                            }
                            when {
                                entry.isDirectory -> {
                                    require(out.mkdirs() || out.isDirectory) { "Не удалось создать папку" }
                                    if (entry.mode and 73 != 0) out.setExecutable(true, false)
                                }
                                entry.isSymbolicLink -> {
                                    val link = Paths.get(entry.linkName)
                                    require(!link.isAbsolute) {
                                        "Недопустимая символическая ссылка"
                                    }
                                    out.parentFile?.mkdirs()
                                    val resolved = out.parentFile.toPath().resolve(link).normalize()
                                    require(resolved.startsWith(staging.toPath().normalize())) { "Ссылка выходит за пределы runtime" }
                                    Files.createSymbolicLink(out.toPath(), link)
                                }
                                entry.isFile -> {
                                    out.parentFile?.mkdirs()
                                    out.outputStream().use { output ->
                                        val buffer = ByteArray(65536)
                                        while (true) {
                                            val count = tar.read(buffer)
                                            if (count < 0) break
                                            unpacked += count
                                            require(unpacked <= MAX_UNPACKED_BYTES) { "Runtime превышает 1 ГБ" }
                                            output.write(buffer, 0, count)
                                        }
                                    }
                                    if (entry.mode and 73 != 0) out.setExecutable(true, false)
                                }
                                else -> error("Неподдерживаемый тип записи в JRE архиве")
                            }
                        }
                    }
                }
            }
            val runtimeRoot = findRuntimeRoot(staging) ?: error("Не найдены release и bin/java")
            val (version, arch) = parseRelease(File(runtimeRoot, "release"))
            require(archMatchesDevice(arch)) {
                "Архитектура runtime ($arch) не подходит устройству (${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"})"
            }
            File(runtimeRoot, "bin/java").setExecutable(true, false)
            val destination = File(parent, "jre-${version.replace(Regex("[^A-Za-z0-9._-]"), "_")}-${arch.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
            val backup = File(parent, ".backup-${System.currentTimeMillis()}")
            val hadPrevious = destination.exists()
            if (hadPrevious) {
                check(destination.renameTo(backup)) { "Не удалось сохранить предыдущий runtime" }
            }
            val installed = runtimeRoot.renameTo(destination)
            if (!installed) {
                if (hadPrevious) backup.renameTo(destination)
                error("Не удалось установить runtime")
            }
            if (runtimeRoot != staging) staging.deleteRecursively()
            if (hadPrevious) backup.deleteRecursively()
            return RuntimeInfo(destination, version, arch)
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun findRuntimeRoot(base: File): File? {
        if (File(base, "release").isFile && File(base, "bin/java").exists()) return base
        val children = base.listFiles()?.filter { it.isDirectory && !Files.isSymbolicLink(it.toPath()) } ?: return null
        for (child in children) {
            if (File(child, "release").isFile && File(child, "bin/java").exists()) return child
            child.listFiles()?.firstOrNull {
                it.isDirectory && File(it, "release").isFile && File(it, "bin/java").exists()
            }?.let { return it }
        }
        return null
    }

    private fun parseRelease(file: File): Pair<String, String> {
        val lines = file.readLines()
        val version = lines.firstOrNull { it.startsWith("JAVA_VERSION=") }?.substringAfter('=')?.trim('"') ?: "unknown"
        val arch = lines.firstOrNull { it.startsWith("OS_ARCH=") }?.substringAfter('=')?.trim('"') ?: "unknown"
        require(version != "unknown" && arch != "unknown") { "В release-файле не найдена версия или архитектура" }
        return version to arch
    }

    private fun archMatchesDevice(runtimeArch: String): Boolean {
        val normalized = runtimeArch.lowercase(Locale.ROOT)
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: return false
        return when {
            abi.contains("arm64") -> normalized in setOf("aarch64", "arm64")
            abi.contains("armeabi") -> normalized in setOf("arm", "arm32", "aarch32")
            abi.contains("x86_64") -> normalized in setOf("x86_64", "amd64")
            abi == "x86" -> normalized in setOf("x86", "i386", "i686")
            else -> false
        }
    }
}
