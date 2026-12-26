# Java engine integration decision

**Decision:** stop expanding diagnostic-only JVM/GL tests as if they were a game runtime. The next Java milestone is to integrate a proven Android Java Edition runtime architecture while preserving NEXORA's launcher UI, version manager, Bedrock tools, and project identity.

## What the current project already provides

- Official Mojang version manifest, client/library/assets downloads, and SHA-1 checks.
- Android ARM64 OpenJDK runtime management.
- Mojang launch argument and classpath preparation.
- MobileGlues as an OpenGL ES implementation.
- Android Surface, EGL, keyboard, and pointer smoke tests.

These pieces are useful, but they are not enough to launch the game.

## The missing engine layer

MobileGlues translates desktop OpenGL usage to OpenGL ES. It is not a complete Java game runtime and does not provide the whole GLFW/LWJGL, Java VM bootstrap, native-library loading, AWT compatibility, or game lifecycle.

A real Android Java launcher also needs to:
1. Load a compatible HotSpot runtime through the Android native linker.
2. Initialize the JVM with Android-specific library paths and class-loader handling.
3. Build the runtime classpath and version-specific JVM/game arguments.
4. Initialize a supported GLFW/SDL window and input backend on Android.
5. Connect the renderer to the Android surface and MobileGlues.
6. Route logs, crash reports, exit handling, keyboard, pointer, touch, and audio.
7. Authenticate through the supported Microsoft account flow.

The current `JvmProbeActivity` is a diagnostic only. Its successful `JNI_CreateJavaVM` smoke call does not prove that the Minecraft main class can load or render.

## Evaluated upstream implementation

[MojoLauncher](https://github.com/MojoLauncher/MojoLauncher) is an actively maintained Android Minecraft Java launcher based on PojavLauncher. Its public `v3_openjdk` branch contains an end-to-end architecture worth integrating rather than recreating blindly:

- `GameRunner`: game version, renderer, runtime, native paths, and launch arguments.
- `JavaRunner`: JVM argument preparation and native JVM startup.
- `jre_launcher`: HotSpot loading, JVM initialization, class-loader hooks, and main-class invocation.
- GLFW and SDL JNI modules.
- Renderer implementations and Android window/input integration.
- Runtime and compatibility support.

Upstream project: https://github.com/MojoLauncher/MojoLauncher/tree/v3_openjdk

MojoLauncher is licensed under **LGPL-3.0**. Any source integration must preserve the license, copyright notices, source availability obligations, and the licenses of its submodules and bundled dependencies. Do not copy upstream files without carrying their notices.

## Integration sequence

1. Pin and audit the upstream revision, submodules, build requirements, and third-party notices.
2. Build the upstream engine modules in CI for Android ARM64 without changing NEXORA's application ID or launcher UI.
3. Add a narrow NEXORA adapter between the existing installed-version/profile data and the engine's runtime/game-runner APIs.
4. Reuse NEXORA's official Mojang downloads only after verifying metadata, native classifiers, assets, and classpath compatibility with the engine.
5. Add a supported Microsoft sign-in flow; never substitute cracked/offline authentication.
6. Launch one clean vanilla version on a real ARM64 Android device and capture the full startup log.
7. Only after reaching the title screen, add touch controls, audio, settings, and broader version/mod compatibility.

## Release gate

A Java release is not complete until a real device reaches the Minecraft title screen and accepts input. A successful Gradle build, runtime probe, JLI probe, EGL test, or generated launch plan is not a substitute.

APK size is not a release target. Prefer a working, tested build over artificial size thresholds or filler assets.
