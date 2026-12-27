# FCL upstream integration audit

Audit date: 2026-12-27

## Pinned upstream

- Repository: https://github.com/FCL-Team/FoldCraftLauncher
- Branch observed: `main`
- Audited commit: `07e0ebffcbf06a9c59e70a775ef411c75b5f8ecd`
- Upstream license: GPL-3.0; preserve the license, copyright notices, source offer/access, and all notices for bundled components when distributing a derivative build.
- The previous locally supplied FCL APK is not needed for this source-based audit. Its bytes are not available in this repository workspace, so no APK extraction is claimed.

## Relevant upstream modules

The upstream Gradle project includes:

- `:FCL` — Android application module (`com.tungsten.fcl`), not a drop-in Android library.
- `:Terracotta` — separate library module.
- `:ZipFileSystem` — separate library module.
- `:LWJGL` plus versioned modules `:LWJGL:lwjgl-3.3.3` and `:LWJGL:lwjgl-3.4.1`.

The FCL application module owns substantial Android resources, manifest declarations, runtime assets, JRE archives, JNI/CMake sources, and launcher activities/services. Its Gradle build also configures upstream signing files and optional API keys. NEXORA must not import or reuse upstream signing keys, credentials, or release configuration.

## Compatibility findings

| Area | NEXORA | FCL upstream | Finding |
|---|---|---|---|
| Android namespace/application ID | `dev.block.launcher` | `com.tungsten.fcl` | Keep NEXORA identity and manifest; do not replace app ID |
| min SDK | 26 | configured through version catalog | NEXORA baseline is compatible in principle; verify exact upstream resolved value |
| Java/Kotlin bytecode | Java 17 / Kotlin JVM 17 | Java 17 / Kotlin JVM 17 | Compatible at bytecode level |
| compile SDK | 36 | version-catalog controlled | Verify catalog value before importing modules |
| NDK | 27.3.13750724 | 27.0.12077973 | Potential toolchain mismatch; align/test explicitly |
| Native build | CMake 3.22.1, ARM64 | CMake path in FCL module, ABI split configurable | Native integration must be validated on ARM64 |
| repositories | Google + Maven Central | Google + Maven Central + JitPack | JitPack may be required by selected upstream modules |

FCL's application build enables core-library desugaring, view binding, BuildConfig, prefab, and custom asset filtering. It packages JRE archives and LWJGL/JNA native assets by ABI. Copying only Java/Kotlin sources would therefore not reproduce its runtime.

## Integration decision

1. Keep NEXORA's existing `:app`, application ID, UI, Bedrock features, versioning, and signing setup.
2. Pin the upstream source revision above; do not track a moving `main` branch in production builds.
3. Integrate and validate reusable modules separately, beginning with `:ZipFileSystem` and `:Terracotta`, after reviewing their individual build files and licenses.
4. Treat the FCL app module as an upstream reference/integration source, not as a second application module to merge blindly.
5. Bring in the LWJGL Android modules, JNI/CMake sources, native libraries, and JRE assets as a coordinated set. Do not claim Java launch support until the ARM64 runtime, GLFW/LWJGL bridge, renderer, input, and lifecycle are verified together.
6. Keep Microsoft authentication and account/session handling as an explicit separate integration task.
7. Add/update third-party notices for every imported component and preserve GPL-3.0 source availability for distributed derivative builds.

## Current release status

This audit is documentation only. It does not change the app binary and does not establish that Minecraft Java launches. NEXORA's existing Java version/download preparation remains distinct from a working in-game runtime.


## Build-system compatibility (verified from both repositories)

The NEXORA root build currently pins Android Gradle Plugin `8.10.1` and Kotlin Android plugin `2.0.21`. FCL currently pins AGP `8.13.2`, Kotlin `2.4.10`, KSP `2.3.12`, and Gradle wrapper `8.14.4`. FCL's version catalog sets compile SDK 35, min SDK 26, and target SDK 34. NEXORA uses compile SDK 36 and target SDK 35.

This is a material build-system split: directly including FCL's version catalog/plugins or importing its app module into NEXORA's current Gradle build is not a safe next step. A root plugin upgrade would affect the existing app and MobileGlues build, so it must be tested as a separate change first. NEXORA's NDK is 27.3.13750724 while FCL specifies 27.0.12077973; native modules must be validated against one selected NDK rather than silently mixing toolchains.

## Module-level decision

- `:ZipFileSystem` is an Android library module with namespace `com.sun.nio.zipfs`, min SDK 26, and Java 17. It is the smallest likely first source integration candidate, but it still needs package/API collision checks against Android's existing ZIP APIs and a build test.
- `:Terracotta` is an Android library module with namespace `net.burningtnt.terracotta`, min SDK 26, Java 17, AppCompat dependency, and its own JNI library directory. It is not a pure-Java drop-in; inspect native ABI contents and its AGPL-3.0 licensing implications before adding it.
- `:LWJGL` is a Java build that generates merged runtime JARs into the FCL app's assets tree. Version 3.3.3 is compiled for Java 8; version 3.4.1 is compiled for Java 17. Both have separate module JARs and native assets. The generated runtime assets are not available merely by adding the Java project dependency.
- `:FCL` is a complete Android application module with custom manifest/resources/JRE/JNI packaging and upstream signing configuration. It must not be included as a second application in NEXORA.

## Immediate implementation gate

Do not change NEXORA's root AGP/Kotlin/NDK versions or add FCL modules to `settings.gradle.kts` until a dedicated CI branch proves that the existing NEXORA app and MobileGlues still build with the upgraded toolchain. The first implementation PR should isolate the build-tool upgrade; the next should add one library module at a time. This avoids breaking the existing Bedrock launcher while the Java backend is being integrated.
