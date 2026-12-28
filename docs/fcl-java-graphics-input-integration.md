# FCL Java launch, graphics, and input integration

This document records the concrete upstream integration points discovered in
FCL-Team/FoldCraftLauncher at revision
`07e0ebffcbf06a9c59e70a775ef411c75b5f8ecd`.

## Stage 4 — launch the game JVM

The existing NEXORA `JvmProbeActivity` is a diagnostic only. It must not be
used as the Minecraft launch path. FCL's launch path is:

1. Build a complete Java argument vector from the selected Minecraft version,
   libraries, assets, natives, classpath, main class, and game arguments.
2. Prepare a launch configuration containing the Java runtime root, game
   working directory, renderer selection, and the complete argument vector.
3. Prepare the native environment and library search path before starting the
   VM. FCL's `FCLauncher` performs runtime library discovery, renderer setup,
   working-directory changes, and launch-argument rebasing.
4. Initialize the FCL JNI bridge and its hooks.
5. Call `com.oracle.dalvik.VMLauncher.launchJVM(String[])`. This enters
   `JLI_Launch` from native code in the Android process; it is not equivalent
   to starting a second Android process or calling `JNI_CreateJavaVM` as a
   disposable probe.
6. Deliver logs and the final exit code to the launcher UI.

Required upstream files include:

- `FCL/src/main/java/com/tungsten/fclauncher/FCLauncher.java`
- `FCL/src/main/java/com/tungsten/fclauncher/FCLConfig.kt`
- `FCL/src/main/java/com/tungsten/fclauncher/bridge/FCLBridge.java`
- `FCL/src/main/java/com/oracle/dalvik/VMLauncher.java`
- `FCL/src/main/jni/jre_launcher.c`
- The native `fcl`, `pojavexec`, and `pojavexec_awt` components and their
  matching headers/build configuration.

**Current adapter:** `FclJvmLaunchController` validates the argument vector,
checks for the three required FCL bridge libraries in the APK native library
directory, loads them in dependency order, and calls `VMLauncher.launchJVM`.
It deliberately returns a clear not-ready result while those `.so` files are
missing. This is only the guarded JNI handoff; it does not yet prepare the full
`FCLauncher` environment or Minecraft arguments.

**Integration gate:** do not call stage 4 complete until the native FCL launcher
and its dependencies are built for the target ABI, loaded in the app, and a
real Minecraft launch reaches the game's main class. A JLI `-version` test is
not sufficient.

## Stage 6 — graphics surface

The new `AndroidGameSurfaceHost` owns the Android surface lifecycle and reports
creation, resize, and destruction with a generation counter. The new
`AndroidGameSurfaceHostTestActivity` consumes that host, acquires/releases an
`ANativeWindow`, and runs an EGL/OpenGL ES 2.0 graphics smoke test on a worker thread. The test compiles
and links a vertex/fragment shader, draws a triangle, swaps the frame, and
reports EGL/GL version plus GPU vendor/renderer. It is reachable from the Java
catalog. This validates shader compilation and the Android surface-to-EGL
render path, but it does not provide GLFW, GL4ES, Zink, SDL, or Minecraft rendering.

## Stage 7 — input

The new `MinecraftInputRouter` normalizes pointer coordinates and translates
common Android keyboard, mouse-button, scroll, and touchscreen events to
GLFW-compatible values. Touchscreen taps now generate pointer coordinates plus
left-mouse press/release events; secondary pointer transitions do not create
spurious clicks. The next adapter must forward these events through the actual FCL
input bridge / GLFW callback queue. A bounded native JNI queue now accepts the translated event fields and supports
thread-safe draining (up to 2,048 pending events; oldest events are discarded
when full). The surface-host test screen performs an enqueue/drain round trip and
reports how many events crossed JNI. This validates native transport only: the
test screen drains the queue itself, and no GLFW callback queue or in-game
controls are connected yet.

## Safety and compatibility constraints

- Keep the launcher UI responsive; FCL starts the JVM on a dedicated worker.
- Do not start a second HotSpot VM in a process that already owns one.
- Tie native surface ownership to the Android surface generation and release
  native references on destruction.
- Do not load arbitrary native libraries from untrusted paths.
- Keep the upstream FCL license and copyright notices with any imported code.
- Keep Bedrock functionality and existing launcher navigation unchanged.

## Stage 4 — native process preparation groundwork

`AndroidNativeRuntimeBridge` now exposes three process-level operations needed by an FCL-style launch worker:

- Set a validated environment variable (`JAVA_HOME`, `LD_LIBRARY_PATH`, `HOME`, `TMPDIR`, and renderer variables).
- Change the process working directory to an existing absolute directory.
- Load an absolute `.so` with `RTLD_NOW | RTLD_GLOBAL` and retain its handle for the process lifetime, avoiding premature unload while JVM/LWJGL may still reference symbols.

The Kotlin wrapper validates names, values, directories, and library files before crossing JNI; native code repeats critical checks. These are low-level primitives only. They are not yet wired to `FCLauncher`, do not configure a renderer, and do not make Minecraft launchable by themselves.


## Runtime process preparation

`FclRuntimeEnvironment` now builds a bounded, deterministic process environment
from a validated `JavaLaunchPlan`: `JAVA_HOME`, `HOME`, `TMPDIR`, `PATH`,
and `LD_LIBRARY_PATH`. It includes the selected runtime's JLI/JVM directories,
the app's native library directory, the selected LWJGL native directory, and
the extracted Minecraft natives directory. It verifies all directories before
changing process state, applies the environment through the JNI bridge, and
changes to the Minecraft working directory last. Unit tests cover successful
preparation and missing native-directory rejection.

This is still a preparation primitive, not a launch integration: the app must
call it on a dedicated worker after installation and before the FCL JVM handoff.
It does not provide missing FCL binaries, renderer initialization, authentication,
or a successful Minecraft launch.
