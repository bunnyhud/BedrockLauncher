# Android Java runtime host: implementation notes

## Current verified state

NEXORA can download/install Mojang Java client files, resolve a version manifest into an ordered launch plan, import ARM64 Android OpenJDK runtimes, run `java -version` where the device permits it, and probe the exports `JLI_Launch` and `JNI_CreateJavaVM`.

The native symbol probes are diagnostic only: they open `libjli.so` and `libjvm.so`, check exports, and close the handles. A separate experimental activity runs in an isolated Android process and calls `JNI_CreateJavaVM`, makes a small Java API call, then attempts `DestroyJavaVM`. It also offers a second, sequential `JLI_Launch(java -version)` smoke test after the first VM has been destroyed. These are JVM/runtime experiments only; neither launches Minecraft or proves that LWJGL, natives, authentication, or rendering work. The activity must remain isolated from the Android launcher process, and the JLI test must not run while the temporary embedded VM is alive.

The EGL smoke test is also separate: it validates a short-lived Android EGL ES2 context, not GLFW, LWJGL, MobileGlues integration, or Minecraft rendering.

## Minecraft Java version compatibility

Mojang version manifests may declare the required Java major version in
`javaVersion.majorVersion`. Before a launch plan is prepared, NEXORA now
inspects the selected Android Runtime and rejects it when its reported Java
major does not exactly match the manifest requirement. For example, a version
requiring Java 21 cannot be prepared with Java 17 or Java 25.

Legacy manifests without a `javaVersion` declaration remain eligible for
inspection with an otherwise valid imported Runtime. This is a compatibility
fallback only; it does not bypass the runtime inspector, Microsoft identity
requirement, or any native-host release gate. The launch plan records both the
manifest requirement and selected runtime major so the UI can explain a
mismatch instead of attempting a predictably failing launch.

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

The current JNI experiment is not yet a production JVM host. In particular, its `JNI_CreateJavaVM` path and subsequent `dlclose`/VM teardown have not been proven stable across the bundled JRE builds and Android devices. The JLI smoke test currently passes only `java -version`; it does not yet accept a Minecraft launch plan, initialize Android-compatible AWT/GLFW, or own the game lifecycle.

The production host still needs explicit decisions and tests for:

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
- The APK contains the intended ARM64 runtime/native payloads and passes package-integrity checks. File size alone is not a release-quality signal.

These checks validate packaged inputs only. They do not substitute for on-device VM initialization, graphics, authentication, or an end-to-end Minecraft launch.


## Release acceptance gates

Do not mark the Java Edition stage complete until all of these are demonstrated on a real supported ARM64 Android device:

1. Import a supported runtime and pass the runtime inspector, including executable permissions and complete metadata.
2. Run the isolated Java runtime smoke test and preserve its complete stdout/stderr and exit status.
3. Start the production JVM host with a harmless Java test class, verify VM startup and orderly shutdown, and repeat the test to detect one-shot lifecycle assumptions.
4. Start an authenticated Minecraft version using the resolved argument vector without shell-string concatenation.
5. Load Android-compatible native libraries and initialize the selected window/input/audio backend.
6. Render Minecraft through the Android surface and reach the title screen.
7. Verify touch/keyboard input, audio, pause/resume, rotation policy, and clean exit.
8. Repeat on a clean install and after process recreation; record device model, Android API level, runtime build, and Minecraft version.

A green GitHub Actions build is necessary for code quality, but it is not evidence for gates 2–8. Do not publish a 1.0.0 release based only on CI.
