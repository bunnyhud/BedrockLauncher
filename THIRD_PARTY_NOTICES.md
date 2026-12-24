# Third-party notices

## MobileGlues

- Project: https://github.com/MobileGL-Dev/MobileGlues
- Pinned upstream commit: e341beb88fea57e9e4153d36efa0ba1333f77dc0
- License: GNU Lesser General Public License, version 2.1 (LGPL-2.1)
- Source is included as a Git submodule at `third_party/MobileGlues`.
- Its native renderer is built from source during the Android build; no prebuilt third-party APK is repackaged.

MobileGlues includes third-party components with their own licenses. See
`third_party/MobileGlues/LICENSE`, the upstream README, and the license files
inside its recursive submodules for the complete notices.

The NEXORA build packages the ARM64 MobileGlues native core. The APK workflow applies the small, separately tracked patch in `patches/mobileglues-strip-debug.patch` to remove native debug sections while retaining exported GL/EGL symbols. The Android
OpenGL ES smoke test verifies the platform graphics context separately. The
LWJGL/GLFW process bridge and renderer environment integration are still being
implemented; packaging this library alone does not mean Minecraft Java can
already launch through it.
