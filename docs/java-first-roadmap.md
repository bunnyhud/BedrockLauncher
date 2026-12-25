# NEXORA BEDROCK — JAVA FIRST roadmap

**Priority decision (2026-12-25):** Java Edition is the primary release target. Bedrock embedding and secondary launcher features are deferred until after a playable Java release.

## Release goal

Deliver a tested Android ARM64 launcher that can install an official Minecraft Java version, authenticate the player with Microsoft, launch the game through an Android-compatible JVM and graphics/input backend, and connect to multiplayer servers where the account and server permit it.

A version is not considered playable merely because files download, a launch plan is generated, native symbols resolve, or a JVM smoke test succeeds.

## Current verified foundation

- Official Mojang release/snapshot manifest and client/library/asset installation.
- SHA-1 verification of downloaded Mojang files.
- Android ARM64 OpenJDK runtime import and bundled runtimes.
- Runtime checks for `bin/java`, `libjli.so`, and `libjvm.so`.
- Java launch-plan generation with version arguments and classpath.
- MobileGlues native library and Android graphics/Surface smoke-test activities.
- Isolated JNI/JLI diagnostic probes.

## Remaining Java milestones

1. **Runtime host:** create and destroy a JVM reliably in a dedicated native worker, with verified linker dependency loading and diagnostics on supported Android versions.
2. **Game bootstrap:** invoke the Minecraft main class with the resolved classpath and arguments; handle output, cancellation, process lifecycle, and crashes.
3. **Graphics backend:** integrate an Android-compatible LWJGL/GLFW layer with MobileGlues/EGL and a real Android Surface.
4. **Input and audio:** map touchscreen, keyboard, mouse, controller, and audio to the game backend.
5. **Authentication:** implement the supported Microsoft account flow and token lifecycle. No cracked/offline authentication bypass.
6. **Compatibility:** test selected vanilla versions first, then loader/mod support only where proven.
7. **Multiplayer and release QA:** verify normal server connectivity, stability, thermal/memory behavior, and device compatibility; publish only after end-to-end tests.

## Deferred until after Java

- Embedded Bedrock launch. Feasibility is unconfirmed and must be researched; the official Android Bedrock app currently launches as a separate application.
- Combined Java/Bedrock switching and remaining Bedrock-specific enhancements.

## Release gates

- CI build succeeds and APK artifact is available.
- On-device JVM creation and teardown pass on real ARM64 devices.
- At least one supported Minecraft Java version reaches the title screen and is playable.
- Microsoft sign-in works through the supported flow.
- Multiplayer connection is verified with a legitimate account.
- APK size and licensing/third-party notices are checked.

**Schedule:** no fixed delivery date is promised until the JVM, graphics, and authentication milestones have been demonstrated on-device. The immediate objective is a working Java prototype; a stable public release follows testing, not a calendar estimate.
