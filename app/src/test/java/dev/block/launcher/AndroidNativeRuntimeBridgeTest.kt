package dev.block.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidNativeRuntimeBridgeTest {
    @Test
    fun acceptsSafeEnvironmentNames() {
        assertTrue(NativeRuntimeRequest.isValidEnvironmentName("JAVA_HOME"))
        assertTrue(NativeRuntimeRequest.isValidEnvironmentName("_NEXORA2"))
    }

    @Test
    fun rejectsUnsafeEnvironmentNames() {
        assertFalse(NativeRuntimeRequest.isValidEnvironmentName(""))
        assertFalse(NativeRuntimeRequest.isValidEnvironmentName("LD-LIBRARY-PATH"))
        assertFalse(NativeRuntimeRequest.isValidEnvironmentName("1INVALID"))
        assertFalse(NativeRuntimeRequest.isValidEnvironmentName("HOME=value"))
    }

    @Test
    fun rejectsNullBytesAndOversizedEnvironmentValues() {
        assertTrue(NativeRuntimeRequest.isValidEnvironmentValue("/data/user/0/app"))
        assertFalse(NativeRuntimeRequest.isValidEnvironmentValue("bad\u0000value"))
        assertFalse(NativeRuntimeRequest.isValidEnvironmentValue("x".repeat(32769)))
    }
}
