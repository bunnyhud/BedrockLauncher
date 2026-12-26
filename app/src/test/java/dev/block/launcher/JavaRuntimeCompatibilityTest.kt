package dev.block.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JavaRuntimeCompatibilityTest {
    @Test
    fun acceptsExactManifestRuntimeMatch() {
        JavaRuntimeCompatibility.requireCompatible(requiredMajor = 21, runtimeMajor = 21)
    }

    @Test
    fun rejectsRuntimeOlderThanManifestRequirement() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            JavaRuntimeCompatibility.requireCompatible(requiredMajor = 21, runtimeMajor = 17)
        }
        assertEquals(
            "Minecraft requires Java 21, but the selected Runtime is Java 17",
            error.message
        )
    }

    @Test
    fun rejectsRuntimeNewerThanManifestRequirement() {
        assertThrows(IllegalArgumentException::class.java) {
            JavaRuntimeCompatibility.requireCompatible(requiredMajor = 21, runtimeMajor = 25)
        }
    }

    @Test
    fun acceptsLegacyManifestWithoutJavaRequirement() {
        JavaRuntimeCompatibility.requireCompatible(requiredMajor = null, runtimeMajor = 17)
    }

    @Test
    fun rejectsInvalidRuntimeMajor() {
        assertThrows(IllegalArgumentException::class.java) {
            JavaRuntimeCompatibility.requireCompatible(requiredMajor = 21, runtimeMajor = 0)
        }
    }
}
