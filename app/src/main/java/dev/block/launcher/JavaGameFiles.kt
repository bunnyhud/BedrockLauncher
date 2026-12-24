package dev.block.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** Verified storage for Mojang version files. Downloaded files are not a launch-ready installation. */
object JavaGameFiles {
    private const val MAX_FILE_BYTES = 1024L * 1024L * 1024L
    private const val MAX_LIBRARY_COUNT = 20_000
    private const val MAX_ASSET_COUNT = 250_000
    private const val MAX_ASSET_BYTES = 4L * 1024L * 1024L * 1024L
    private val libraryHosts = setOf(
        "libraries.minecraft.net", "repo.maven.apache.org", "repo1.maven.org",
        "maven.minecraftforge.net", "maven.fabricmc.net", "maven.neoforged.net",
        "maven.quiltmc.org"
    )

    data class DownloadSummary(val downloaded: Int, val skipped: Int, val bytes: Long)

    fun downloadClient(context: Context, versionId: String, metadata: JSONObject): File {
        validateVersionId(versionId)
        val client = metadata.optJSONObject("downloads")?.optJSONObject("client") ?: error("В метаданных нет client JAR")
        return downloadVerified(client.optString("url"), client.optLong("size", -1L), client.optString("sha1"),
            File(versionRoot(context, versionId), "client.jar"), setOf("launcher.mojang.com", "piston-data.mojang.com"))
    }

    /** Downloads applicable Maven artifacts. Native classifiers are deferred until Android backend integration. */
    fun downloadLibraries(context: Context, versionId: String, metadata: JSONObject): DownloadSummary {
        validateVersionId(versionId)
        val libraries = metadata.optJSONArray("libraries") ?: error("В метаданных нет списка libraries")
        require(libraries.length() <= MAX_LIBRARY_COUNT) { "Слишком много библиотек" }
        val root = File(versionRoot(context, versionId), "libraries").apply { check(mkdirs()) }
        var downloaded = 0
        var skipped = 0
        var bytes = 0L
        val seen = hashSetOf<String>()
        for (i in 0 until libraries.length()) {
            val library = libraries.getJSONObject(i)
            if (!isAllowedByRules(library.optJSONArray("rules"))) { skipped++; continue }
            val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact")
            if (artifact == null) { skipped++; continue }
            val relative = artifact.optString("path")
            require(isSafeRelativePath(relative)) { "Небезопасный путь библиотеки: $relative" }
            if (!seen.add(relative)) { skipped++; continue }
            val address = artifact.optString("url")
            val host = URL(address).host.lowercase(Locale.ROOT)
            require(host in libraryHosts) { "Недоверенный сервер библиотеки: $host" }
            val expectedSha1 = artifact.optString("sha1").lowercase(Locale.ROOT)
            val expectedSize = artifact.optLong("size", -1L)
            val destination = File(root, relative)
            if (isVerifiedExisting(destination, expectedSize, expectedSha1)) { skipped++; continue }
            downloadVerified(address, expectedSize, expectedSha1, destination, libraryHosts)
            downloaded++
            bytes += expectedSize
        }
        return DownloadSummary(downloaded, skipped, bytes)
    }

    fun downloadAssetIndex(context: Context, versionId: String, metadata: JSONObject): File {
        validateVersionId(versionId)
        val index = metadata.optJSONObject("assetIndex") ?: error("В метаданных нет assetIndex")
        val indexId = index.optString("id")
        require(indexId.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Недопустимый ID asset index" }
        return downloadVerified(index.optString("url"), index.optLong("size", -1L), index.optString("sha1"),
            File(File(versionRoot(context, versionId), "assets/indexes"), "$indexId.json"),
            setOf("piston-meta.mojang.com", "launchermeta.mojang.com"))
    }

    fun isAssetIndexVerified(context: Context, versionId: String, metadata: JSONObject): Boolean {
        if (!versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) return false
        val index = metadata.optJSONObject("assetIndex") ?: return false
        val indexId = index.optString("id")
        if (!indexId.matches(Regex("[A-Za-z0-9._-]{1,100}"))) return false
        val file = File(File(versionRoot(context, versionId), "assets/indexes"), "$indexId.json")
        return isVerifiedExisting(file, index.optLong("size", -1L), index.optString("sha1"))
    }

    fun downloadAssets(context: Context, versionId: String, metadata: JSONObject): DownloadSummary {
        validateVersionId(versionId)
        val index = metadata.optJSONObject("assetIndex") ?: error("В метаданных нет assetIndex")
        val indexId = index.optString("id")
        require(indexId.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Недопустимый ID asset index" }
        val indexFile = File(File(versionRoot(context, versionId), "assets/indexes"), "$indexId.json")
        require(indexFile.isFile) { "Сначала скачай asset index" }
        val objects = JSONObject(indexFile.readText()).optJSONObject("objects") ?: error("В asset index нет objects")
        require(objects.length() <= MAX_ASSET_COUNT) { "Слишком много игровых assets" }
        val assetsRoot = File(versionRoot(context, versionId), "assets/objects").apply { check(mkdirs()) }
        var downloaded = 0
        var skipped = 0
        var bytes = 0L
        var totalExpected = 0L
        val entries = objects.keys()
        while (entries.hasNext()) {
            val item = objects.getJSONObject(entries.next())
            val hash = item.optString("hash").lowercase(Locale.ROOT)
            val size = item.optLong("size", -1L)
            require(hash.matches(Regex("[a-f0-9]{40}")) && size >= 0L) { "Некорректная запись asset" }
            totalExpected += size
            require(totalExpected <= MAX_ASSET_BYTES) { "Объём assets превышает 4 ГБ" }
            val prefix = hash.take(2)
            val destination = File(assetsRoot, "$prefix/$hash")
            if (isVerifiedExisting(destination, size, hash)) { skipped++; continue }
            downloadVerified("https://resources.download.minecraft.net/$prefix/$hash", size, hash,
                destination, setOf("resources.download.minecraft.net"))
            downloaded++
            bytes += size
        }
        return DownloadSummary(downloaded, skipped, bytes)
    }

    fun installedClient(context: Context, versionId: String): File? {
        if (!versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) return null
        return File(versionRoot(context, versionId), "client.jar").takeIf { it.isFile && it.length() > 0L }
    }

    private fun versionRoot(context: Context, versionId: String) = File(context.filesDir, "java_versions/$versionId")
    private fun validateVersionId(versionId: String) {
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Недопустимый ID версии" }
    }

    private fun isAllowedByRules(rules: org.json.JSONArray?): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val os = rule.optJSONObject("os")
            val osMatches = os == null || os.optString("name", "linux") == "linux"
            val arch = os?.optString("arch")
            val archMatches = arch.isNullOrBlank() || archMatchesCurrentDevice(arch)
            val features = rule.optJSONObject("features")
            val featureMatches = features == null || features.length() == 0
            if (osMatches && archMatches && featureMatches) allowed = rule.optString("action") == "allow"
        }
        return allowed
    }

