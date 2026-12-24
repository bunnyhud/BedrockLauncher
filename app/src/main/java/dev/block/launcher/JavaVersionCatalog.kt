package dev.block.launcher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Reads Mojang's public version manifest. This catalog does not download game files yet. */
object JavaVersionCatalog {
    data class Version(val id: String, val type: String, val url: String, val releaseTime: String)

    private const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

    fun latest(): List<Version> {
        val root = JSONObject(readHttps(MANIFEST_URL))
        val latest = root.getJSONObject("latest")
        val versions = root.getJSONArray("versions")
        val result = mutableListOf<Version>()
        for (i in 0 until versions.length()) {
            val item = versions.getJSONObject(i)
            val type = item.optString("type")
            if (type != "release" && type != "snapshot") continue
            result += Version(
                item.getString("id"),
                type,
                item.getString("url"),
                item.optString("releaseTime")
            )
            if (result.size >= 80) break
        }
        val releaseId = latest.optString("release")
        val snapshotId = latest.optString("snapshot")
        return result.sortedWith(compareBy<Version> { when (it.id) {
            releaseId -> 0
            snapshotId -> 1
            else -> 2
        } }.thenByDescending { it.releaseTime })
    }

    fun metadata(version: Version): JSONObject {
        val parsed = URL(version.url)
        require(parsed.protocol == "https" && parsed.host == "piston-meta.mojang.com") {
            "Недоверенный адрес метаданных версии"
        }
        return JSONObject(readHttps(version.url))
    }

    private fun readHttps(address: String): String {
        val parsed = URL(address)
        require(parsed.protocol == "https" && parsed.host == "piston-meta.mojang.com") {
            "Разрешены только официальные метаданные Mojang"
        }
        val connection = (parsed.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 20000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "NEXORA-Launcher/0.9.0")
        }
        try {
            require(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "Сервер вернул HTTP ${connection.responseCode}"
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
