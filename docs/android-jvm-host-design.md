# Android Java runtime host: implementation notes

## Current verified state

NEXORA can download/install Mojang Java client files, resolve a version manifest into an ordered launch plan, import ARM64 Android OpenJDK runtimes, run `java -version` where the device permits it, and probe the exports `JLI_Launch` and `JNI_CreateJavaVM`.

The native probe is diagnostic only. It opens `libjli.so` and `libjvm.so`, checks symbols, closes the handles, and does **not** create a VM or start Minecraft. The EGL smoke test is also separate: it validates a short-lived Android EGL ES2 context, not GLFW, LWJGL, or Minecraft rendering.

## JLI entry point

The OpenJDK launcher entry point has this ABI (verify against each bundled runtime before calling it):

```c
typedef jint JLI_Launch_func(
    int argc, char **argv,
    int jargc, const char **jargv,
    int appclassc, const char **appclassv,
    const char *fullversion, const char *dotversion,
    const char *pname, const char *lname,
    jboolean javaargs, jboolean cpwildcard,
    jboolean javaw, jint ergo
);
```

A future JNI host must construct a stable, null-terminated `argv` array, include the Java program name as `argv[0]`, preserve argument boundaries (never join into a shell string), keep UTF-8/native buffers alive for the entire call, and release every JNI string/array resource on all error paths. Call the launcher on a dedicated native worker thread, not Android's UI thread.

Do not infer success from a successful `dlsym`: the VM must actually initialize, return a meaningful launcher status, and pass a smoke test before the UI can advertise a working Java launch.

## Android linker constraints

Android resolves `DT_NEEDED` dependencies in the caller's linker namespace. A successful `dlopen` of one absolute library path does not prove that its transitive dependencies or later lazy loads can be resolved. `RTLD_GLOBAL` controls symbol visibility; it does not bypass namespace isolation or make inaccessible libraries available.

Before implementing the host:

1. Record `DT_NEEDED`, `RPATH`, and `RUNPATH` for both `libjli.so` and `libjvm.so` for every bundled runtime.
2. Build and validate the complete runtime shared-library dependency closure. Distinguish runtime-provided libraries from Android public NDK libraries; never bundle replacements for Android system libraries.
3. Exercise loading on supported Android API levels and devices. Preserve the exact linker error and library path in diagnostics.
4. Do not rely on changing `LD_LIBRARY_PATH` in a `ProcessBuilder` environment to configure the already-running app process. That environment belongs to the child process; the in-process JLI host needs an explicit, tested loading strategy.
5. Avoid private bionic/linker APIs. Android's private platform symbols are not a supported compatibility contract.

## JVM and game lifecycle

The host still needs explicit decisions and tests for:

- JVM library load order and all runtime dependencies, including libraries loaded later by the VM.
- Runtime environment (`JAVA_HOME`, `HOME`, `TMPDIR`, locale, timezone, library paths, and runtime-specific variables).
- Signal handling, standard output/error routing, cancellation, and cleanup after a failed launch.
- JVM thread attachment/detachment and JNI local/global reference ownership.
- LWJGL native libraries and Android-compatible GLFW/window/input integration.
- MobileGlues/EGL context ownership and the render thread.
- Minecraft account authentication and version-specific argument/features.

A successful Java VM smoke test is a milestone, not proof that Minecraft renders or is playable.

## Upstream and licensing

Amethyst/PojavLauncher is useful architectural reference material, especially its JLI startup and runtime-library initialization flow. Do not copy upstream source into NEXORA without reviewing the exact file's license and required notices. Prefer a clean implementation from the documented OpenJDK launcher ABI and Android NDK APIs, with attribution and license review where code is reused.

## CI contract

The Android ARM64 runtime check must verify:

- `libjli.so` and `libjvm.so` exist and are AArch64 ELF files.
- `JLI_Launch` and `JNI_CreateJavaVM` are exported.
- Dependency output for both libraries is non-empty and includes `DT_NEEDED` entries.
- The APK is at least 50 MiB before it can be considered for delivery.

These checks validate packaged inputs only. They do not substitute for on-device VM initialization, graphics, authentication, or an end-to-end Minecraft launch.
