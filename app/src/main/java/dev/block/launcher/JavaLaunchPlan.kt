package dev.block.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Resolves the argument/classpath portion of Mojang's version manifest.
 * This deliberately prepares a launch plan only; it does not claim that the
 * Android graphics/native backend or Microsoft authentication is available.
 */
internal object JavaLaunchPlan {
    data class Plan(
        val versionId: String,
        val mainClass: String,
        val classpath: List<File>,
        val jvmArguments: List<String>,
        val gameArguments: List<String>,
        val assetIndex: String,
        val assetsDirectory: File,
        val nativesDirectory: File,
        val workingDirectory: File
    )

    fun create(versionDir: File, workingDirectory: File, runtimeDirectory: File): Plan {
        require(File(versionDir, "install.complete").isFile) { "Minecraft version is not completely installed" }
        val manifestFile = File(versionDir, "version.json")
        require(manifestFile.isFile) { "Version manifest is missing" }
        val manifest = JSONObject(manifestFile.readText())
        val versionId = manifest.optString("id")
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Invalid version id" }

        val librariesRoot = File(versionDir, "libraries")
        val classpath = mutableListOf<File>()
        librariesRoot.walkTopDown().filter { it.isFile && it.extension.equals("jar", true) }
            .forEach { classpath.add(it) }
        val client = File(versionDir, "client.jar")
        require(client.isFile && client.length() > 0) { "Client JAR is missing" }
        classpath.add(client)
        require(classpath.size <= 5000) { "Too many classpath entries" }

        val assetIndex = manifest.optJSONObject("assetIndex")?.optString("id")
            ?: manifest.optString("assets", "legacy")
        val assetsDirectory = File(versionDir, "assets")
        val nativesDirectory = File(versionDir, "natives")
        val substitutions = mapOf(
            "${'$'}{natives_directory}" to nativesDirectory.absolutePath,
            "${'$'}{launcher_name}" to "NEXORA",
            "${'$'}{launcher_version}" to "0.9.1",
            "${'$'}{classpath}" to classpath.joinToString(File.pathSeparator) { it.absolutePath },
            "${'$'}{classpath_separator}" to File.pathSeparator,
            "${'$'}{library_directory}" to librariesRoot.absolutePath,
            "${'$'}{game_directory}" to workingDirectory.absolutePath,
            "${'$'}{assets_root}" to assetsDirectory.absolutePath,
            "${'$'}{assets_index_name}" to assetIndex,
            "${'$'}{version_name}" to versionId,
            "${'$'}{version_type}" to manifest.optString("type", "release"),
            "${'$'}{auth_player_name}" to "Player",
            "${'$'}{auth_uuid}" to "00000000-0000-0000-0000-000000000000",
            "${'$'}{auth_access_token}" to "0",
            "${'$'}{user_type}" to "legacy",
            "${'$'}{user_properties}" to "{}",
            "${'$'}{clientid}" to "",
            "${'$'}{auth_xuid}" to "",
            "${'$'}{resolution_width}" to "1280",
            "${'$'}{resolution_height}" to "720"
        )

        val arguments = manifest.optJSONObject("arguments")
        val jvm = arguments?.optJSONArray("jvm")?.let { resolveArguments(it, substitutions) }
            ?: listOf("-Djava.library.path=${'$'}{natives_directory}", "-cp", "${'$'}{classpath}")
                .map { substitute(it, substitutions) }
        val game = arguments?.optJSONArray("game")?.let { resolveArguments(it, substitutions) }
            ?: listOf("--username", "Player", "--version", versionId, "--gameDir",
                workingDirectory.absolutePath, "--assetsDir", assetsDirectory.absolutePath,
                "--assetIndex", assetIndex, "--uuid", "00000000-0000-0000-0000-000000000000",
                "--accessToken", "0", "--userType", "legacy")

        val mainClass = manifest.optString("mainClass")
        require(mainClass.matches(Regex("[A-Za-z0-9_.$]+"))) { "Invalid or missing main class" }
        return Plan(versionId, mainClass, classpath, jvm, game, assetIndex,
            assetsDirectory, nativesDirectory, workingDirectory)
    }

    private fun resolveArguments(array: JSONArray, values: Map<String, String>): List<String> {
        val output = mutableListOf<String>()
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is String -> output.add(substitute(item, values))
                is JSONObject -> {
                    if (!isAllowed(item.optJSONArray("rules"))) continue
                    when (val value = item.opt("value")) {
                        is String -> output.add(substitute(value, values))
                        is JSONArray -> for (j in 0 until value.length()) {
                            val arg = value.optString(j)
                            if (arg.isNotBlank()) output.add(substitute(arg, values))
                        }
                    }
                }
            }
        }
        return output
    }

    /** Only platform-neutral rules can be safely evaluated before Android-native rules exist. */
    private fun isAllowed(rules: JSONArray?): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            if (rule.has("os") || rule.has("features")) continue
            allowed = rule.optString("action") == "allow"
        }
        return allowed
    }

    private fun substitute(argument: String, values: Map<String, String>): String {
        var result = argument
        values.forEach { (key, value) -> result = result.replace(key, value) }
        return result
    }
}
