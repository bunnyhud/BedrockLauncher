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
    /**
     * Identity must come from the supported Microsoft/Xbox/Minecraft sign-in flow.
     * The launcher intentionally has no offline/cracked identity fallback.
     */
    data class LaunchIdentity(
        val playerName: String,
        val uuid: String,
        val accessToken: String,
        val userType: String = "msa",
        val userProperties: String = "{}",
        val clientId: String = "",
        val xuid: String = ""
    )

    data class Plan(
        val versionId: String,
        val javaExecutable: File,
        val jliLibrary: File,
        val jvmLibrary: File,
        val mainClass: String,
        val classpath: List<File>,
        val jvmArguments: List<String>,
        val gameArguments: List<String>,
        val assetIndex: String,
        val assetsDirectory: File,
        val nativesDirectory: File,
        val workingDirectory: File,
        val identity: LaunchIdentity?,
        val requiredJavaMajor: Int?,
        val runtimeJavaMajor: Int
    ) {
        val authenticationRequired: Boolean
            get() = identity == null

        /**
         * Produces argv only after a real authenticated identity is supplied.
         * A launch plan without Microsoft authentication is inspection-only.
         */
        fun commandLine(): List<String> {
            require(identity != null) {
                "Microsoft authentication is required before Minecraft can be launched"
            }
            return listOf(javaExecutable.absolutePath) + jvmArguments + mainClass + gameArguments
        }
    }

    fun create(
        versionDir: File,
        workingDirectory: File,
        runtimeDirectory: File,
        identity: LaunchIdentity? = null,
        features: Map<String, Boolean> = emptyMap(),
        resolutionWidth: Int = 1280,
        resolutionHeight: Int = 720
    ): Plan {
        require(resolutionWidth in 1..16384 && resolutionHeight in 1..16384) {
            "Invalid Minecraft window resolution"
        }
        require(File(versionDir, "install.complete").isFile) { "Minecraft version is not completely installed" }
        val manifestFile = File(versionDir, "version.json")
        require(manifestFile.isFile) { "Version manifest is missing" }
        val manifest = JSONObject(manifestFile.readText())
        val requiredJavaMajor = manifest.optJSONObject("javaVersion")
            ?.optInt("majorVersion", 0)
            ?.takeIf { it in 1..100 }
        val versionId = manifest.optString("id")
        require(versionId.matches(Regex("[A-Za-z0-9._-]{1,80}"))) { "Invalid version id" }

        require(runtimeDirectory.isDirectory) { "Selected Java Runtime directory is missing" }
        val runtimeRoot = runtimeDirectory.canonicalFile
        val runtimeReport = AndroidRuntimeInspector.inspect(runtimeRoot)
        require(runtimeReport.isReady) {
            "Selected Java Runtime is not ready: " + runtimeReport.errors.joinToString("; ")
        }
        val runtimeJavaMajor = requireNotNull(runtimeReport.javaMajor)
        JavaRuntimeCompatibility.requireCompatible(requiredJavaMajor, runtimeJavaMajor)
        val runtimeProperties = File(runtimeRoot, "runtime.properties")
        val javaRelative = if (runtimeProperties.isFile) {
            runtimeProperties.readLines().firstOrNull { it.startsWith("java=") }
                ?.substringAfter("=")?.trim().orEmpty()
        } else "bin/java"
        require(javaRelative.isNotBlank()) { "Java executable path is missing from runtime.properties" }
        val javaExecutable = File(runtimeRoot, javaRelative).canonicalFile
        require(javaExecutable.path.startsWith(runtimeRoot.path + File.separator) && javaExecutable.isFile) {
            "Selected Java Runtime is incomplete: configured Java executable is missing"
        }
        val jliRelative = if (runtimeProperties.isFile) {
            runtimeProperties.readLines().firstOrNull { it.startsWith("libjli=") }
                ?.substringAfter("=")?.trim().orEmpty()
        } else ""
        val jliLibrary = if (jliRelative.isNotBlank()) {
            File(runtimeRoot, jliRelative).canonicalFile
        } else {
            runtimeRoot.walkTopDown().firstOrNull { it.isFile && it.name == "libjli.so" }?.canonicalFile
                ?: error("Selected Java Runtime is missing libjli.so required by the Android JVM host")
        }
        require(jliLibrary.path.startsWith(runtimeRoot.path + File.separator) &&
            jliLibrary.isFile && jliLibrary.name == "libjli.so") {
            "Selected Java Runtime has an invalid or missing libjli.so"
        }
        val jvmRelative = if (runtimeProperties.isFile) {
            runtimeProperties.readLines().firstOrNull { it.startsWith("libjvm=") }
                ?.substringAfter("=")?.trim().orEmpty()
        } else ""
        val jvmLibrary = if (jvmRelative.isNotBlank()) {
            File(runtimeRoot, jvmRelative).canonicalFile
        } else {
            runtimeRoot.walkTopDown().firstOrNull { it.isFile && it.name == "libjvm.so" }?.canonicalFile
                ?: error("Selected Java Runtime is missing libjvm.so required to start the JVM")
        }
        require(jvmLibrary.path.startsWith(runtimeRoot.path + File.separator) &&
            jvmLibrary.isFile && jvmLibrary.name == "libjvm.so") {
            "Selected Java Runtime has an invalid or missing libjvm.so"
        }

        val librariesRoot = File(versionDir, "libraries").canonicalFile
        val classpath = mutableListOf<File>()
        val libraries = manifest.optJSONArray("libraries")
        if (libraries != null) {
            for (i in 0 until libraries.length()) {
                val library = libraries.optJSONObject(i) ?: continue
                if (!isAllowed(library.optJSONArray("rules"), features)) continue
                val relative = library.optJSONObject("downloads")
                    ?.optJSONObject("artifact")?.optString("path") ?: continue
                val normalized = relative.replace('\\', '/')
                if (normalized.isBlank() || normalized.startsWith("/") ||
                    normalized.split('/').any { it.isBlank() || it == "." || it == ".." }) continue
                val artifact = File(librariesRoot, normalized).canonicalFile
                require(artifact.path.startsWith(librariesRoot.path + File.separator)) {
                    "Unsafe library path in version manifest"
                }
                if (artifact.extension.equals("jar", true)) {
                    require(artifact.isFile) { "Required Minecraft library is missing: $normalized" }
                    classpath.add(artifact)
                }
            }
        }
        val client = File(versionDir, "client.jar").canonicalFile
        require(client.isFile && client.length() > 0) { "Client JAR is missing" }
        classpath.add(client)
        require(classpath.size <= 5000) { "Too many classpath entries" }

        val assetIndex = manifest.optJSONObject("assetIndex")?.optString("id")
            ?: manifest.optString("assets", "legacy")
        val assetsDirectory = File(versionDir, "assets")
        val nativesDirectory = File(versionDir, "natives")
        val loggingFileId = manifest.optJSONObject("logging")?.optJSONObject("client")
            ?.optJSONObject("file")?.optString("id").orEmpty()
        require(loggingFileId.isBlank() || loggingFileId.matches(Regex("[A-Za-z0-9._-]{1,160}"))) {
            "Invalid Mojang logging configuration filename"
        }
        val loggingConfig = loggingFileId.takeIf { it.isNotBlank() }
            ?.let { File(versionDir, "log_configs/$it") }
        require(loggingConfig == null || loggingConfig.isFile) {
            "Mojang logging configuration is missing; reinstall this version"
        }
        if (identity != null) {
            require(identity.playerName.matches(Regex("[A-Za-z0-9_]{1,16}"))) {
                "Invalid Minecraft player name from authenticated profile"
            }
            require(identity.uuid.matches(Regex("[0-9a-fA-F]{32}"))) {
                "Invalid Minecraft UUID from authenticated profile"
            }
            require(identity.accessToken.isNotBlank() && identity.accessToken.length <= 8192) {
                "Missing or invalid Minecraft access token"
            }
            require(identity.userType == "msa") {
                "Only the supported Microsoft account identity type is accepted"
            }
            require(identity.userProperties.length <= 65536) {
                "Minecraft user properties exceed the allowed size"
            }
            JSONObject(identity.userProperties)
        }

        val substitutions = mapOf(
            "\${natives_directory}" to nativesDirectory.absolutePath,
            "\${launcher_name}" to "NEXORA",
            "\${launcher_version}" to BuildConfig.VERSION_NAME,
            "\${classpath}" to classpath.joinToString(File.pathSeparator) { it.absolutePath },
            "\${classpath_separator}" to File.pathSeparator,
            "\${library_directory}" to librariesRoot.absolutePath,
            "\${game_directory}" to workingDirectory.absolutePath,
            "\${assets_root}" to assetsDirectory.absolutePath,
            "\${assets_index_name}" to assetIndex,
            "\${version_name}" to versionId,
            "\${version_type}" to manifest.optString("type", "release"),
            "\${path}" to (loggingConfig?.absolutePath ?: ""),
            "\${auth_player_name}" to identity?.playerName.orEmpty(),
            "\${auth_uuid}" to identity?.uuid.orEmpty(),
            "\${auth_access_token}" to identity?.accessToken.orEmpty(),
            "\${user_type}" to identity?.userType.orEmpty(),
            "\${user_properties}" to (identity?.userProperties ?: "{}"),
            "\${clientid}" to identity?.clientId.orEmpty(),
            "\${auth_xuid}" to identity?.xuid.orEmpty(),
            "\${resolution_width}" to resolutionWidth.toString(),
            "\${resolution_height}" to resolutionHeight.toString()
        )

        val arguments = manifest.optJSONObject("arguments")
        val jvm = arguments?.optJSONArray("jvm")?.let { resolveArguments(it, substitutions, features) }
            ?: listOf("-Djava.library.path=\${'$'}{natives_directory}", "-cp", "\${'$'}{classpath}")
                .map { substitute(it, substitutions) }
        // Legacy Mojang manifests do not contain the modern `arguments.game` array.
        // Build equivalent arguments from authenticated substitutions; never inject
        // placeholder/offline credentials into a launch plan.
        val game = arguments?.optJSONArray("game")?.let { resolveArguments(it, substitutions, features) }
            ?: listOf(
                "--username", "\${auth_player_name}",
                "--version", versionId,
                "--gameDir", workingDirectory.absolutePath,
                "--assetsDir", assetsDirectory.absolutePath,
                "--assetIndex", assetIndex,
                "--uuid", "\${auth_uuid}",
                "--accessToken", "\${auth_access_token}",
                "--userType", "\${user_type}",
                "--userProperties", "\${user_properties}"
            ).map { substitute(it, substitutions) }

        val mainClass = manifest.optString("mainClass")
        require(mainClass.matches(Regex("[A-Za-z0-9_.$]+"))) { "Invalid or missing main class" }
        return Plan(versionId, javaExecutable, jliLibrary, jvmLibrary, mainClass, classpath, jvm, game, assetIndex,
            assetsDirectory, nativesDirectory, workingDirectory, identity, requiredJavaMajor, runtimeJavaMajor)
    }

    /** Evaluate ordered Mojang rules for Android's Linux host environment. */
    internal fun isAllowed(rules: JSONArray?, features: Map<String, Boolean> = emptyMap()): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val os = rule.optJSONObject("os")
            if (os != null) {
                if (os.optString("name") != "linux") continue
                val arch = os.optString("arch")
                if (arch.isNotBlank() && !safeRegexMatches(arch, System.getProperty("os.arch", ""))) continue
                val version = os.optString("version")
                if (version.isNotBlank() && !safeRegexMatches(version, System.getProperty("os.version", ""))) continue
            }
            val requiredFeatures = rule.optJSONObject("features")
            if (requiredFeatures != null) {
                val iterator = requiredFeatures.keys()
                var matches = true
                while (iterator.hasNext()) {
                    val key = iterator.next()
                    if ((features[key] ?: false) != requiredFeatures.optBoolean(key, false)) {
                        matches = false
                        break
                    }
                }
                if (!matches) continue
            }
            allowed = rule.optString("action") == "allow"
        }
        return allowed
    }

    private fun safeRegexMatches(pattern: String, value: String): Boolean =
        try { Regex(pattern).containsMatchIn(value) } catch (_: Exception) { false }

    private fun resolveArguments(
        array: JSONArray,
        values: Map<String, String>,
        features: Map<String, Boolean>
    ): List<String> {
        val output = mutableListOf<String>()
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is String -> output.add(substitute(item, values))
                is JSONObject -> {
                    if (!isAllowed(item.optJSONArray("rules"), features)) continue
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

    private fun substitute(argument: String, values: Map<String, String>): String {
        var result = argument
        values.forEach { (key, value) -> result = result.replace(key, value) }
        return result
    }
}
