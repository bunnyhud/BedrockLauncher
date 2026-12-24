package dev.block.launcher

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Verifies Android's native Surface lifecycle independently from the game renderer.
 * This is a prerequisite test for the future JNI/GLFW window bridge, not a Minecraft renderer.
 */
class AndroidGameSurfaceTestActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var status: TextView
    private var surfaceReady = false
    private var width = 0
    private var height = 0
    private var generation = 0
    private var touchCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 16, 28)
        window.navigationBarColor = Color.rgb(7, 16, 28)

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
        val gameSurface = SurfaceView(this).apply {
            setBackgroundColor(Color.rgb(12, 31, 48))
            holder.addCallback(this@AndroidGameSurfaceTestActivity)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    touchCount++
                    updateStatus("Touch input received")
                }
                true
            }
        }
        val footer = TextView(this).apply {
            text = "ТЕСТ ОКНА • Коснись области выше • НАЗАД — выход"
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

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = holder.surface.isValid
        generation++
        updateStatus("Surface created")
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        this.width = width
        this.height = height
        surfaceReady = holder.surface.isValid
        updateStatus("Surface changed")
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        width = 0
        height = 0
        updateStatus("Surface destroyed")
    }

    private fun updateStatus(event: String) {
        if (!::status.isInitialized) return
        status.text = buildString {
            appendLine(event)
            appendLine("State: ${if (surfaceReady) "READY" else "WAITING"}")
            appendLine("Valid: ${surfaceReady}")
            appendLine("Size: ${width} × ${height}")
            appendLine("Surface generation: ${generation}")
            append("Touch events: ${touchCount}")
        }
        status.setTextColor(if (surfaceReady) Color.rgb(110, 230, 160) else Color.rgb(255, 190, 110))
    }
}
