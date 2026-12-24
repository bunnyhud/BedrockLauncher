package dev.block.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads and verifies the official client JAR. This is not a game launcher. */
object JavaGameFiles {
    private const val MAX_CLIENT_BYTES = 1024L * 1024L * 1024L

    fun downloadClient(context: Context, versionId: String, metadata: JSONObject): File {
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Недопустимый ID версии" }
        val client = metadata.optJSONObject("downloads")?.optJSONObject("client")
            ?: error("В метаданных нет client JAR")
        val address = client.optString("url")
        val expectedSize = client.optLong("size", -1L)
        val expectedSha1 = client.optString("sha1").lowercase()
        require(expectedSize in 1..MAX_CLIENT_BYTES) { "Некорректный размер client JAR" }
        require(expectedSha1.matches(Regex("[a-f0-9]{40}"))) { "В метаданных отсутствует корректный SHA-1" }
        val parsed = URL(address)
        require(parsed.protocol == "https" && parsed.host in setOf("launcher.mojang.com", "piston-data.mojang.com")) {
            "Недоверенный адрес client JAR"
        }

        val root = File(context.filesDir, "java_versions/$versionId").apply { check(mkdirs()) }
        val destination = File(root, "client.jar")
        val temporary = File(root, ".client.jar.part")
        try {
            val connection = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NEXORA-Launcher/0.9.0")
            }
            try {
                require(connection.responseCode == HttpURLConnection.HTTP_OK) {
                    "Сервер вернул HTTP ${connection.responseCode}"
                }
                val finalUrl = URL(connection.url.toString())
                require(finalUrl.protocol == "https" && finalUrl.host in setOf("launcher.mojang.com", "piston-data.mojang.com")) {
                    "Сервер перенаправил на недоверенный адрес"
                }
                val declaredLength = connection.contentLengthLong
                require(declaredLength < 0 || declaredLength == expectedSize) { "Размер файла не совпадает с манифестом" }
                val digest = MessageDigest.getInstance("SHA-1")
                var total = 0L
                connection.inputStream.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= expectedSize && total <= MAX_CLIENT_BYTES) { "Загружаемый файл больше ожидаемого" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                require(total == expectedSize) { "Размер скачанного файла не совпадает: $total / $expectedSize" }
                val actualSha1 = digest.digest().joinToString("") { "%02x".format(it) }
                require(actualSha1 == expectedSha1) { "SHA-1 не совпадает: файл повреждён или подменён" }
            } finally {
                connection.disconnect()
            }
            if (destination.exists()) check(destination.delete()) { "Не удалось заменить старый client.jar" }
            check(temporary.renameTo(destination)) { "Не удалось сохранить client.jar" }
            return destination
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

    fun installedClient(context: Context, versionId: String): File? {
        if (!versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) return null
        return File(context.filesDir, "java_versions/$versionId/client.jar").takeIf { it.isFile && it.length() > 0L }
    }
}
