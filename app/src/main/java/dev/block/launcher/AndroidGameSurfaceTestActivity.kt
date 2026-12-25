package dev.block.launcher

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Exercises Android Surface creation, buffer posting, resize and touch input.
 * This is a platform smoke test, not a GLFW bridge or Minecraft renderer.
 */
class AndroidGameSurfaceTestActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var status: TextView
    private lateinit var gameSurface: SurfaceView
    private var nativeBridge: AndroidNativeWindowBridge? = null
    private val eglExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Nexora-EGL-SmokeTest").apply { isDaemon = true }
    }
    @Volatile private var eglTestGeneration = 0
    @Volatile private var eglTestedSurfaceGeneration = -1
    @Volatile private var nativeWindowState = "not initialized"
    @Volatile private var eglState = "not tested"
    @Volatile private var surfaceReady = false
    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var generation = 0
    @Volatile private var touchCount = 0
    @Volatile private var keyEventCount = 0
    @Volatile private var mouseEventCount = 0
    @Volatile private var lastInput = "none"
    @Volatile private var frameCount = 0
    @Volatile private var lastPost = "not attempted"
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(77, 166, 255)
        textSize = 42f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 16, 28)
        window.navigationBarColor = Color.rgb(7, 16, 28)
        nativeBridge = try { AndroidNativeWindowBridge().also { nativeWindowState = "JNI bridge loaded" } }
        catch (error: UnsatisfiedLinkError) { nativeWindowState = "JNI unavailable: ${error.message}"; null }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 16, 28))
            setPadding(20, 20, 20, 20)
        }
        val title = TextView(this).apply {
            text = "NEXORA • ANDROID GAME SURFACE"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 12)
        }
        status = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(190, 210, 230))
            text = "Ожидаем создание Android Surface…"
            setPadding(8, 12, 8, 12)
        }
        gameSurface = SurfaceView(this).apply {
            setBackgroundColor(Color.rgb(12, 31, 48))
            isFocusable = true
            isFocusableInTouchMode = true
            holder.addCallback(this@AndroidGameSurfaceTestActivity)
            setOnTouchListener { view, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                    event.actionMasked == MotionEvent.ACTION_MOVE ||
                    event.actionMasked == MotionEvent.ACTION_UP) {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_UP) touchCount++
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        view.requestFocus()
                        if (android.os.Build.VERSION.SDK_INT >= 26) view.requestPointerCapture()
                    }
                    lastInput = "touch ${MotionEvent.actionToString(event.actionMasked)} @ ${event.x.toInt()},${event.y.toInt()}"
                    drawTestFrame(lastInput)
                    updateStatus("Touch input received")
                }
                true
            }
            setOnCapturedPointerListener { _, event ->
                mouseEventCount++
                lastInput = "captured mouse dx=${event.getAxisValue(MotionEvent.AXIS_RELATIVE_X).toInt()} dy=${event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y).toInt()} buttons=${event.buttonState}"
                updateStatus("Captured relative mouse input received")
                true
            }
        }
        val footer = TextView(this).apply {
            text = "SURFACE + INPUT TEST • Коснись области для фокуса • НАЗАД — выход"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(150, 190, 220))
            setPadding(8, 12, 8, 8)
            setOnClickListener { finish() }
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(gameSurface, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(footer, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::gameSurface.isInitialized && gameSurface.hasFocus()) {
            keyEventCount++
            lastInput = "key ${KeyEvent.keyCodeToString(event.keyCode)} " + if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"
            drawTestFrame(lastInput)
            updateStatus("Hardware keyboard event received")
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) { finish(); return true }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) {
            mouseEventCount++
            lastInput = "mouse ${MotionEvent.actionToString(event.actionMasked)} x=${event.x.toInt()} y=${event.y.toInt()} buttons=${event.buttonState}"
            updateStatus("Hardware mouse event received")
            return true
        }
        return super.onGenericMotionEvent(event)
    }
    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = holder.surface.isValid
        generation++
        acquireNativeWindow(holder)
        drawTestFrame("Surface created")
        updateStatus("Surface created")
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        this.width = width
        this.height = height
        surfaceReady = holder.surface.isValid
        acquireNativeWindow(holder)
        drawTestFrame("Surface resized")
        updateStatus("Surface changed (format=$format)")
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        eglTestGeneration++
        width = 0
        height = 0
        nativeBridge?.nativeRelease()
        nativeWindowState = "released"
        lastPost = "surface destroyed"
        updateStatus("Surface destroyed")
    }

    override fun onDestroy() {
        try { nativeBridge?.nativeRelease() } catch (_: Throwable) { }
        nativeWindowState = "released on activity destroy"
        eglTestGeneration++
        eglState = "activity destroyed"
        eglExecutor.shutdown()
        super.onDestroy()
    }

    private fun acquireNativeWindow(holder: SurfaceHolder) {
        val bridge = nativeBridge ?: return
        nativeWindowState = try {
            if (bridge.nativeAcquire(holder.surface)) {
                "ANativeWindow ${bridge.nativeWidth()} × ${bridge.nativeHeight()}"
            } else "ANativeWindow acquisition failed"
        } catch (error: Throwable) {
            "JNI error: ${error.javaClass.simpleName}: ${error.message}"
        }
        // A resize callback may follow surfaceCreated for the same Surface.
        // Run one EGL smoke test per Surface generation, not once per callback.
        if (eglTestedSurfaceGeneration == generation) return
        eglTestedSurfaceGeneration = generation
        // EGL initialization can block on some device drivers. Keep it off the UI
        // thread. Retain the holder's Surface object; JNI acquires its own
        // ANativeWindow reference when the worker actually starts.
        val testGeneration = ++eglTestGeneration
        val testSurface = holder.surface
        eglState = "queued on graphics worker"
        updateStatus("Native window acquired; EGL test queued")
        try {
            eglExecutor.execute {
                val result = try {
                    bridge.nativeEglSmokeTest(testSurface)
                } catch (error: Throwable) {
                    "EGL JNI error: ${error.javaClass.simpleName}: ${error.message}"
                }
                if (testGeneration == eglTestGeneration && surfaceReady) {
                    eglState = result
                    updateStatus("Native window / EGL test completed")
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            eglState = "EGL worker unavailable"
            updateStatus("Native window acquired; EGL worker unavailable")
        }
    }

    private fun drawTestFrame(message: String) {
        val holder = gameSurface.holder
        if (!surfaceReady || !holder.surface.isValid) {
            lastPost = "skipped: invalid surface"
            return
        }
        var canvas: Canvas? = null
        try {
            canvas = holder.lockCanvas()
            if (canvas == null) {
                lastPost = "lockCanvas returned null"
                return
            }
            canvas.drawColor(Color.rgb(8, 25, 40))
            paint.textSize = (width.coerceAtMost(height).coerceAtLeast(1) / 18f).coerceIn(18f, 48f)
            canvas.drawText("NEXORA SURFACE OK", 28f, 68f, paint)
            paint.textSize = 20f
            canvas.drawText(message, 28f, 108f, paint)
            frameCount++
            lastPost = "posted frame #$frameCount"
        } catch (error: Exception) {
            lastPost = "draw failed: ${error.javaClass.simpleName}: ${error.message}"
        } finally {
            if (canvas != null) {
                try {
                    holder.unlockCanvasAndPost(canvas)
                } catch (error: Exception) {
                    lastPost = "post failed: ${error.javaClass.simpleName}: ${error.message}"
                }
            }
        }
    }

    private fun updateStatus(event: String) {
        if (!::status.isInitialized) return
        val report = buildString {
            appendLine(event)
            appendLine("State: ${if (surfaceReady) "READY" else "WAITING"}")
            appendLine("Valid: $surfaceReady")
            appendLine("Size: ${width} × ${height}")
            appendLine("Surface generation: $generation")
            appendLine("Native bridge: $nativeWindowState")
            appendLine("EGL smoke test: $eglState")
            appendLine("Frames posted: $frameCount")
            appendLine("Last buffer: $lastPost")
            appendLine("Touch taps: $touchCount")
            appendLine("Keyboard events: $keyEventCount")
            appendLine("Mouse events: $mouseEventCount")
            append("Last input: $lastInput")
        }
        runOnUiThread {
            if (!isFinishing && ::status.isInitialized) {
                status.text = report
                status.setTextColor(if (surfaceReady) Color.rgb(110, 230, 160) else Color.rgb(255, 190, 110))
            }
        }
    }
}
