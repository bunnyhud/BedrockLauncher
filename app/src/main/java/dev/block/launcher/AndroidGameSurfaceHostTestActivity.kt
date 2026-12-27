package dev.block.launcher

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.Surface
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Exercises the reusable AndroidGameSurfaceHost against the native ANativeWindow
 * and EGL smoke-test bridge. It does not start GLFW or Minecraft.
 */
class AndroidGameSurfaceHostTestActivity : Activity(), AndroidGameSurfaceHost.Listener {
    private lateinit var status: TextView
    private lateinit var host: AndroidGameSurfaceHost
    private val bridge by lazy { AndroidNativeWindowBridge() }
    private val inputQueue by lazy { MinecraftNativeInputQueue() }
    private val graphicsWorker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Nexora-FCL-Surface").apply { isDaemon = true }
    }
    @Volatile private var activeGeneration = 0
    @Volatile private var inputEvents = 0
    @Volatile private var lastInput = "нет"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 16, 28)
        window.navigationBarColor = Color.rgb(7, 16, 28)

        status = TextView(this).apply {
            text = "Ожидаем Android Surface…"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(16, 16, 16, 16)
        }
        host = AndroidGameSurfaceHost(this, this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 16, 28))
            addView(status, LinearLayout.LayoutParams(-1, dp(112)))
            addView(host, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(root)
    }

    override fun onSurfaceCreated(surface: Surface, width: Int, height: Int, generation: Int) {
        activeGeneration = generation
        val acquired = runCatching { bridge.nativeAcquire(surface) }.getOrDefault(false)
        val nativeSize = if (acquired) {
            "${bridge.nativeWidth()} × ${bridge.nativeHeight()}"
        } else "не получен"
        updateStatus("Surface создан • ${width}×${height}\nANativeWindow: $nativeSize\nEGL: проверка…")
        if (!acquired) return

        graphicsWorker.execute {
            val result = runCatching { bridge.nativeEglSmokeTest(surface) }
                .getOrElse { "EGL ошибка: ${it.javaClass.simpleName}: ${it.message}" }
            if (activeGeneration == generation) {
                updateStatus("Surface создан • ${width}×${height}\nANativeWindow: $nativeSize\n$result")
            }
        }
    }

    override fun onSurfaceResized(surface: Surface, width: Int, height: Int, generation: Int) {
        if (generation == activeGeneration) {
            updateStatus("Surface изменён • ${width}×${height}\nВходящих событий: $inputEvents\nПоследнее: $lastInput")
        }
    }

    override fun onSurfaceDestroyed(generation: Int) {
        if (generation == activeGeneration) {
            activeGeneration = 0
            runCatching { bridge.nativeRelease() }
            updateStatus("Surface уничтожен • native window освобождён")
        }
    }

    override fun onInput(event: MinecraftInputEvent) {
        inputEvents++
        val delivered = runCatching {
            inputQueue.enqueue(event)
            inputQueue.drain().size
        }.getOrDefault(0)
        lastInput = "${event.type} / ${event.action}"
        updateStatus(
            "Native input: $lastInput\nСобытий принято: $inputEvents\n" +
                "Передано через JNI: $delivered\nGLFW callbacks пока не подключены"
        )
    }

    override fun onDestroy() {
        activeGeneration = 0
        runCatching { bridge.nativeRelease() }
        graphicsWorker.shutdownNow()
        super.onDestroy()
    }

    private fun updateStatus(value: String) {
        if (!::status.isInitialized) return
        runOnUiThread {
            if (!isFinishing) status.text = value
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)
}
