package dev.block.launcher

/**
 * Platform-neutral event model shared by the Android surface and the future GLFW bridge.
 * Coordinates are normalized so a renderer can apply its own framebuffer scaling.
 */
internal data class MinecraftInputEvent(
    val type: Type,
    val action: Action,
    val x: Float = 0f,
    val y: Float = 0f,
    val keyCode: Int = 0,
    val button: Int = -1,
    val scrollX: Float = 0f,
    val scrollY: Float = 0f
) {
    enum class Type { POINTER, KEY, MOUSE_BUTTON, SCROLL }
    enum class Action { DOWN, UP, MOVE, REPEAT }
}

/**
 * Converts Android input values into GLFW-compatible key/button values.
 * The consumer is supplied by the game bridge; this class does not fake a running game.
 */
internal class MinecraftInputRouter(
    private val emit: (MinecraftInputEvent) -> Unit
) {
    fun pointer(action: MinecraftInputEvent.Action, x: Float, y: Float, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        emit(
            MinecraftInputEvent(
                type = MinecraftInputEvent.Type.POINTER,
                action = action,
                x = (x / width).coerceIn(0f, 1f),
                y = (y / height).coerceIn(0f, 1f)
            )
        )
    }

    fun touch(action: MinecraftInputEvent.Action, x: Float, y: Float, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        pointer(action, x, y, width, height)
        if (action == MinecraftInputEvent.Action.DOWN || action == MinecraftInputEvent.Action.UP) {
            mouseButton(0, action == MinecraftInputEvent.Action.DOWN)
        }
    }

    fun key(androidKeyCode: Int, action: MinecraftInputEvent.Action) {
        val glfwKey = androidToGlfwKey(androidKeyCode) ?: return
        emit(MinecraftInputEvent(type = MinecraftInputEvent.Type.KEY, action = action, keyCode = glfwKey))
    }

    fun mouseButton(button: Int, pressed: Boolean) {
        if (button !in 0..7) return
        emit(
            MinecraftInputEvent(
                type = MinecraftInputEvent.Type.MOUSE_BUTTON,
                action = if (pressed) MinecraftInputEvent.Action.DOWN else MinecraftInputEvent.Action.UP,
                button = button
            )
        )
    }

    fun scroll(horizontal: Float, vertical: Float) {
        if (horizontal == 0f && vertical == 0f) return
        emit(
            MinecraftInputEvent(
                type = MinecraftInputEvent.Type.SCROLL,
                action = MinecraftInputEvent.Action.MOVE,
                scrollX = horizontal,
                scrollY = vertical
            )
        )
    }

    private fun androidToGlfwKey(keyCode: Int): Int? = when (keyCode) {
        in 29..54 -> 65 + (keyCode - 29)
        in 7..16 -> 48 + (keyCode - 7)
        62 -> 32
        55 -> 44
        56 -> 46
        66 -> 257
        61 -> 258
        67 -> 259
        124 -> 260
        112 -> 261
        111 -> 256
        92 -> 266
        93 -> 267
        122 -> 268
        123 -> 269
        115 -> 280
        116 -> 281
        143 -> 282
        120 -> 283
        121 -> 284
        68 -> 96
        69 -> 45
        70 -> 61
        71 -> 91
        72 -> 93
        73 -> 92
        74 -> 59
        75 -> 39
        76 -> 47
        19 -> 265
        20 -> 264
        21 -> 263
        22 -> 262
        59 -> 340
        60 -> 344
        113 -> 341
        114 -> 345
        57 -> 342
        58 -> 346
        117 -> 343
        118 -> 347
        82 -> 348
        160 -> 335
        161 -> 336
        162 -> 40
        163 -> 41
        in 131..142 -> 290 + (keyCode - 131)
        in 144..153 -> 320 + (keyCode - 144)
        158 -> 330
        154 -> 331
        155 -> 332
        156 -> 333
        157 -> 334
        else -> null
    }
}
