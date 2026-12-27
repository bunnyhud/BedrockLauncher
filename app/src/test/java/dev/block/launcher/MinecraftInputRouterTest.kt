package dev.block.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinecraftInputRouterTest {
    @Test
    fun pointerCoordinatesAreNormalizedAndClamped() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        router.pointer(MinecraftInputEvent.Action.MOVE, 150f, -10f, 100, 100)

        assertEquals(1f, events.single().x)
        assertEquals(0f, events.single().y)
    }

    @Test
    fun androidKeysMapToGlfwKeys() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        router.key(29, MinecraftInputEvent.Action.DOWN)
        router.key(111, MinecraftInputEvent.Action.UP)
        router.key(19, MinecraftInputEvent.Action.DOWN)

        assertEquals(listOf(65, 256, 265), events.map { it.keyCode })
    }

    @Test
    fun punctuationAndNavigationKeysMapToGlfw() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        listOf(55, 56, 69, 70, 71, 72, 92, 93, 122, 123, 124, 115, 120, 121)
            .forEach { router.key(it, MinecraftInputEvent.Action.DOWN) }

        assertEquals(
            listOf(44, 46, 45, 61, 91, 93, 266, 267, 268, 269, 260, 280, 283, 284),
            events.map { it.keyCode }
        )
    }

    @Test
    fun rightModifiersMetaAndKeypadKeysMapToGlfw() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        listOf(59, 60, 113, 114, 57, 58, 117, 118, 82, 160, 161, 162, 163)
            .forEach { router.key(it, MinecraftInputEvent.Action.DOWN) }

        assertEquals(
            listOf(340, 344, 341, 345, 342, 346, 343, 347, 348, 335, 336, 40, 41),
            events.map { it.keyCode }
        )
    }

    @Test
    fun touchscreenTapProducesPointerAndLeftMouseEvents() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        router.touch(MinecraftInputEvent.Action.DOWN, 50f, 25f, 100, 100)
        router.touch(MinecraftInputEvent.Action.UP, 50f, 25f, 100, 100)

        assertEquals(
            listOf(
                MinecraftInputEvent.Type.POINTER,
                MinecraftInputEvent.Type.MOUSE_BUTTON,
                MinecraftInputEvent.Type.POINTER,
                MinecraftInputEvent.Type.MOUSE_BUTTON
            ),
            events.map { it.type }
        )
        assertEquals(listOf(0, 0), events.filter {
            it.type == MinecraftInputEvent.Type.MOUSE_BUTTON
        }.map { it.button })
        assertEquals(
            listOf(MinecraftInputEvent.Action.DOWN, MinecraftInputEvent.Action.UP),
            events.filter { it.type == MinecraftInputEvent.Type.MOUSE_BUTTON }.map { it.action }
        )
    }

    @Test
    fun unsupportedKeysAndInvalidMouseButtonsAreIgnored() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        router.key(999, MinecraftInputEvent.Action.DOWN)
        router.mouseButton(9, true)

        assertTrue(events.isEmpty())
    }

    @Test
    fun mouseButtonsAndScrollAreForwarded() {
        val events = mutableListOf<MinecraftInputEvent>()
        val router = MinecraftInputRouter(events::add)

        router.mouseButton(1, true)
        router.scroll(0.5f, -1f)

        assertEquals(MinecraftInputEvent.Action.DOWN, events[0].action)
        assertEquals(1, events[0].button)
        assertEquals(-1f, events[1].scrollY)
    }
}
