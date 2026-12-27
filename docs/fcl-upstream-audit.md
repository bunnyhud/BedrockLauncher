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
