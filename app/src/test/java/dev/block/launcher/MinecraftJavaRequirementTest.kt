package dev.block.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MinecraftJavaRequirementTest {
    @Test
    fun mapsLegacyVersionsToJava8() {
        assertEquals(8, MinecraftJavaRequirement.forVersion("1.16.5"))
        assertEquals(8, MinecraftJavaRequirement.forVersion("1.12.2"))
    }

    @Test
    fun mapsMinecraft117ToJava16() {
        assertEquals(16, MinecraftJavaRequirement.forVersion("1.17"))
        assertEquals(16, MinecraftJavaRequirement.forVersion("1.17.1"))
    }

    @Test
    fun mapsMinecraft118Through1204ToJava17() {
        assertEquals(17, MinecraftJavaRequirement.forVersion("1.18.2"))
        assertEquals(17, MinecraftJavaRequirement.forVersion("1.20.4"))
    }

    @Test
    fun mapsMinecraft1205AndNewerToJava21() {
        assertEquals(21, MinecraftJavaRequirement.forVersion("1.20.5"))
        assertEquals(21, MinecraftJavaRequirement.forVersion("1.21.1"))
        assertEquals(21, MinecraftJavaRequirement.forVersion("1.21.11"))
    }

    @Test
    fun mapsFutureMajorVersionToJava25() {
        assertEquals(25, MinecraftJavaRequirement.forVersion("26.1"))
    }

    @Test
    fun rejectsMalformedOrUnsupportedVersionIds() {
        assertNull(MinecraftJavaRequirement.forVersion("snapshot"))
        assertNull(MinecraftJavaRequirement.forVersion("1"))
        assertNull(MinecraftJavaRequirement.forVersion("2.0"))
        assertNull(MinecraftJavaRequirement.forVersion(""))
    }
}
