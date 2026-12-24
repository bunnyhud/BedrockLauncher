package dev.block.launcher

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/**
 * Runs the first embedded-HotSpot JVM creation experiment in a dedicated Android
 * process. A native VM/linker failure is therefore isolated from the launcher UI.
 */
class JvmProbeActivity : Activity() {
    companion object {
        init { System.loadLibrary("nexora_window") }
    }

    private external fun nativeCreateVmProbe(
        jliPath: String,
        jvmPath: String,
        javaHome: String,
        libraryPath: String,
        userHome: String,
        tempDirectory: String
    ): String

    private external fun nativeLaunchJliVersionProbe(
        jliPath: String,
        javaExecutable: String,
        javaHome: String,
        libraryPath: String,
        userHome: String,
        tempDirectory: String
    ): String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 16, 28)
        window.navigationBarColor = Color.rgb(7, 16, 28)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            setBackgroundColor(Color.rgb(7, 16, 28))
        }
        val title = TextView(this).apply {
            text = "NEXORA • EMBEDDED JVM PROBE"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val result = TextView(this).apply {
            text = "Изолированная проверка создания Java VM…"
            textSize = 13f
            setTextColor(Color.rgb(190, 210, 230))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        val jliButton = TextView(this).apply {
            text = "ЗАПУСТИТЬ JLI -version"
            textSize = 14f
            setTextColor(Color.rgb(90, 190, 255))
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            isEnabled = false
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(result, LinearLayout.LayoutParams(-1, -2))
        root.addView(jliButton, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        val runtime = File(intent.getStringExtra("runtime") ?: "")
        val jli = File(intent.getStringExtra("jli") ?: "")
        val jvm = File(intent.getStringExtra("jvm") ?: "")
        val runtimeRoot = try { runtime.canonicalFile } catch (_: Exception) { runtime }
        val rootPrefix = runtimeRoot.path + File.separator
        if (!runtimeRoot.isDirectory || !jli.isFile || !jvm.isFile ||
            !jli.canonicalPath.startsWith(rootPrefix) || !jvm.canonicalPath.startsWith(rootPrefix) ||
            jli.name != "libjli.so" || jvm.name != "libjvm.so") {
            result.text = "ОШИБКА: Runtime/JLI/JVM не найдены или путь выходит за каталог Runtime."
            result.setTextColor(Color.rgb(255, 130, 130))
            return
        }

        val javaRelative = intent.getStringExtra("java") ?: "bin/java"
        val javaExecutable = File(runtimeRoot, javaRelative).canonicalFile
        if (!javaExecutable.path.startsWith(rootPrefix) || !javaExecutable.isFile) {
            result.text = "ОШИБКА: исполняемый файл Java не найден внутри Runtime."
            result.setTextColor(Color.rgb(255, 130, 130))
            return
        }
        // HotSpot supports only one VM per process: keep JLI disabled until the
        // JNI_CreateJavaVM probe has completed and destroyed its temporary VM.
        jliButton.setOnClickListener {
            jliButton.isEnabled = false
            result.text = "Запускается JLI_Launch(java -version)…"
            Thread {
                val libraryDirs = runtimeRoot.walkTopDown()
                    .filter { it.isDirectory && it.listFiles()?.any { file -> file.isFile && file.extension == "so" } == true }
                    .map { it.absolutePath }.toList()
                val nativePath = (libraryDirs + applicationInfo.nativeLibraryDir + jli.parentFile.absolutePath + jvm.parentFile.absolutePath)
                    .distinct().joinToString(":")
                val jliOutput = try {
                    nativeLaunchJliVersionProbe(
                        jli.canonicalPath, javaExecutable.absolutePath, runtimeRoot.absolutePath,
                        nativePath, filesDir.absolutePath, cacheDir.absolutePath
                    )
                } catch (error: Throwable) {
                    "JLI probe failed: ${error.javaClass.simpleName}: ${error.message}"
                }
                runOnUiThread {
                    result.text = jliOutput + "\n\nJLI -version is a launcher smoke test, not Minecraft."
                    jliButton.isEnabled = true
                }
            }.start()
        }

        Thread {
            val libraryDirs = runtimeRoot.walkTopDown()
                .filter { it.isDirectory && it.listFiles()?.any { file -> file.isFile && file.extension == "so" } == true }
                .map { it.absolutePath }.toList()
            val libraryPath = (libraryDirs + applicationInfo.nativeLibraryDir + jli.parentFile.absolutePath + jvm.parentFile.absolutePath)
                .distinct().joinToString(":")
            val output = try {
                nativeCreateVmProbe(
                    jli.canonicalPath,
                    jvm.canonicalPath,
                    runtimeRoot.absolutePath,
                    libraryPath,
                    filesDir.absolutePath,
                    cacheDir.absolutePath
                )
            } catch (error: Throwable) {
                "JVM probe failed: ${error.javaClass.simpleName}: ${error.message}"
            }
            runOnUiThread {
                result.text = output + "\n\nЭто изолированный тест создания JVM, не запуск Minecraft."
                result.setTextColor(if (output.startsWith("JVM CREATE: SUCCESS"))
                    Color.rgb(110, 230, 160) else Color.rgb(255, 170, 110))
                jliButton.isEnabled = !output.contains("DestroyJavaVM returned")
                if (!jliButton.isEnabled) {
                    result.append("\nJLI test is disabled because the embedded VM did not shut down cleanly.")
                }
            }
        }.start()
    }
}
