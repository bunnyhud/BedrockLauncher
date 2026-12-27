package dev.block.launcher

/**
 * Bounded JNI event transport shared by the Android input host and a future
 * GLFW game-thread adapter. Draining here validates transport, not Minecraft input.
 */
internal class MinecraftNativeInputQueue {
    companion object {
        init {
            System.loadLibrary("nexora_window")
        }
    }

    private external fun nativePushEvent(
        type: Int,
        action: Int,
        x: Float,
        y: Float,
        keyCode: Int,
        button: Int,
        scrollX: Float,
        scrollY: Float
    )

    private external fun nativeDrainEvents(): FloatArray
    external fun nativePendingEventCount(): Int

    fun enqueue(event: MinecraftInputEvent) {
        nativePushEvent(
            event.type.ordinal,
            event.action.ordinal,
            event.x,
            event.y,
            event.keyCode,
            event.button,
            event.scrollX,
            event.scrollY
        )
    }

    fun drain(): List<MinecraftInputEvent> {
        val values = nativeDrainEvents()
        if (values.isEmpty() || values.size % EVENT_WIDTH != 0) return emptyList()
        return values.asList().chunked(EVENT_WIDTH).mapNotNull { fields ->
            val type = MinecraftInputEvent.Type.entries.getOrNull(fields[0].toInt()) ?: return@mapNotNull null
            val action = MinecraftInputEvent.Action.entries.getOrNull(fields[1].toInt()) ?: return@mapNotNull null
            MinecraftInputEvent(
                type = type,
                action = action,
                x = fields[2],
                y = fields[3],
                keyCode = fields[4].toInt(),
                button = fields[5].toInt(),
                scrollX = fields[6],
                scrollY = fields[7]
            )
        }
    }

    private companion object Constants {
        const val EVENT_WIDTH = 8
    }
}