    private fun archMatchesCurrentDevice(arch: String): Boolean {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when (arch.lowercase(Locale.ROOT)) {
            "x86_64" -> abi == "x86_64"
            "x86" -> abi == "x86"
            "aarch64", "arm64" -> abi.contains("arm64")
            "arm" -> abi.startsWith("armeabi")
            else -> false
        }
    }

    private fun isSafeRelativePath(path: String): Boolean =
        path.isNotBlank() && !path.startsWith("/") && !path.contains('\\') &&
            path.split('/').none { it.isBlank() || it == "." || it == ".." }

    private fun isVerifiedExisting(file: File, size: Long, expectedSha1: String): Boolean {
        if (!file.isFile || size < 0L || file.length() != size || !expectedSha1.matches(Regex("[a-fA-F0-9]{40}"))) return false
        return sha1(file) == expectedSha1.lowercase(Locale.ROOT)
    }

    private fun downloadVerified(address: String, expectedSize: Long, expectedSha1: String, destination: File, allowedHosts: Set<String>): File {
        require(expectedSize in 0..MAX_FILE_BYTES) { "Некорректный размер файла" }
        val normalizedSha = expectedSha1.lowercase(Locale.ROOT)
        require(normalizedSha.matches(Regex("[a-f0-9]{40}"))) { "В метаданных отсутствует корректный SHA-1" }
        val parsed = URL(address)
        require(parsed.protocol == "https" && parsed.host.lowercase(Locale.ROOT) in allowedHosts) { "Недоверенный адрес загрузки" }
        if (isVerifiedExisting(destination, expectedSize, normalizedSha)) return destination
        destination.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
        val temporary = File(destination.parentFile, ".${destination.name}.part")
        try {
            val connection = openVerifiedConnection(parsed, allowedHosts)
            try {
                val finalUrl = URL(connection.url.toString())
                require(finalUrl.protocol == "https" && finalUrl.host.lowercase(Locale.ROOT) in allowedHosts) {
                    "Перенаправление на недоверенный сервер"
                }
                val declaredLength = connection.contentLengthLong
                require(declaredLength < 0L || declaredLength == expectedSize) { "Размер файла не совпадает с манифестом" }
                val digest = MessageDigest.getInstance("SHA-1")
                var total = 0L
                connection.inputStream.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= expectedSize && total <= MAX_FILE_BYTES) { "Файл больше ожидаемого размера" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                require(total == expectedSize) { "Размер скачанного файла не совпадает" }
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                require(actual == normalizedSha) { "SHA-1 не совпадает: файл повреждён или подменён" }
            } finally { connection.disconnect() }
            if (destination.exists()) check(destination.delete()) { "Не удалось заменить старый файл" }
            check(temporary.renameTo(destination)) { "Не удалось сохранить файл" }
            return destination
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

    private fun openVerifiedConnection(address: URL, allowedHosts: Set<String>): HttpURLConnection {
        var current = address
        repeat(6) {
            require(current.protocol == "https" && current.host.lowercase(Locale.ROOT) in allowedHosts) {
                "Недоверенный адрес или перенаправление"
            }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NEXORA-Launcher/0.9.0")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) return connection
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank()) { "Сервер вернул перенаправление без адреса" }
                current = URL(current, location)
            } else {
                connection.disconnect()
                error("Сервер вернул HTTP $code")
            }
        }
        error("Слишком много перенаправлений")
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
