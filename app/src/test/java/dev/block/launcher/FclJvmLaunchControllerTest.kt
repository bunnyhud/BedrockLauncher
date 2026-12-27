package dev.block.launcher

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FclJvmLaunchControllerTest {
    @Test
    fun rejectsEmptyArguments() {
        assertNotNull(FclJvmLaunchController.validateArguments(emptyArray()))
    }

    @Test
    fun rejectsArgumentsContainingNullCharacters() {
        assertNotNull(FclJvmLaunchController.validateArguments(arrayOf("Main", "bad\\u0000arg")))
    }

    @Test
    fun acceptsNonEmptyValidArguments() {
        assertNull(FclJvmLaunchController.validateArguments(arrayOf("Main", "--version")))
    }
}
