package com.oracle.dalvik;

/**
 * Entry point exported by FCL's native pojavexec library.
 *
 * The native implementation must be packaged before launchJVM can be called.
 */
public final class VMLauncher {
    private VMLauncher() {
    }

    public static native int launchJVM(String[] args);
}
