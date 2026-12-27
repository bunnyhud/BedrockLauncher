package dev.block.launcher

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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

    @Test
    fun serializesProcessWideEnvironmentChangesAcrossInstances() {
        temporaryFolder.create()
        val executor = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            fun createInputs(prefix: String): Array<Any> {
                val root = temporaryFolder.newFolder("${prefix}-runtime")
                val java = File(root, "bin/java").apply { parentFile?.mkdirs(); writeText("") }
                val jli = File(root, "lib/libjli.so").apply { parentFile?.mkdirs(); writeText("") }
                val jvm = File(root, "lib/server/libjvm.so").apply { parentFile?.mkdirs(); writeText("") }
                return arrayOf(
                    plan(java, jli, jvm, temporaryFolder.newFolder("${prefix}-natives"),
                        temporaryFolder.newFolder("${prefix}-game")),
                    temporaryFolder.newFolder("${prefix}-native"),
                    temporaryFolder.newFolder("${prefix}-lwjgl"),
                    temporaryFolder.newFolder("${prefix}-home"),
                    temporaryFolder.newFolder("${prefix}-tmp")
                )
            }

            val firstInputs = createInputs("first")
            val secondInputs = createInputs("second")
            val firstEntered = CountDownLatch(1)
            val releaseFirst = CountDownLatch(1)
            val secondEntered = CountDownLatch(1)
            val activeCalls = AtomicInteger()
            val maximumConcurrentCalls = AtomicInteger()
            val bridge = object : FclRuntimeEnvironment.NativeBridge {
                override fun setEnvironment(name: String, value: String): String {
                    val active = activeCalls.incrementAndGet()
                    maximumConcurrentCalls.updateAndGet { previous -> maxOf(previous, active) }
                    try {
                        if (Thread.currentThread().name.contains("pool")) {
                            if (firstEntered.count == 1L) {
                                firstEntered.countDown()
                                check(releaseFirst.await(5, TimeUnit.SECONDS))
                            } else {
                                secondEntered.countDown()
                            }
                        }
                        return "ENV: set"
                    } finally {
                        activeCalls.decrementAndGet()
                    }
                }

                override fun setWorkingDirectory(directory: File): String =
                    directory.canonicalPath
            }

            val first = executor.submit<FclRuntimeEnvironment.Result> {
                FclRuntimeEnvironment(bridge).prepare(
                    firstInputs[0] as JavaLaunchPlan.Plan,
                    firstInputs[1] as File,
                    firstInputs[2] as File,
                    firstInputs[3] as File,
                    firstInputs[4] as File
                )
            }
            assertTrue(firstEntered.await(5, TimeUnit.SECONDS))
            val second = executor.submit<FclRuntimeEnvironment.Result> {
                FclRuntimeEnvironment(bridge).prepare(
                    secondInputs[0] as JavaLaunchPlan.Plan,
                    secondInputs[1] as File,
                    secondInputs[2] as File,
                    secondInputs[3] as File,
                    secondInputs[4] as File
                )
            }

            assertTrue(!secondEntered.await(200, TimeUnit.MILLISECONDS))
            releaseFirst.countDown()
            assertTrue(first.get(5, TimeUnit.SECONDS) is FclRuntimeEnvironment.Result.Ready)
            assertTrue(second.get(5, TimeUnit.SECONDS) is FclRuntimeEnvironment.Result.Ready)
            assertEquals(1, maximumConcurrentCalls.get())
        } finally {
            executor.shutdownNow()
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
