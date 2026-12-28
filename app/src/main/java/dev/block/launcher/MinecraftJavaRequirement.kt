package dev.block.launcher

/**
 * Minimum Java major versions used by supported vanilla Minecraft releases.
 * Mojang's version manifest remains authoritative when it declares javaVersion.
 */
internal object MinecraftJavaRequirement {
    fun forVersion(versionId: String): Int? {
        val match = Regex("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:[-+].*)?$").find(versionId)
            ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: 0

        return when {
            major >= 26 -> 25
            major != 1 -> null
            minor > 20 || (minor == 20 && patch >= 5) -> 21
            minor >= 18 -> 17
            minor == 17 -> 16
            minor in 1..16 -> 8
            else -> null
        }
    }
}
