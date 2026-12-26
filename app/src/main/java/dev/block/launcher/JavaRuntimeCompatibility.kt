package dev.block.launcher

/**
 * Checks the Java major version declared by Mojang's version manifest.
 * A missing declaration is tolerated for legacy manifests; a declared
 * requirement must match the imported runtime exactly.
 */
internal object JavaRuntimeCompatibility {
    fun requireCompatible(requiredMajor: Int?, runtimeMajor: Int) {
        require(runtimeMajor in 1..100) {
            "Selected Java Runtime reports an invalid major version"
        }
        if (requiredMajor == null) return
        require(requiredMajor in 1..100) {
            "Minecraft manifest declares an invalid Java major version"
        }
        require(runtimeMajor == requiredMajor) {
            "Minecraft requires Java $requiredMajor, but the selected Runtime is Java $runtimeMajor"
        }
    }
}
