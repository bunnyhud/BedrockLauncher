# FCL Android runtime component map

Pinned upstream: `FCL-Team/FoldCraftLauncher`
Audited revision: `07e0ebffcbf06a9c59e70a775ef411c75b5f8ecd`
Audited file: `FCL/build.gradle.kts`

## Native/runtime packages present upstream

| Package | Approx. upstream file size | Integration role |
|---|---:|---|
| MobileGlues | 8.3 MB | OpenGL ES compatibility backend |
| NG-GL4ES | 9.3 MB | GL4ES rendering backend |
| SDL | 4.1 MB | Native window/input/audio support |
| SimpleFPEWrapper | 8.6 MB | Floating-point compatibility wrapper |
| kopper-zink | 15.2 MB | Vulkan/Zink graphics path |
| LWJGL 3.3.3 natives | 15.5 MB | LWJGL native runtime |
| LWJGL 3.4.1 natives | 16.3 MB | LWJGL native runtime |
| OpenAL Soft | 3.5 MB | Audio backend |
| SPIRV-Cross natives | 30.3 MB | Shader translation support |

These are upstream repository file sizes, not expected NEXORA APK size contributions. The AARs can contain multiple ABIs and assets; NEXORA must inspect their contents and package only the required ARM64 native files/assets. Do not copy all AARs blindly.

## Build integration requirements verified in FCL

- FCL uses Java 17 bytecode and core-library desugaring.
- Native packaging uses legacy JNI library packaging and resolves duplicate `libbytehook.so` with a pick-first rule.
- CMake project: `FCL/src/main/jni/CMakeLists.txt`.
- NDK pinned by FCL: `27.0.12077973`.
- JRE assets are architecture-filtered at build time.
- LWJGL and JNA native assets are stored under the app assets runtime tree and require a second ABI filtering step after asset merge.
- FCL's application module creates signing configurations referencing upstream keystore files and reads optional API keys from environment/local properties.

## NEXORA integration decision

NEXORA currently uses NDK `27.3.13750724`, its own MobileGlues project, and ARM64-only packaging. The FCL AAR inventory overlaps with NEXORA's existing graphics layer. Integrating a second copy of MobileGlues or several graphics backends before testing would increase APK size and create duplicate native symbols/libraries.

Recommended sequence:

1. Import only the minimum LWJGL Java/native runtime required for the selected Minecraft version.
2. Select one Android window/input bridge and connect it to NEXORA's existing activity lifecycle.
3. Reuse NEXORA's current graphics backend initially; add alternate FCL graphics backends only behind an explicit renderer selection.
4. Add OpenAL only when audio initialization and shutdown are wired to the game lifecycle.
5. Keep all packaging ARM64-only and add APK inspection checks for required native libraries/assets.
6. Never import FCL signing configurations, keystores, API secrets, or upstream release settings.

## NEXORA readiness code added
- The Java Runtime page now exposes **ПРОВЕРИТЬ FCL + LWJGL**. It shows missing bridge libraries, linker failures, LWJGL native-file count, and selected Runtime readiness without attempting a game launch.
- Unit tests cover missing bridge files, all-libraries-loaded, and partial linker failure cases. The probe callback is injected so tests do not need to load Android JNI.


- `AndroidNativeWindowBridge.nativeProbeSharedLibrary(path)` now asks Android's linker to load a candidate shared library with `RTLD_NOW | RTLD_LOCAL`, then closes the handle. It reports linker errors instead of assuming that a file's presence means it is usable.
- `FclRuntimeInspector` checks the three FCL bridge libraries documented above (`libfcl.so`, `libpojavexec_awt.so`, `libpojavexec.so`), enumerates LWJGL native files for the selected ABI directory, and reuses the ARM64 Java runtime inspector.
- The readiness report is deliberately named `readyForBridgeIntegration`; it does not claim that FCL is integrated or that Minecraft can launch. FCL still needs its native source/build, Java-side bridge classes, renderer/window lifecycle, and input routing.

## Status

This is a source audit and staged readiness implementation, not a runtime integration. No FCL AAR or FCL JVM host has been copied into NEXORA yet. A successful Android build after adding an AAR would still not prove Minecraft Java launch; the release gate remains reaching the Minecraft title screen on a real ARM64 Android device with working touch/input.
