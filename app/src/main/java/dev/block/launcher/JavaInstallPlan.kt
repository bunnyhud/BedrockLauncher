package dev.block.launcher

import org.json.JSONObject

/**
 * Builds a verified download plan from Mojang version metadata.
 * Android native classifiers are recorded but never selected automatically:
 * the Android runtime/graphics backend must choose compatible ARM64 binaries.
 */
internal object JavaInstallPlan {
    data class Artifact(
        val id: String,
        val url: String,
        val sha1: String?,
        val size: Long?,
        val kind: Kind
    )

    enum class Kind { CLIENT, LIBRARY, ASSET_INDEX, NATIVE }

    data class Plan(
        val versionId: String,
        val mainClass: String?,
        val assetsId: String?,
        val assetIndex: Artifact?,
        val artifacts: List<Artifact>
    ) {
        val totalKnownBytes: Long
            get() = artifacts.mapNotNull { it.size }.sum()
    }

    fun fromVersionJson(versionId: String, json: JSONObject): Plan {
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Invalid version id" }
        val downloads = json.optJSONObject("downloads")
            ?: throw IllegalArgumentException("Version metadata has no downloads section")
        val client = downloads.optJSONObject("client")
            ?: throw IllegalArgumentException("Client JAR is unavailable for this version")

        val artifacts = LinkedHashMap<String, Artifact>()
        artifacts["client"] = artifact("client", client, Kind.CLIENT)

        val libraries = json.optJSONArray("libraries")
        if (libraries != null) {
            for (i in 0 until libraries.length()) {
                val library = libraries.optJSONObject(i) ?: continue
                val name = library.optString("name", "library-" + i)
                val libraryDownloads = library.optJSONObject("downloads") ?: continue
                libraryDownloads.optJSONObject("artifact")?.let { item ->
                    val path = safeRelativePath(item.optString("path", name.replace(':', '-')))
                        ?: return@let
                    artifacts["library:" + path] = artifact(path, item, Kind.LIBRARY)
                }

                val classifiers = libraryDownloads.optJSONObject("classifiers")
                if (classifiers != null) {
                    val keys = classifiers.keys()
                    while (keys.hasNext()) {
                        val classifier = keys.next()
                        if (classifier.startsWith("natives-")) {
                            val item = classifiers.optJSONObject(classifier) ?: continue
                            val path = safeRelativePath(item.optString("path", name + "/" + classifier))
                                ?: continue
                            artifacts["native:" + path] = artifact(path, item, Kind.NATIVE)
                        }
                    }
                }
            }
        }

        val assetIndex = json.optJSONObject("assetIndex")?.let {
            artifact("asset-index-" + json.optString("assets", "unknown") + ".json", it, Kind.ASSET_INDEX)
        }
        return Plan(
            versionId = versionId,
            mainClass = json.optString("mainClass").takeIf { it.isNotBlank() },
            assetsId = json.optString("assets").takeIf { it.isNotBlank() },
            assetIndex = assetIndex,
            artifacts = artifacts.values.toList()
        )
    }

    private fun artifact(id: String, json: JSONObject, kind: Kind): Artifact {
        val url = json.optString("url")
        require(isOfficialDownloadUrl(url)) { "Untrusted Mojang artifact URL" }
        val sha1 = json.optString("sha1").takeIf { it.matches(Regex("[a-fA-F0-9]{40}")) }
        val size = json.optLong("size", -1L).takeIf { it >= 0L }
        return Artifact(id, url, sha1, size, kind)
    }

    private fun isOfficialDownloadUrl(value: String): Boolean {
        val uri = try { java.net.URI(value) } catch (_: Exception) { return false }
        if (uri.scheme != "https" || uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "piston-meta.mojang.com" ||
            host == "piston-data.mojang.com" ||
            host == "launcher.mojang.com" ||
            host == "resources.download.minecraft.net" ||
            host == "libraries.minecraft.net"
    }

    private fun safeRelativePath(value: String): String? {
        val normalized = value.replace('\\', '/')
        if (normalized.isBlank() || normalized.startsWith('/') ||
            normalized.split('/').any { it == ".." || it.isBlank() }) return null
        return normalized
    }
}
