package dev.block.launcher

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JavaInstallPlanTest {
    @Test
    fun createsClientAndLibraryDownloadPlan() {
        val json = JSONObject()
            .put("mainClass", "net.minecraft.client.main.Main")
            .put("assets", "1.21")
            .put("downloads", JSONObject().put("client", JSONObject()
                .put("url", "https://piston-data.mojang.com/v1/client.jar")
                .put("sha1", "a".repeat(40))
                .put("size", 1024)))
            .put("libraries", org.json.JSONArray().put(JSONObject()
                .put("name", "org.example:sample:1.0")
                .put("downloads", JSONObject().put("artifact", JSONObject()
                    .put("path", "org/example/sample/1.0/sample-1.0.jar")
                    .put("url", "https://libraries.minecraft.net/org/example/sample/1.0/sample-1.0.jar")
                    .put("size", 512)))))
        val plan = JavaInstallPlan.fromVersionJson("1.21", json)
        assertEquals("net.minecraft.client.main.Main", plan.mainClass)
        assertEquals(2, plan.artifacts.size)
        assertEquals(1536L, plan.totalKnownBytes)
        assertTrue(plan.artifacts.any { it.kind == JavaInstallPlan.Kind.CLIENT })
        assertTrue(plan.artifacts.any { it.kind == JavaInstallPlan.Kind.LIBRARY })
    }

    @Test
    fun preservesNativeArtifactsAsExplicitCandidates() {
        val json = JSONObject()
            .put("downloads", JSONObject().put("client", JSONObject()
                .put("url", "https://launcher.mojang.com/client.jar")))
            .put("libraries", org.json.JSONArray().put(JSONObject()
                .put("name", "org.example:native:1.0")
                .put("downloads", JSONObject().put("classifiers", JSONObject()
                    .put("natives-linux", JSONObject()
                        .put("path", "org/example/native/1.0/native-1.0-natives-linux.jar")
                        .put("url", "https://libraries.minecraft.net/org/example/native/1.0/native.jar"))))))
        val plan = JavaInstallPlan.fromVersionJson("test", json)
        assertTrue(plan.artifacts.any { it.kind == JavaInstallPlan.Kind.NATIVE })
    }

    @Test
    fun rejectsUntrustedArtifactHosts() {
        val json = JSONObject().put("downloads", JSONObject().put("client", JSONObject()
            .put("url", "https://example.com/client.jar")))
        try {
            JavaInstallPlan.fromVersionJson("test", json)
            throw AssertionError("Expected untrusted host to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Untrusted"))
        }
    }

    @Test
    fun rejectsNonHttpsArtifactUrls() {
        val json = JSONObject().put("downloads", JSONObject().put("client", JSONObject()
            .put("url", "http://piston-data.mojang.com/client.jar")))
        try {
            JavaInstallPlan.fromVersionJson("test", json)
            throw AssertionError("Expected non-HTTPS URL to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Untrusted"))
        }
    }

    @Test
    fun recordsAssetIndexWhenProvided() {
        val json = JSONObject()
            .put("downloads", JSONObject().put("client", JSONObject()
                .put("url", "https://piston-data.mojang.com/client.jar")))
            .put("assetIndex", JSONObject()
                .put("url", "https://piston-meta.mojang.com/assets/index.json")
                .put("sha1", "b".repeat(40))
                .put("size", 256))
            .put("assets", "test-assets")
        val plan = JavaInstallPlan.fromVersionJson("test", json)
        assertNotNull(plan.assetIndex)
        assertEquals(JavaInstallPlan.Kind.ASSET_INDEX, plan.assetIndex?.kind)
        assertEquals("test-assets", plan.assetsId)
        assertFalse(plan.artifacts.any { it.kind == JavaInstallPlan.Kind.ASSET_INDEX })
    }
}
