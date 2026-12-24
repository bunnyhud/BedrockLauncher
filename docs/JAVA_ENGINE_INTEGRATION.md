# NEXORA Java Engine Integration

Status: engineering plan and compatibility baseline. This document does **not** claim that Java Edition can launch yet.

## Goal

Integrate a real Android Java Edition runtime into NEXORA while keeping the existing Bedrock tools. The APK size target is approximately 50–70 MB for a device-specific ARM64 build, but the target must never be met by omitting required runtime pieces or padding the APK.

## Upstream architecture reviewed

FCL is GPL-3.0 and is built around several substantial components:

- FCL / HMCL-derived launcher core: version metadata, downloads, libraries, assets, profiles and mod-loader installation.
- Amethyst-Android (PojavLauncher-derived backend): JVM process startup, Android input/window integration and rendering.
- LWJGL Android adaptations and ABI-specific native libraries.
- Java runtime archives, filtered by CPU architecture.
- ZipFileSystem, native/JNI code and supporting modules.

The upstream project is multi-module and uses an Android NDK/CMake build. Its application module also filters JRE and native assets by ABI. Copying a few LWJGL JARs into the current app would not provide a working Java launcher.

## License and attribution

NEXORA's repository is already distributed under GPL-3.0. Any code derived from FCL or its GPL-3.0 dependencies must retain copyright and license notices, identify modifications, and be distributed with the corresponding source and build scripts as required by GPL-3.0. Each bundled dependency still needs its own license review; GPL compatibility does not erase third-party notices.

No FCL APK binaries or proprietary signing material are copied by this integration plan. The uploaded FCL APK is used only as a reference for feature and asset inventory.

## Integration phases

1. **Foundation and provenance**
   - Pin an upstream FCL source revision.
   - Record licenses for FCL, Amethyst-Android, LWJGL adaptations, runtime builds and native dependencies.
   - Identify the smallest source/module boundary that can be built and tested independently.

2. **Runtime and native backend**
   - Integrate the Android JVM startup/backend and its JNI bridge.
   - Build for ARM64 first; keep ABI-specific native libraries out of other ABI packages.
   - Install a compatible Java runtime into app-private storage and verify its archive/hash before use.
   - Do not bundle all Java versions or all ABIs in the first mobile APK.

3. **Minecraft version pipeline**
   - Resolve official version manifests, libraries, assets and client JARs.
   - Add account/session handling and a launch command builder.
   - Add loader installation only after vanilla launch is stable.

4. **NEXORA UI and Bedrock coexistence**
   - Connect the engine to NEXORA's existing Java profiles and catalog.
   - Keep Bedrock import/catalog/launch flows isolated and regression-tested.
   - Add touch controls and renderer selection after a basic vanilla launch succeeds.

5. **Release gates**
   - Build and install on a real ARM64 Android device.
   - Launch a vanilla Java version and capture logs/exit status.
   - Verify runtime extraction, storage permissions, graphics initialization and clean shutdown.
   - Publish matching source, notices and reproducible build instructions.
   - Report actual APK and downloaded-runtime sizes separately.

## Current limitations

The current NEXORA app has Java Modrinth browsing and local profile/archive management, but it does not yet include a JVM launcher backend, bundled/downloadable Java runtime manager, Minecraft Java library resolver, or working Java launch flow. These are required before the Java tab can honestly be described as playable.

## Size policy

The APK size is an outcome of the selected ABI, runtime packaging and native dependencies. The initial target is a single-ABI ARM64 package with runtime delivery separated where practical. A universal APK may be substantially larger. No empty assets, fake libraries or meaningless padding are permitted.
