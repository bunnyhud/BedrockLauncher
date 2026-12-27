package dev.block.launcher

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * Owns an Android game surface and forwards lifecycle/input events to a native game bridge.
 * Rendering remains the responsibility of the eventual FCL/GLFW backend.
 */
internal class AndroidGameSurfaceHost(
    context: Context,
    private val listener: Listener
) : SurfaceView(context), SurfaceHolder.Callback {
    interface Listener {
        fun onSurfaceCreated(surface: Surface, width: Int, height: Int, generation: Int)
        fun onSurfaceResized(surface: Surface, width: Int, height: Int, generation: Int)
        fun onSurfaceDestroyed(generation: Int)
        fun onInput(event: MinecraftInputEvent)
    }

    private var generation = 0
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private val inputRouter = MinecraftInputRouter(listener::onInput)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        generation++
        surfaceWidth = width.coerceAtLeast(0)
        surfaceHeight = height.coerceAtLeast(0)
        if (holder.surface.isValid) {
            listener.onSurfaceCreated(holder.surface, surfaceWidth, surfaceHeight, generation)
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(0)
        surfaceHeight = height.coerceAtLeast(0)
        if (holder.surface.isValid) {
            listener.onSurfaceResized(holder.surface, surfaceWidth, surfaceHeight, generation)
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        listener.onSurfaceDestroyed(generation)
        surfaceWidth = 0
        surfaceHeight = 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        requestFocus()
        val action = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> MinecraftInputEvent.Action.DOWN
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> MinecraftInputEvent.Action.UP
            MotionEvent.ACTION_MOVE -> MinecraftInputEvent.Action.MOVE
            else -> return true
        }
        val pointerIndex = if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
            event.actionMasked == MotionEvent.ACTION_POINTER_UP) event.actionIndex else 0
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
            event.actionMasked == MotionEvent.ACTION_POINTER_UP) {
            inputRouter.pointer(
                MinecraftInputEvent.Action.MOVE,
                event.getX(pointerIndex),
                event.getY(pointerIndex),
                surfaceWidth,
                surfaceHeight
            )
        } else {
            inputRouter.touch(
                action,
                event.getX(pointerIndex),
                event.getY(pointerIndex),
                surfaceWidth,
                surfaceHeight
            )
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        inputRouter.key(keyCode, if (event.repeatCount > 0) MinecraftInputEvent.Action.REPEAT else MinecraftInputEvent.Action.DOWN)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        inputRouter.key(keyCode, MinecraftInputEvent.Action.UP)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) {
            if (event.action == MotionEvent.ACTION_SCROLL) {
                inputRouter.scroll(
                    event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                )
                return true
            }
            if (event.action == MotionEvent.ACTION_HOVER_MOVE || event.action == MotionEvent.ACTION_MOVE) {
                inputRouter.pointer(MinecraftInputEvent.Action.MOVE, event.x, event.y, surfaceWidth, surfaceHeight)
                return true
            }
        }
        if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE) &&
            (event.action == MotionEvent.ACTION_BUTTON_PRESS || event.action == MotionEvent.ACTION_BUTTON_RELEASE)) {
            val button = when (event.actionButton) {
                MotionEvent.BUTTON_PRIMARY -> 0
                MotionEvent.BUTTON_SECONDARY -> 1
                MotionEvent.BUTTON_TERTIARY -> 2
                else -> -1
            }
            if (button >= 0) inputRouter.mouseButton(button, event.action == MotionEvent.ACTION_BUTTON_PRESS)
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}
