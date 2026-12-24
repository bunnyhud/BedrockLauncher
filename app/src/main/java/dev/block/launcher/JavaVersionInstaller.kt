package dev.block.launcher

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Stages the platform-independent parts of an official Mojang Java version.
 * Native classifiers are intentionally not downloaded until an Android-compatible
 * LWJGL/graphics backend is selected.
 */
internal object JavaVersionInstaller {
    data class Result(
        val clientBytes: Long,
        val libraryCount: Int,
        val assetCount: Int,
        val totalBytes: Long
    )

    fun install(versionId: String, metadataText: String, versionsRoot: File): Result {
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Invalid version id" }
        val metadata = JSONObject(metadataText)
        val metadataId = metadata.optString("id")
        require(metadataId.isBlank() || metadataId == versionId) { "Version metadata ID does not match selection" }
        val versionDir = File(versionsRoot, versionId).apply { mkdirs() }
        File(versionDir, "install.complete").delete()
        File(versionDir, "version.json").writeText(metadataText)

        val downloads = metadata.optJSONObject("downloads")
            ?: error("Version metadata has no downloads section")
        val client = downloads.optJSONObject("client")
            ?: error("Client JAR is unavailable for this version")
        val clientFile = File(versionDir, "client.jar")
        val clientBytes = fetchVerified(client, clientFile, 350L * 1024 * 1024)

        val librariesDir = File(versionDir, "libraries").apply { mkdirs() }
        var libraryCount = 0
        var totalBytes = clientBytes
        val libraries = metadata.optJSONArray("libraries")
        if (libraries != null) {
            for (i in 0 until libraries.length()) {
                val library = libraries.optJSONObject(i) ?: continue
                if (!shouldInstallUniversalArtifact(library)) continue
                val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                val relative = safePath(artifact.optString("path")) ?: continue
                val target = File(librariesDir, relative).canonicalFile
                require(target.path.startsWith(librariesDir.canonicalPath + File.separator)) {
                    "Unsafe library path in Mojang metadata"
                }
                val bytes = fetchVerified(artifact, target, 350L * 1024 * 1024)
                totalBytes += bytes
                libraryCount++
            }
        }

        var assetCount = 0
        val assetIndex = metadata.optJSONObject("assetIndex")
        if (assetIndex != null) {
            val indexFile = File(versionDir, "assets/indexes/" +
                safeFileName(metadata.optString("assets", "unknown")) + ".json")
            fetchVerified(assetIndex, indexFile, 32L * 1024 * 1024)
            val index = JSONObject(indexFile.readText())
            val objects = index.optJSONObject("objects") ?: JSONObject()
            val iterator = objects.keys()
            val objectRoot = File(versionDir, "assets/objects").apply { mkdirs() }
            while (iterator.hasNext()) {
                val logicalName = iterator.next()
                val item = objects.optJSONObject(logicalName) ?: continue
                val hash = item.optString("hash").lowercase()
                if (!hash.matches(Regex("[a-f0-9]{40}"))) continue
                val relative = hash.substring(0, 2) + "/" + hash
                val target = File(objectRoot, relative).canonicalFile
                require(target.path.startsWith(objectRoot.canonicalPath + File.separator)) {
                    "Unsafe asset path"
                }
                if (!target.isFile || !matchesSha1(target, hash)) {
                    val url = "https://resources.download.minecraft.net/" + relative
                    val size = item.optLong("size", -1L)
                    val bytes = fetchUrlVerified(url, target, hash, size, 64L * 1024 * 1024)
                    totalBytes += bytes
                }
                assetCount++
                require(assetCount <= 150000) { "Asset index contains too many objects" }
                require(totalBytes <= 12L * 1024 * 1024 * 1024) { "Install exceeds 12 GiB safety limit" }
            }
        }

        File(versionDir, "install.complete").writeText(
            "version=$versionId\nclientSha1=${client.optString("sha1")}\ncompletedAt=${System.currentTimeMillis()}\n"
        )
        return Result(clientBytes, libraryCount, assetCount, totalBytes)
    }

    /**
     * Android cannot use Mojang's desktop OS classifiers. Keep libraries with no
     * platform rules, and apply only rules that are genuinely platform-neutral.
     * OS/architecture/feature-specific entries are left for a future Android runtime resolver.
     */
    private fun shouldInstallUniversalArtifact(library: JSONObject): Boolean {
        val rules = library.optJSONArray("rules") ?: return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            if (rule.has("os") || rule.has("features")) continue
            allowed = rule.optString("action") == "allow"
        }
        return allowed
    }

    private fun fetchVerified(item: JSONObject, target: File, maxBytes: Long): Long {
        val url = item.optString("url")
        val sha1 = item.optString("sha1").lowercase().takeIf { it.matches(Regex("[a-f0-9]{40}")) }
        val size = item.optLong("size", -1L)
        return fetchUrlVerified(url, target, sha1, size, maxBytes)
    }

    private fun fetchUrlVerified(
        address: String,
        target: File,
        expectedSha1: String?,
        expectedSize: Long,
        maxBytes: Long
    ): Long {
        require(isTrustedUrl(address)) { "Untrusted download host" }
        if (target.isFile && (expectedSha1 == null || matchesSha1(target, expectedSha1)) &&
            (expectedSize < 0L || target.length() == expectedSize)) return target.length()

        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".part")
        temp.delete()
        val connection = openTrustedConnection(address)
        try {
            require(connection.responseCode in 200..299) {
                "Download failed: HTTP " + connection.responseCode
            }
            val digest = MessageDigest.getInstance("SHA-1")
            var count = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        count += n
                        require(count <= maxBytes) { "Downloaded file exceeds safety limit" }
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                }
            }
            require(expectedSize < 0L || count == expectedSize) { "Downloaded size does not match manifest" }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            require(expectedSha1 == null || actual.equals(expectedSha1, true)) { "SHA-1 verification failed" }
            if (target.exists()) target.delete()
            require(temp.renameTo(target)) { "Could not move verified file into place" }
            return count
        } catch (e: Exception) {
            temp.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun matchesSha1(file: File, expected: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, true)
    }

    /**
     * Follow redirects manually and re-check every destination against the Mojang/
     * Maven host allowlist. This prevents a trusted download URL redirecting elsewhere.
     */
    private fun openTrustedConnection(address: String): HttpURLConnection {
        var current = URL(address)
        repeat(6) { hop ->
            require(isTrustedUrl(current.toString())) { "Untrusted download redirect host" }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 60000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NEXORA-Launcher/1.0 (Android)")
            }
            val code = connection.responseCode
            if (code in 200..299) return connection
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank() && hop < 5) { "Too many or invalid download redirects" }
                current = URL(current, location)
            } else {
                connection.disconnect()
                error("Download failed: HTTP $code")
            }
        }
        error("Too many download redirects")
    }

    private fun isTrustedUrl(value: String): Boolean {
        val uri = try { java.net.URI(value) } catch (_: Exception) { return false }
        if (uri.scheme != "https" || uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "piston-meta.mojang.com" ||
            host == "piston-data.mojang.com" ||
            host == "launcher.mojang.com" ||
            host == "libraries.minecraft.net" ||
            host == "repo.maven.apache.org" ||
            host == "repo1.maven.org" ||
            host == "resources.download.minecraft.net"
    }

    private fun safePath(value: String): String? {
        val path = value.replace('\\', '/')
        if (path.isBlank() || path.startsWith('/') ||
            path.split('/').any { it.isBlank() || it == "." || it == ".." }) return null
        return path
    }

    private fun safeFileName(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "unknown" }
}
