package dev.block.launcher

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidRuntimeInspectorTest {
    private fun createRuntime(
        architecture: String = "aarch64",
        machine: Int = 183
    ): File {
        val root = java.nio.file.Files.createTempDirectory("nexora-runtime-test-").toFile()
        val bin = File(root, "bin").apply { mkdirs() }
        val lib = File(root, "lib").apply { mkdirs() }
        writeElf(File(bin, "java"), machine)
        File(bin, "java").setExecutable(true, true)
        writeElf(File(lib, "libjli.so"), machine)
        writeElf(File(lib, "libjvm.so"), machine)
        File(root, "runtime.properties").writeText(
            "java=bin/java\n" +
                "libjli=lib/libjli.so\n" +
                "libjvm=lib/libjvm.so\n" +
                "javaVersion=21.0.2\n" +
                "architecture=$architecture\n"
        )
        return root
    }

    private fun writeElf(file: File, machine: Int) {
        val header = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        header.put(byteArrayOf(0x7f, 0x45, 0x4c, 0x46))
        header.put(2.toByte())
        header.put(1.toByte())
        header.position(18)
        header.put(machine.toByte())
        header.put((machine shr 8).toByte())
        file.writeBytes(header.array())
    }

    @Test
    fun acceptsValidArm64Runtime() {
        val root = createRuntime()
        try {
            val report = AndroidRuntimeInspector.inspect(root)
            assertTrue(report.errors.toString(), report.isReady)
            assertEquals(21, report.javaMajor)
            assertEquals("java", report.javaExecutable?.name)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonArm64ElfLibraries() {
        val root = createRuntime(machine = 62)
        try {
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.any { it.contains("ARM64 ELF") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsArchitectureMismatch() {
        val root = createRuntime(architecture = "x86_64")
        try {
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.any { it.contains("unsupported architecture") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsRuntimePathsEscapingRoot() {
        val root = createRuntime()
        try {
            File(root, "runtime.properties").writeText(
                "java=../outside/java\n" +
                    "libjli=lib/libjli.so\n" +
                    "libjvm=lib/libjvm.so\n" +
                    "javaVersion=21\n" +
                    "architecture=aarch64\n"
            )
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.any { it.contains("outside") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsMissingArchitectureMetadata() {
        val root = createRuntime()
        try {
            File(root, "runtime.properties").writeText(
                "java=bin/java\\n" +
                    "libjli=lib/libjli.so\\n" +
                    "libjvm=lib/libjvm.so\\n" +
                    "javaVersion=21.0.2\\n"
            )
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.contains("Runtime architecture metadata is missing"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonExecutableJavaBinary() {
        val root = createRuntime()
        try {
            File(root, "bin/java").setExecutable(false, true)
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.contains("Java executable does not have execute permission"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsMissingRuntimeMetadata() {
        val root = createRuntime()
        try {
            File(root, "runtime.properties").delete()
            val report = AndroidRuntimeInspector.inspect(root)
            assertFalse(report.isReady)
            assertTrue(report.errors.contains("runtime.properties is missing"))
        } finally {
            root.deleteRecursively()
        }
    }
}
