# FCL integration decision

**Decision:** use Fold Craft Launcher (FCL) as the Java Edition implementation source instead of building a JVM/game engine from scratch. Preserve NEXORA's launcher identity, navigation, Bedrock tools, and existing project-specific features.

## Upstream source

- Project: https://github.com/FCL-Team/FoldCraftLauncher
- License: GPL-3.0
- Main Android module: `FCL`
- Supporting modules: `LWJGL`, `Terracotta`, and `ZipFileSystem`
- The project uses HMCL-derived launcher core functionality and an Amethyst-Android game backend.

FCL is a complete Android Java Edition launcher architecture, not just a runtime archive. Its source includes version management, JVM startup, rendering/window integration, controls, resource management, and mod-loader support.

## Required license handling

FCL is GPL-3.0. Before integrating its code, retain copyright and license notices, include the GPL license and corresponding source, document modifications, and review every submodule and bundled dependency license. A combined derivative distribution may require NEXORA's distributed source to comply with GPL-3.0. Do not copy official signing keys, private credentials, or release secrets from upstream.

## NEXORA integration strategy

1. Pin a specific FCL commit and record its submodule revisions.
2. Audit Gradle plugins, SDK/NDK versions, native libraries, ABI filters, assets, and dependency licenses.
3. Build the upstream FCL modules independently in CI for ARM64 before changing NEXORA's app.
4. Identify the smallest safe integration boundary: prefer using FCL's Java launch/runtime/backend modules behind a NEXORA adapter rather than replacing the NEXORA application shell.
5. Connect NEXORA's version/profile screens to FCL's game installation and launch APIs.
6. Keep Bedrock functionality and existing NEXORA UI intact.
7. Build and test a vanilla Java profile on a real ARM64 Android device. A successful CI build alone is not proof of game launch.
8. Add broader mod-loader, controls, shader, and account features only after the vanilla launch is verified.

## Current NEXORA state

NEXORA already contains Mojang metadata/download handling, runtime inspection and selection, launch-plan preparation, MobileGlues packaging, and diagnostic JVM/Surface probes. These should be evaluated for reuse or removal after the FCL integration audit. Do not keep diagnostic-only code as a substitute for the FCL game backend.

## Release gate

A Java milestone is complete only when a real device launches a legitimate vanilla Minecraft Java profile, reaches the title screen, and accepts input. Preserve the existing Bedrock launcher functionality throughout the migration.
