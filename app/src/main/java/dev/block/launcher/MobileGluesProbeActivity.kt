package dev.block.launcher

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/**
 * Loads the packaged MobileGlues native library in a dedicated process.
 * MobileGlues performs EGL/GLES bootstrap from its native static initializer.
 * Process isolation keeps a native driver failure away from the launcher UI.
 */
class MobileGluesProbeActivity : Activity() {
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
            text = "NEXORA • MOBILEGLUES NATIVE PROBE"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val result = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(190, 210, 230))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            text = "Проверка ARM64 и загрузки native-библиотеки…"
        }
        val close = TextView(this).apply {
            text = "ЗАКРЫТЬ"
            textSize = 14f
            setTextColor(Color.rgb(90, 190, 255))
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            setOnClickListener { finish() }
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(result, LinearLayout.LayoutParams(-1, -2))
        root.addView(close, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        val abi = Build.SUPPORTED_ABIS.joinToString()
        val nativeFile = File(applicationInfo.nativeLibraryDir, "libmobileglues.so")
        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) {
            result.text = "НЕПОДДЕРЖИВАЕМАЯ АРХИТЕКТУРА\nABI: " + abi + "\nMobileGlues в этой сборке предназначен для ARM64."
            result.setTextColor(Color.rgb(255, 170, 110))
            return
        }
        if (!nativeFile.isFile || nativeFile.length() < 1024) {
            result.text = "NATIVE-ФАЙЛ НЕ НАЙДЕН\nОжидался: " + nativeFile.absolutePath
            result.setTextColor(Color.rgb(255, 120, 120))
            return
        }
        try {
            System.loadLibrary("mobileglues")
            result.text = "NATIVE LOAD: SUCCESS\nABI: " + abi +
                "\nФайл: " + nativeFile.name +
                "\nРазмер: " + (nativeFile.length() / (1024 * 1024)) + " MiB" +
                "\nПроцесс: " + android.os.Process.myPid() +
                "\n\nБиблиотека загрузилась и её native EGL/GLES bootstrap завершился без Java-ошибки. Это ещё не тест LWJGL/GLFW или запуска Minecraft."
            result.setTextColor(Color.rgb(110, 230, 160))
        } catch (error: Throwable) {
            result.text = "NATIVE LOAD: FAILED\n" + error.javaClass.simpleName + ": " + error.message +
                "\nФайл: " + nativeFile.absolutePath
            result.setTextColor(Color.rgb(255, 130, 130))
        }
    }
}
