package dev.block.launcher

import android.app.Activity
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Standalone OpenGL ES smoke test for the future Minecraft renderer.
 * This intentionally does not claim to render Minecraft or emulate LWJGL.
 */
class GraphicsTestActivity : Activity() {
    private lateinit var surface: GLSurfaceView
    private lateinit var status: TextView
    private lateinit var renderer: NexoraGlSmokeRenderer
    private var touchCount = 0

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        immersive()
        renderer = NexoraGlSmokeRenderer { report ->
            runOnUiThread {
                if (!isFinishing && ::status.isInitialized) status.text = report
            }
        }
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    touchCount++
                    status.text = renderer.currentReport(touchCount)
                }
                true
            }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 16, 28))
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(20, 12, 20, 12)
            text = "Создаём OpenGL ES контекст…"
            setBackgroundColor(Color.rgb(14, 31, 48))
        }
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = TextView(this).apply {
            text = "NEXORA GPU SMOKE TEST  •  Коснись экрана для проверки ввода  •  НАЗАД — выход"
            setTextColor(Color.rgb(150, 190, 220))
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(8, 10, 8, 10)
            setBackgroundColor(Color.rgb(14, 31, 48))
            setOnClickListener { finish() }
        }
        root.addView(footer, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) surface.onResume()
        immersive()
    }

    override fun onPause() {
        if (::surface.isInitialized) surface.onPause()
        super.onPause()
    }
}

private class NexoraGlSmokeRenderer(
    private val onReport: (String) -> Unit
) : GLSurfaceView.Renderer {
    @Volatile private var report = "Ожидаем OpenGL ES…"
    private var program = 0
    private var positionLocation = -1
    private var angleLocation = -1
    private var frameCount = 0
    private var lastReportAt = System.nanoTime()
    private var fps = 0f
    private val vertices: FloatBuffer = ByteBuffer.allocateDirect(6 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-0.55f, -0.48f, 0.55f, -0.48f, 0f, 0.58f))
            position(0)
        }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.025f, 0.075f, 0.12f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, """
            attribute vec2 aPosition;
            uniform float uAngle;
            void main() {
                float c = cos(uAngle);
                float s = sin(uAngle);
                vec2 p = vec2(aPosition.x * c - aPosition.y * s,
                              aPosition.x * s + aPosition.y * c);
                gl_Position = vec4(p, 0.0, 1.0);
            }
        """.trimIndent())
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, """
            precision mediump float;
            void main() {
                gl_FragColor = vec4(0.25, 0.72, 1.0, 1.0);
            }
        """.trimIndent())
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val reason = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            program = 0
            report = "OpenGL shader link error: $reason"
            onReport(report)
            return
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
        angleLocation = GLES20.glGetUniformLocation(program, "uAngle")
        val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "unknown"
        val device = GLES20.glGetString(GLES20.GL_RENDERER) ?: "unknown"
        val version = GLES20.glGetString(GLES20.GL_VERSION) ?: "unknown"
        report = "OpenGL ES context: READY\nGPU: $vendor • $device\nAPI: $version\nShader: compiling and linking succeeded"
        onReport(report)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (program != 0) {
            val angle = (System.nanoTime() % 8_000_000_000L).toFloat() / 8_000_000_000f * 6.2831853f
            GLES20.glUseProgram(program)
            GLES20.glUniform1f(angleLocation, angle)
            GLES20.glEnableVertexAttribArray(positionLocation)
            GLES20.glVertexAttribPointer(positionLocation, 2, GLES20.GL_FLOAT, false, 0, vertices)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
            GLES20.glDisableVertexAttribArray(positionLocation)
        }
        frameCount++
        val now = System.nanoTime()
        val elapsed = now - lastReportAt
        if (elapsed >= 1_000_000_000L) {
            fps = frameCount * 1_000_000_000f / elapsed
            frameCount = 0
            lastReportAt = now
            report = currentReport(0)
            onReport(report)
        }
    }

    fun currentReport(touches: Int): String {
        val base = report.substringBefore("\nFPS:")
        return "$base\nFPS: ${String.format(Locale.US, "%.1f", fps)}\nTouch events: $touches"
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val reason = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("OpenGL shader compile error: $reason")
        }
        return shader
    }
}
