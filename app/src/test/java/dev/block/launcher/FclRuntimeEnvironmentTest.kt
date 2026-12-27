package dev.block.launcher

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FclRuntimeEnvironmentTest {
    private val temporaryFolder = TemporaryFolder()

    @Test
    fun preparesRuntimePathsAndWorkingDirectory() {
        temporaryFolder.create()
        try {
            val root = temporaryFolder.newFolder("runtime")
            val bin = File(root, "bin").apply { mkdirs() }
            val lib = File(root, "lib").apply { mkdirs() }
            val java = File(bin, "java").apply { writeText("") }
            val jli = File(lib, "libjli.so").apply { writeText("") }
            val jvm = File(lib, "server").apply { mkdirs() }.let {
                File(it, "libjvm.so").apply { writeText("") }
            }
            val nativeDir = temporaryFolder.newFolder("native")
            val lwjglDir = temporaryFolder.newFolder("lwjgl")
            val nativesDir = temporaryFolder.newFolder("natives")
            val workingDir = temporaryFolder.newFolder("game")
            val homeDir = temporaryFolder.newFolder("home")
            val tmpDir = temporaryFolder.newFolder("tmp")
            val bridge = RecordingBridge()

            val result = FclRuntimeEnvironment(bridge).prepare(
                plan(java, jli, jvm, nativesDir, workingDir),
                nativeDir,
                lwjglDir,
                homeDir,
                tmpDir
            )

            assertTrue(result is FclRuntimeEnvironment.Result.Ready)
            assertEquals(root.canonicalPath, bridge.environment["JAVA_HOME"])
            assertEquals(homeDir.canonicalPath, bridge.environment["HOME"])
            assertEquals(tmpDir.canonicalPath, bridge.environment["TMPDIR"])
            assertEquals(workingDir.canonicalPath, bridge.workingDirectory)
            assertTrue(bridge.environment["LD_LIBRARY_PATH"].orEmpty().contains(nativeDir.canonicalPath))
            assertTrue(bridge.environment["LD_LIBRARY_PATH"].orEmpty().contains(lwjglDir.canonicalPath))
        } finally {
            temporaryFolder.delete()
        }
    }

    @Test
    fun rejectsMissingRuntimeDirectories() {
        temporaryFolder.create()
        try {
            val root = temporaryFolder.newFolder("runtime")
            val java = File(root, "bin/java").apply { parentFile?.mkdirs(); writeText("") }
            val jli = File(root, "lib/libjli.so").apply { parentFile?.mkdirs(); writeText("") }
            val jvm = File(root, "lib/server/libjvm.so").apply { parentFile?.mkdirs(); writeText("") }
            val nativesDir = temporaryFolder.newFolder("natives")
            val workingDir = temporaryFolder.newFolder("game")
            val homeDir = temporaryFolder.newFolder("home")
            val tmpDir = temporaryFolder.newFolder("tmp")

            val result = FclRuntimeEnvironment(RecordingBridge()).prepare(
                plan(java, jli, jvm, nativesDir, workingDir),
                temporaryFolder.newFolder("native"),
                File(temporaryFolder.root, "missing-lwjgl"),
                homeDir,
                tmpDir
            )

            assertTrue(result is FclRuntimeEnvironment.Result.Failure)
        } finally {
            temporaryFolder.delete()
        }
    }

    @Test
    fun rejectsMissingWorkingDirectoryBeforeChangingProcessEnvironment() {
        temporaryFolder.create()
        try {
            val root = temporaryFolder.newFolder("runtime")
            val java = File(root, "bin/java").apply { parentFile?.mkdirs(); writeText("") }
            val jli = File(root, "lib/libjli.so").apply { parentFile?.mkdirs(); writeText("") }
            val jvm = File(root, "lib/server/libjvm.so").apply { parentFile?.mkdirs(); writeText("") }
            val nativeDir = temporaryFolder.newFolder("native")
            val lwjglDir = temporaryFolder.newFolder("lwjgl")
            val nativesDir = temporaryFolder.newFolder("natives")
            val homeDir = temporaryFolder.newFolder("home")
            val tmpDir = temporaryFolder.newFolder("tmp")
            val missingWorkingDir = File(temporaryFolder.root, "missing-game")
            val bridge = RecordingBridge()

            val result = FclRuntimeEnvironment(bridge).prepare(
                plan(java, jli, jvm, nativesDir, missingWorkingDir),
                nativeDir,
                lwjglDir,
                homeDir,
                tmpDir
            )

            assertTrue(result is FclRuntimeEnvironment.Result.Failure)
            assertTrue(bridge.environment.isEmpty())
            assertEquals(null, bridge.workingDirectory)
        } finally {
            temporaryFolder.delete()
        }
    }

    @Test
    fun stopsBeforeChangingDirectoryWhenEnvironmentSetupFails() {
        temporaryFolder.create()
        try {
            val root = temporaryFolder.newFolder("runtime")
            val java = File(root, "bin/java").apply { parentFile?.mkdirs(); writeText("") }
            val jli = File(root, "lib/libjli.so").apply { parentFile?.mkdirs(); writeText("") }
            val jvm = File(root, "lib/server/libjvm.so").apply { parentFile?.mkdirs(); writeText("") }
            val nativeDir = temporaryFolder.newFolder("native")
            val lwjglDir = temporaryFolder.newFolder("lwjgl")
            val nativesDir = temporaryFolder.newFolder("natives")
            val workingDir = temporaryFolder.newFolder("game")
            val homeDir = temporaryFolder.newFolder("home")
            val tmpDir = temporaryFolder.newFolder("tmp")
            val bridge = RecordingBridge(failingEnvironmentName = "HOME")

            val result = FclRuntimeEnvironment(bridge).prepare(
                plan(java, jli, jvm, nativesDir, workingDir),
                nativeDir,
                lwjglDir,
                homeDir,
                tmpDir
            )

            assertTrue(result is FclRuntimeEnvironment.Result.Failure)
            assertEquals(null, bridge.workingDirectory)
            assertEquals(setOf("JAVA_HOME"), bridge.environment.keys)
        } finally {
            temporaryFolder.delete()
        }
    }

    @Test
    fun reportsWorkingDirectoryBridgeFailureAfterEnvironmentSetup() {
        temporaryFolder.create()
        try {
            val root = temporaryFolder.newFolder("runtime")
            val java = File(root, "bin/java").apply { parentFile?.mkdirs(); writeText("") }
            val jli = File(root, "lib/libjli.so").apply { parentFile?.mkdirs(); writeText("") }
            val jvm = File(root, "lib/server/libjvm.so").apply { parentFile?.mkdirs(); writeText("") }
            val nativeDir = temporaryFolder.newFolder("native")
            val lwjglDir = temporaryFolder.newFolder("lwjgl")
            val nativesDir = temporaryFolder.newFolder("natives")
            val workingDir = temporaryFolder.newFolder("game")
            val homeDir = temporaryFolder.newFolder("home")
            val tmpDir = temporaryFolder.newFolder("tmp")
            val bridge = RecordingBridge(failingWorkingDirectory = true)

            val result = FclRuntimeEnvironment(bridge).prepare(
                plan(java, jli, jvm, nativesDir, workingDir),
                nativeDir,
                lwjglDir,
                homeDir,
                tmpDir
            )

            assertTrue(result is FclRuntimeEnvironment.Result.Failure)
            assertEquals(5, bridge.environment.size)
        } finally {
            temporaryFolder.delete()
        }
    }

    private fun plan(
        java: File,
        jli: File,
        jvm: File,
        natives: File,
        working: File
    ) = JavaLaunchPlan.Plan(
        versionId = "test",
        javaExecutable = java,
        jliLibrary = jli,
        jvmLibrary = jvm,
        mainClass = "net.minecraft.client.main.Main",
        classpath = emptyList(),
        jvmArguments = emptyList(),
        gameArguments = emptyList(),
        assetIndex = "test",
        assetsDirectory = File(working, "assets"),
        nativesDirectory = natives,
        workingDirectory = working,
        identity = null,
        requiredJavaMajor = 21,
        runtimeJavaMajor = 21
    )

    private class RecordingBridge(
        private val failingEnvironmentName: String? = null,
        private val failingWorkingDirectory: Boolean = false
    ) : FclRuntimeEnvironment.NativeBridge {
        val environment = mutableMapOf<String, String>()
        var workingDirectory: String? = null

        override fun setEnvironment(name: String, value: String): String {
            if (name == failingEnvironmentName) return "ENV: failed"
            environment[name] = value
            return "ENV: set"
        }

        override fun setWorkingDirectory(directory: File): String {
            if (failingWorkingDirectory) return "CHDIR: failed"
            workingDirectory = directory.canonicalPath
            return workingDirectory!!
        }
    }
}
