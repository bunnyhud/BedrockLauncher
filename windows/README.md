# NEXORA WINDOWS

Android Windows-application compatibility environment based on the open-source Winlator project.

## Engine and attribution

This build uses [Winlator](https://github.com/brunodev85/winlator), which combines Wine with Box86/Box64 and graphics components to run compatible Windows applications on Android. The upstream project is licensed under LGPL-2.1; see its source and license. This repository's workflow checks out the upstream source and its submodules at build time and changes the Android launcher display name to **NEXORA WINDOWS**. The emulator engine is not independently authored by NEXORA.

- Upstream source: https://github.com/brunodev85/winlator
- Upstream app source: https://github.com/brunodev85/winlator-app
- License: LGPL-2.1 (upstream)

## Build

Open GitHub Actions → **Build NEXORA WINDOWS Android** → **Run workflow**. Download the artifact **NEXORA-WINDOWS-Android-APK** from a successful run.

## Device requirements and limitations

- Android 9+ and ARM64 are expected; performance depends heavily on CPU/GPU.
- Vulkan-capable graphics hardware is recommended for 3D workloads.
- Not every Windows program or game works. Drivers, anti-cheat, kernel-level components, and some launchers are not supported.
- The APK retains the upstream application ID `com.winlator`; installing this build may replace an existing Winlator installation.
- This is an unsigned debug build for testing, not a Play Store release.
