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
        in 7..16 -> if (keyCode == 7) 48 else 48 + (keyCode - 7)
        62 -> 32
        66 -> 257
        61 -> 258
        67 -> 259
        112 -> 261
        111 -> 256
        19 -> 265
        20 -> 264
        21 -> 263
        22 -> 262
        59, 60 -> 340
        113, 114 -> 341
        57, 58 -> 342
        68 -> 290
        69 -> 291
        70 -> 292
        71 -> 293
        72 -> 294
        73 -> 295
        74 -> 296
        75 -> 297
        76 -> 298
        77 -> 299
        78 -> 300
        79 -> 301
        80 -> 302
        81 -> 303
        82 -> 304
        83 -> 305
        84 -> 306
        85 -> 307
        86 -> 308
        87 -> 309
        88 -> 310
        89 -> 311
        90 -> 312
        92 -> 313
        93 -> 314
        94 -> 315
        96 -> 320
        97 -> 321
        98 -> 322
        99 -> 323
        100 -> 324
        101 -> 325
        102 -> 326
        103 -> 327
        104 -> 328
        105 -> 329
        106 -> 330
        107 -> 331
        108 -> 332
        109 -> 333
        110 -> 334
        else -> null
    }
}
