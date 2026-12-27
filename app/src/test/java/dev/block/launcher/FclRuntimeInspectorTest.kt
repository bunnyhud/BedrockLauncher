package dev.block.launcher

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.Rule

class FclRuntimeInspectorTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun reportsMissingFclBridgeLibrariesWithoutLoadingAnything() {
        val nativeDirectory = temporaryFolder.newFolder("native")
        val lwjglDirectory = temporaryFolder.newFolder("lwjgl")
        val runtimeDirectory = temporaryFolder.newFolder("runtime")
        var probeCalls = 0

        val report = FclRuntimeInspector.inspect(
            nativeDirectory,
            lwjglDirectory,
            runtimeDirectory
        ) {
            probeCalls++
            "unexpected"
        }

        assertEquals(0, probeCalls)
        assertFalse(report.bridgeReady)
        assertFalse(report.lwjglNativesPresent)
        assertFalse(report.javaRuntimeReady)
        assertFalse(report.readyForBridgeIntegration)
        assertEquals(
            FclRuntimeInspector.requiredBridgeLibraries.size,
            report.bridgeLibraries.size
        )
        assertTrue(report.bridgeLibraries.all { !it.loaded })
    }

    @Test
    fun reportsBridgeLibrariesOnlyWhenEveryLibraryLoads() {
        val nativeDirectory = temporaryFolder.newFolder("native")
        val lwjglDirectory = temporaryFolder.newFolder("lwjgl")
        val runtimeDirectory = temporaryFolder.newFolder("runtime")
        FclRuntimeInspector.requiredBridgeLibraries.forEach { name ->
            File(nativeDirectory, name).writeBytes(byteArrayOf(1, 2, 3))
        }
        File(lwjglDirectory, "liblwjgl.so").writeBytes(byteArrayOf(1))

        val report = FclRuntimeInspector.inspect(
            nativeDirectory,
            lwjglDirectory,
            runtimeDirectory
        ) { "LOAD OK: test linker result" }

        assertTrue(report.bridgeReady)
        assertTrue(report.lwjglNativesPresent)
        assertFalse(report.javaRuntimeReady)
        assertFalse(report.readyForBridgeIntegration)
    }

    @Test
    fun rejectsAnyBridgeLibraryThatFailsToLoad() {
        val nativeDirectory = temporaryFolder.newFolder("native")
        val lwjglDirectory = temporaryFolder.newFolder("lwjgl")
        val runtimeDirectory = temporaryFolder.newFolder("runtime")
        FclRuntimeInspector.requiredBridgeLibraries.forEach { name ->
            File(nativeDirectory, name).writeBytes(byteArrayOf(1, 2, 3))
        }
        var call = 0

        val report = FclRuntimeInspector.inspect(
            nativeDirectory,
            lwjglDirectory,
            runtimeDirectory
        ) {
            call++
            if (call == 2) "LOAD FAILED: missing dependency" else "LOAD OK: test linker result"
        }

        assertFalse(report.bridgeReady)
        assertEquals(3, report.bridgeLibraries.size)
        assertEquals(2, report.bridgeLibraries.count { it.loaded })
    }
}
