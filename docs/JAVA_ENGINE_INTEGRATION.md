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

## Implemented in this branch

- Added an app-private Android JRE import manager for `.tar.xz` archives.
- The importer reads OpenJDK `release` metadata, checks the runtime CPU architecture against the device ABI, requires `release` and `bin/java`, and extracts into `files/java_runtimes`.
- Extraction rejects absolute paths and traversal, checks relative symlink targets remain inside the runtime directory, enforces a 1 GiB unpacked-size ceiling and a 100,000-entry ceiling, and restores executable bits from archive metadata.
- Runtime replacement is transactional: an existing installation is moved aside and restored if the new runtime cannot be installed.
- Added a Java tab panel to import, list and remove installed runtimes.
- Added a persistent Java settings page for graphics preferences, memory allocation and custom JVM arguments. These values are stored but are not yet applied to a running game.
- Added a reader for Mojang’s official version manifest, listing Release and Snapshot entries and fetching per-version metadata from `piston-meta.mojang.com`.
- Added a client JAR downloader for selected versions. It accepts only HTTPS downloads from Mojang’s client-file hosts, checks the expected byte length and SHA-1 from version metadata, writes to a temporary file, and only then installs `client.jar` into app-private storage. A failed/incomplete download is discarded.
- Added staged downloads for applicable version library artifacts, the asset index, and the asset object store. Existing files are reused only after SHA-1 and size verification; partial files are discarded. Download URLs are restricted to HTTPS host allowlists, redirects are checked, and asset/library counts and total asset size are bounded. Library OS/architecture rules are evaluated for the current ABI; feature-gated artifacts are conservatively skipped until launcher feature flags are implemented.
- The selected version is saved and the client JAR, applicable library artifacts, asset index, and asset objects can be downloaded and verified. Native classifier extraction, authentication and actual JVM launch are still not implemented.
- Added Commons Compress and XZ support, and enabled pull-request APK builds in GitHub Actions.

This is a runtime-management foundation only; it does not yet execute the imported JVM or launch Minecraft.

## Upstream references reviewed

- FCL source: https://github.com/FCL-Team/FoldCraftLauncher
- FCL architecture: https://fcl-team.github.io/en/docs/dev/overview
- Android JVM backend: https://github.com/AngelAuraMC/Amethyst-Android
- Android OpenJDK build project: https://github.com/FCL-Team/Android-OpenJDK-Build
- LWJGL Android adaptations: https://github.com/FCL-Team/lwjgl3

FCL documents HMCL-derived launcher logic, Amethyst-Android for JVM startup/rendering, Android OpenJDK runtimes, and LWJGL/native modules as separate required pieces. Its current Gradle build includes `:FCL`, `:Terracotta`, `:ZipFileSystem`, and versioned `:LWJGL:lwjgl-3.3.3` / `:LWJGL:lwjgl-3.4.1` modules. The app module builds JNI through CMake and pins NDK `27.0.12077973`; ABI filtering also applies to JRE assets and native libraries. Its upstream build script contains FCL-specific signing configuration and app identity, so NEXORA must not import those signing files or reuse its package identity. NEXORA has not copied or linked these upstream modules into its application yet.

## Integration phases

1. **Foundation and provenance**
   - Pin an upstream FCL source revision.
   - Record licenses for FCL, Amethyst-Android, LWJGL adaptations, runtime builds and native dependencies.
   - Identify the smallest source/module boundary that can be built and tested independently.

2. **Runtime and native backend**
   - [x] Import a compatible Android JRE archive into app-private storage and verify its metadata/ABI.
   - [ ] Integrate the Android JVM startup/backend and its JNI bridge, initially as a separately reviewed module boundary rather than copying FCL's entire Android app module.
   - [ ] Reconcile upstream Gradle modules, CMake/NDK requirements, package namespaces, manifest providers and app resources with NEXORA's existing app.
   - [ ] Build for ARM64 first; keep ABI-specific native libraries out of other ABI packages.
   - [ ] Add archive checksum/signature verification against trusted release metadata.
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

The current NEXORA app has Java Modrinth browsing, local profile/archive management, and an Android JRE archive importer. It does not yet include a JVM launcher backend, Minecraft Java library resolver, account/session launch pipeline, or working Java launch flow. These are required before the Java tab can honestly be described as playable.

## Size policy

The APK size is an outcome of the selected ABI, runtime packaging and native dependencies. The initial target is a single-ABI ARM64 package with runtime delivery separated where practical. A universal APK may be substantially larger. No empty assets, fake libraries or meaningless padding are permitted.
