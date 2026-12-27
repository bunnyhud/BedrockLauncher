#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <mutex>
#include <cstdio>
#include <cstring>
#include <stdlib.h>
#include <dlfcn.h>
#include <string>
#include <deque>
#include <vector>
#include <unordered_map>
#include <sys/stat.h>
#include <unistd.h>
#include <limits.h>
#include <errno.h>

namespace {
constexpr const char* kTag = "NexoraWindow";
std::mutex gWindowMutex;
ANativeWindow* gWindow = nullptr;

struct NativeInputEvent {
    float type;
    float action;
    float x;
    float y;
    float keyCode;
    float button;
    float scrollX;
    float scrollY;
};
std::mutex gInputMutex;
std::deque<NativeInputEvent> gInputQueue;
constexpr size_t kMaxQueuedInputEvents = 2048;
std::mutex gRuntimeLibraryMutex;
std::unordered_map<std::string, void*> gRuntimeLibraryHandles;

void replaceWindow(ANativeWindow* next) {
    std::lock_guard<std::mutex> lock(gWindowMutex);
    ANativeWindow* previous = gWindow;
    gWindow = next;
    if (previous != nullptr) ANativeWindow_release(previous);
}

jstring toJavaString(JNIEnv* env, const char* value) {
    return env->NewStringUTF(value);
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeAcquire(
    JNIEnv* env, jobject /* thiz */, jobject surface) {
    if (surface == nullptr) {
        replaceWindow(nullptr);
        return JNI_FALSE;
    }
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, kTag, "ANativeWindow_fromSurface failed");
        return JNI_FALSE;
    }
    replaceWindow(window);
    __android_log_print(ANDROID_LOG_INFO, kTag, "Android ANativeWindow acquired: %dx%d",
                        ANativeWindow_getWidth(window), ANativeWindow_getHeight(window));
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeRelease(
    JNIEnv* /* env */, jobject /* thiz */) {
    replaceWindow(nullptr);
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeWidth(
    JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(gWindowMutex);
    return gWindow == nullptr ? 0 : ANativeWindow_getWidth(gWindow);
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeHeight(
    JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(gWindowMutex);
    return gWindow == nullptr ? 0 : ANativeWindow_getHeight(gWindow);
}

// Creates a short-lived EGL ES2 context and clears the supplied Android Surface.
// This validates the native EGL path only; it does not initialize MobileGlues or GLFW.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeEglSmokeTest(
    JNIEnv* env, jobject /* thiz */, jobject surface) {
    if (surface == nullptr) return toJavaString(env, "EGL: invalid Surface");

    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) return toJavaString(env, "EGL: ANativeWindow acquisition failed");

    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (display == EGL_NO_DISPLAY) {
        ANativeWindow_release(window);
        char message[96];
        std::snprintf(message, sizeof(message), "EGL: eglGetDisplay failed (0x%04x)", eglGetError());
        return toJavaString(env, message);
    }

    EGLint major = 0, minor = 0;
    if (eglInitialize(display, &major, &minor) != EGL_TRUE) {
        const EGLint error = eglGetError();
        ANativeWindow_release(window);
        char message[96];
        std::snprintf(message, sizeof(message), "EGL: initialize failed (0x%04x)", error);
        return toJavaString(env, message);
    }

    EGLConfig config = nullptr;
    EGLint configCount = 0;
    const EGLint configAttributes[] = {
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
        EGL_NONE
    };
    if (eglChooseConfig(display, configAttributes, &config, 1, &configCount) != EGL_TRUE ||
        configCount < 1) {
        const EGLint error = eglGetError();
        eglTerminate(display);
        ANativeWindow_release(window);
        char message[96];
        std::snprintf(message, sizeof(message), "EGL: no ES2 window config (0x%04x)", error);
        return toJavaString(env, message);
    }

    const EGLint contextAttributes[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
    EGLContext context = eglCreateContext(display, config, EGL_NO_CONTEXT, contextAttributes);
    if (context == EGL_NO_CONTEXT) {
        const EGLint error = eglGetError();
        eglTerminate(display);
        ANativeWindow_release(window);
        char message[96];
        std::snprintf(message, sizeof(message), "EGL: context creation failed (0x%04x)", error);
        return toJavaString(env, message);
    }

    const EGLint surfaceAttributes[] = { EGL_NONE };
    EGLSurface eglSurface = eglCreateWindowSurface(
        display, config, reinterpret_cast<EGLNativeWindowType>(window), surfaceAttributes);
    if (eglSurface == EGL_NO_SURFACE) {
        const EGLint error = eglGetError();
        eglDestroyContext(display, context);
        eglTerminate(display);
        ANativeWindow_release(window);
        char message[96];
        std::snprintf(message, sizeof(message), "EGL: window surface failed (0x%04x)", error);
        return toJavaString(env, message);
    }

    bool success = eglMakeCurrent(display, eglSurface, eglSurface, context) == EGL_TRUE;
    EGLint error = success ? EGL_SUCCESS : eglGetError();
    std::string glVendor = "unknown";
    std::string glRenderer = "unknown";
    std::string glVersion = "unknown";
    if (success) {
        glViewport(0, 0, ANativeWindow_getWidth(window), ANativeWindow_getHeight(window));
        glClearColor(0.035f, 0.055f, 0.09f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        const char* vertexSource =
            "attribute vec2 aPosition;\n"
            "varying vec3 vColor;\n"
            "void main() { gl_Position = vec4(aPosition, 0.0, 1.0); "
            "vColor = vec3((aPosition.x + 1.0) * 0.5, 0.75, (aPosition.y + 1.0) * 0.5); }";
        const char* fragmentSource =
            "precision mediump float;\n"
            "varying vec3 vColor;\n"
            "void main() { gl_FragColor = vec4(vColor, 1.0); }";
        auto compileShader = [](GLenum type, const char* source) -> GLuint {
            const GLuint shader = glCreateShader(type);
            if (shader == 0) return 0;
            glShaderSource(shader, 1, &source, nullptr);
            glCompileShader(shader);
            GLint compiled = GL_FALSE;
            glGetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
            if (compiled != GL_TRUE) {
                glDeleteShader(shader);
                return 0;
            }
            return shader;
        };

        const GLuint vertexShader = compileShader(GL_VERTEX_SHADER, vertexSource);
        const GLuint fragmentShader = compileShader(GL_FRAGMENT_SHADER, fragmentSource);
        GLuint program = 0;
        if (vertexShader != 0 && fragmentShader != 0) {
            program = glCreateProgram();
            glAttachShader(program, vertexShader);
            glAttachShader(program, fragmentShader);
            glBindAttribLocation(program, 0, "aPosition");
            glLinkProgram(program);
            GLint linked = GL_FALSE;
            glGetProgramiv(program, GL_LINK_STATUS, &linked);
            if (linked != GL_TRUE) {
                glDeleteProgram(program);
                program = 0;
            }
        }
        if (vertexShader != 0) glDeleteShader(vertexShader);
        if (fragmentShader != 0) glDeleteShader(fragmentShader);

        if (program != 0) {
            const GLfloat vertices[] = { 0.0f, 0.75f, -0.75f, -0.65f, 0.75f, -0.65f };
            glUseProgram(program);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, vertices);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glDisableVertexAttribArray(0);
            glUseProgram(0);
            glDeleteProgram(program);
        }

        success = program != 0 && glGetError() == GL_NO_ERROR &&
                  eglSwapBuffers(display, eglSurface) == EGL_TRUE;
        if (!success) error = eglGetError();
        const char* vendor = reinterpret_cast<const char*>(glGetString(GL_VENDOR));
        const char* renderer = reinterpret_cast<const char*>(glGetString(GL_RENDERER));
        const char* version = reinterpret_cast<const char*>(glGetString(GL_VERSION));
        if (vendor) glVendor = vendor;
        if (renderer) glRenderer = renderer;
        if (version) glVersion = version;
    }

    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(display, eglSurface);
    eglDestroyContext(display, context);
    eglTerminate(display);
    ANativeWindow_release(window);

    char message[512];
    if (success) {
        std::snprintf(message, sizeof(message), "EGL %d.%d • frame swapped • GPU: %.80s • GL: %.80s • %.80s",
                      major, minor, glVendor.c_str(), glRenderer.c_str(), glVersion.c_str());
        __android_log_print(ANDROID_LOG_INFO, kTag, "%s", message);
    } else {
        std::snprintf(message, sizeof(message), "EGL: make-current/render/swap failed (0x%04x)", error);
        __android_log_print(ANDROID_LOG_ERROR, kTag, "%s", message);
    }
    return toJavaString(env, message);
}


// Validate that an Android ARM64 JLI runtime can be loaded and exports JLI_Launch.
// This is a loader diagnostic only; it does not start the JVM.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeProbeJli(
    JNIEnv* env, jobject /* thiz */, jstring libraryPath) {
    if (libraryPath == nullptr) return toJavaString(env, "JLI: library path is missing");
    const char* rawPath = env->GetStringUTFChars(libraryPath, nullptr);
    if (rawPath == nullptr) return toJavaString(env, "JLI: could not read library path");
    const std::string path(rawPath);
    env->ReleaseStringUTFChars(libraryPath, rawPath);
    if (path.empty() || path.front() != '/' || path.size() < 9 ||
        path.compare(path.size() - 9, 9, "libjli.so") != 0) {
        return toJavaString(env, "JLI: expected an absolute path ending in libjli.so");
    }
    dlerror();
    void* handle = dlopen(path.c_str(), RTLD_LAZY | RTLD_LOCAL);
    if (handle == nullptr) {
        const char* error = dlerror();
        char message[512];
        std::snprintf(message, sizeof(message), "JLI: dlopen failed: %s", error ? error : "unknown linker error");
        return toJavaString(env, message);
    }
    dlerror();
    void* launchSymbol = dlsym(handle, "JLI_Launch");
    const char* symbolError = dlerror();
    const bool found = launchSymbol != nullptr && symbolError == nullptr;
    char message[512];
    if (found) {
        std::snprintf(message, sizeof(message),
                      "JLI: libjli.so loaded; JLI_Launch export found (JVM not started)");
    } else {
        std::snprintf(message, sizeof(message), "JLI: JLI_Launch lookup failed: %s",
                      symbolError ? symbolError : "symbol address is null");
    }
    dlclose(handle);
    return toJavaString(env, message);
}


// Probe the ordered JLI -> JVM load path without invoking either launch entry point.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeProbeJvm(
    JNIEnv* env, jobject /* thiz */, jstring jliPath, jstring jvmPath) {
    if (jliPath == nullptr || jvmPath == nullptr) {
        return toJavaString(env, "JVM: JLI/JVM library path is missing");
    }
    const char* rawJli = env->GetStringUTFChars(jliPath, nullptr);
    if (rawJli == nullptr) return toJavaString(env, "JVM: could not read JLI path");
    const std::string jli(rawJli);
    env->ReleaseStringUTFChars(jliPath, rawJli);
    const char* rawJvm = env->GetStringUTFChars(jvmPath, nullptr);
    if (rawJvm == nullptr) return toJavaString(env, "JVM: could not read JVM path");
    const std::string jvm(rawJvm);
    env->ReleaseStringUTFChars(jvmPath, rawJvm);

    if (jli.empty() || jli.front() != '/' || jli.size() < 9 ||
        jli.compare(jli.size() - 9, 9, "libjli.so") != 0 ||
        jvm.empty() || jvm.front() != '/' || jvm.size() < 10 ||
        jvm.compare(jvm.size() - 10, 10, "libjvm.so") != 0) {
        return toJavaString(env, "JVM: expected absolute paths ending in libjli.so and libjvm.so");
    }

    dlerror();
    void* jliHandle = dlopen(jli.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (jliHandle == nullptr) {
        const char* error = dlerror();
        char message[768];
        std::snprintf(message, sizeof(message), "JVM: loading libjli.so failed: %s",
                      error ? error : "unknown linker error");
        return toJavaString(env, message);
    }

    dlerror();
    void* jliLaunch = dlsym(jliHandle, "JLI_Launch");
    const char* jliSymbolError = dlerror();
    if (jliLaunch == nullptr || jliSymbolError != nullptr) {
        char message[768];
        std::snprintf(message, sizeof(message), "JVM: libjli.so loaded but JLI_Launch lookup failed: %s",
                      jliSymbolError ? jliSymbolError : "symbol address is null");
        dlclose(jliHandle);
        return toJavaString(env, message);
    }

    dlerror();
    void* jvmHandle = dlopen(jvm.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (jvmHandle == nullptr) {
        const char* error = dlerror();
        char message[768];
        std::snprintf(message, sizeof(message), "JVM: libjli.so loaded, but libjvm.so failed: %s",
                      error ? error : "unknown linker error");
        dlclose(jliHandle);
        return toJavaString(env, message);
    }

    dlerror();
    void* createVm = dlsym(jvmHandle, "JNI_CreateJavaVM");
    const char* symbolError = dlerror();
    const bool found = createVm != nullptr && symbolError == nullptr;
    char message[512];
    if (found) {
        std::snprintf(message, sizeof(message),
                      "JVM: libjli.so/JLI_Launch and libjvm.so/JNI_CreateJavaVM verified (VM not started)");
    } else {
        std::snprintf(message, sizeof(message), "JVM: JNI_CreateJavaVM lookup failed: %s",
                      symbolError ? symbolError : "symbol address is null");
    }
    dlclose(jvmHandle);
    dlclose(jliHandle);
    return toJavaString(env, message);
}


// Experimental embedded-HotSpot probe. It is intentionally called only from
// JvmProbeActivity, which Android runs in a separate process from the launcher.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_JvmProbeActivity_nativeCreateVmProbe(
    JNIEnv* env, jobject /* thiz */, jstring jliPath, jstring jvmPath,
    jstring javaHome, jstring libraryPath, jstring userHome, jstring tempDirectory) {
    if (!jliPath || !jvmPath || !javaHome || !libraryPath || !userHome || !tempDirectory) {
        return toJavaString(env, "JVM CREATE: required runtime path is missing");
    }
    auto readString = [&](jstring value) -> std::string {
        const char* raw = env->GetStringUTFChars(value, nullptr);
        if (!raw) return {};
        std::string result(raw);
        env->ReleaseStringUTFChars(value, raw);
        return result;
    };
    const std::string jli = readString(jliPath);
    const std::string jvm = readString(jvmPath);
    const std::string home = readString(javaHome);
    const std::string libraries = readString(libraryPath);
    const std::string user = readString(userHome);
    const std::string temp = readString(tempDirectory);
    if (jli.empty() || jvm.empty() || home.empty() || libraries.empty() ||
        jli.front() != '/' || jvm.front() != '/' || home.front() != '/' ||
        jli.size() < 9 || jli.compare(jli.size() - 9, 9, "libjli.so") != 0 ||
        jvm.size() < 10 || jvm.compare(jvm.size() - 10, 10, "libjvm.so") != 0) {
        return toJavaString(env, "JVM CREATE: invalid absolute JLI/JVM/runtime paths");
    }

    setenv("JAVA_HOME", home.c_str(), 1);
    setenv("LD_LIBRARY_PATH", libraries.c_str(), 1);
    setenv("HOME", user.c_str(), 1);
    setenv("TMPDIR", temp.c_str(), 1);

    dlerror();
    void* jliHandle = dlopen(jli.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!jliHandle) {
        const char* error = dlerror();
        char message[1024];
        std::snprintf(message, sizeof(message), "JVM CREATE: libjli load failed: %s",
                      error ? error : "unknown linker error");
        return toJavaString(env, message);
    }
    dlerror();
    void* jvmHandle = dlopen(jvm.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!jvmHandle) {
        const char* error = dlerror();
        char message[1024];
        std::snprintf(message, sizeof(message), "JVM CREATE: libjvm load failed: %s",
                      error ? error : "unknown linker error");
        dlclose(jliHandle);
        return toJavaString(env, message);
    }
    dlerror();
    auto createVm = reinterpret_cast<jint (*)(JavaVM**, void**, void*)>(
        dlsym(jvmHandle, "JNI_CreateJavaVM"));
    const char* symbolError = dlerror();
    if (!createVm || symbolError) {
        char message[1024];
        std::snprintf(message, sizeof(message), "JVM CREATE: JNI_CreateJavaVM lookup failed: %s",
                      symbolError ? symbolError : "null symbol");
        dlclose(jvmHandle);
        dlclose(jliHandle);
        return toJavaString(env, message);
    }

    std::string homeOption = "-Djava.home=" + home;
    std::string libraryOption = "-Djava.library.path=" + libraries;
    std::string userOption = "-Duser.home=" + user;
    std::string tempOption = "-Djava.io.tmpdir=" + temp;
    std::string headlessOption = "-Djava.awt.headless=true";
    std::string serverOption = "-Xint";
    JavaVMOption options[6]{};
    const std::string* optionStrings[] = {
        &homeOption, &libraryOption, &userOption, &tempOption, &headlessOption, &serverOption
    };
    for (int i = 0; i < 6; ++i) {
        options[i].optionString = const_cast<char*>(optionStrings[i]->c_str());
        options[i].extraInfo = nullptr;
    }
    JavaVMInitArgs args{};
    // Android NDK exposes JNI_VERSION_1_6; it is supported by HotSpot's Invocation API.
    args.version = JNI_VERSION_1_6;
    args.nOptions = 6;
    args.options = options;
    args.ignoreUnrecognized = JNI_FALSE;

    JavaVM* vm = nullptr;
    JNIEnv* vmEnv = nullptr;
    const jint status = createVm(&vm, reinterpret_cast<void**>(&vmEnv), &args);
    char message[1536];
    if (status != JNI_OK || vm == nullptr || vmEnv == nullptr) {
        std::snprintf(message, sizeof(message),
                      "JVM CREATE: JNI_CreateJavaVM returned %d (JNI_OK=%d). VM was not created.",
                      status, JNI_OK);
        dlclose(jvmHandle);
        dlclose(jliHandle);
        return toJavaString(env, message);
    }

    jclass systemClass = vmEnv->FindClass("java/lang/System");
    jmethodID clockMethod = systemClass
        ? vmEnv->GetStaticMethodID(systemClass, "currentTimeMillis", "()J") : nullptr;
    if (clockMethod) {
        const jlong now = vmEnv->CallStaticLongMethod(systemClass, clockMethod);
        if (vmEnv->ExceptionCheck()) {
            vmEnv->ExceptionDescribe();
            vmEnv->ExceptionClear();
            std::snprintf(message, sizeof(message),
                          "JVM CREATE: VM initialized, but Java smoke call raised an exception.");
        } else {
            std::snprintf(message, sizeof(message),
                          "JVM CREATE: SUCCESS — embedded VM initialized; java.lang.System.currentTimeMillis()=%lld",
                          static_cast<long long>(now));
        }
    } else {
        if (vmEnv->ExceptionCheck()) {
            vmEnv->ExceptionDescribe();
            vmEnv->ExceptionClear();
        }
        std::snprintf(message, sizeof(message),
                      "JVM CREATE: VM initialized, but java.lang.System lookup failed.");
    }

    const jint destroyStatus = vm->DestroyJavaVM();
    if (destroyStatus != JNI_OK) {
        const size_t used = std::strlen(message);
        std::snprintf(message + used, sizeof(message) - used,
                      " DestroyJavaVM returned %d.", destroyStatus);
    }
    dlclose(jvmHandle);
    dlclose(jliHandle);
    return toJavaString(env, message);
}


// Invoke the Android JDK's real JLI_Launch entry point with a harmless -version
// request. This is isolated in JvmProbeActivity's dedicated process.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_JvmProbeActivity_nativeLaunchJliVersionProbe(
    JNIEnv* env, jobject /* thiz */, jstring jliPath, jstring javaExecutable,
    jstring javaHome, jstring libraryPath, jstring userHome, jstring tempDirectory) {
    if (!jliPath || !javaExecutable || !javaHome || !libraryPath || !userHome || !tempDirectory) {
        return toJavaString(env, "JLI LAUNCH: required path is missing");
    }
    auto readString = [&](jstring value) -> std::string {
        const char* raw = env->GetStringUTFChars(value, nullptr);
        if (!raw) return {};
        std::string result(raw);
        env->ReleaseStringUTFChars(value, raw);
        return result;
    };
    const std::string jli = readString(jliPath);
    const std::string java = readString(javaExecutable);
    const std::string home = readString(javaHome);
    const std::string libraries = readString(libraryPath);
    const std::string user = readString(userHome);
    const std::string temp = readString(tempDirectory);
    if (jli.empty() || java.empty() || home.empty() || libraries.empty() ||
        jli.front() != '/' || java.front() != '/' || home.front() != '/' ||
        jli.size() < 9 || jli.compare(jli.size() - 9, 9, "libjli.so") != 0) {
        return toJavaString(env, "JLI LAUNCH: invalid absolute runtime paths");
    }

    setenv("JAVA_HOME", home.c_str(), 1);
    setenv("LD_LIBRARY_PATH", libraries.c_str(), 1);
    setenv("HOME", user.c_str(), 1);
    setenv("TMPDIR", temp.c_str(), 1);

    dlerror();
    void* handle = dlopen(jli.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!handle) {
        const char* error = dlerror();
        char message[1024];
        std::snprintf(message, sizeof(message), "JLI LAUNCH: libjli load failed: %s",
                      error ? error : "unknown linker error");
        return toJavaString(env, message);
    }
    dlerror();
    using JliLaunch = jint (*)(int, char**, int, const char**, int, const char**,
        const char*, const char*, const char*, const char*, jboolean, jboolean, jboolean, jint);
    auto launch = reinterpret_cast<JliLaunch>(dlsym(handle, "JLI_Launch"));
    const char* symbolError = dlerror();
    if (!launch || symbolError) {
        char message[1024];
        std::snprintf(message, sizeof(message), "JLI LAUNCH: JLI_Launch lookup failed: %s",
                      symbolError ? symbolError : "null symbol");
        dlclose(handle);
        return toJavaString(env, message);
    }

    std::string arg0 = java;
    std::string arg1 = "-version";
    char* argv[] = { arg0.data(), arg1.data() };
    const jint status = launch(2, argv, 0, nullptr, 0, nullptr,
        "Android", "Android", "NEXORA", "java",
        JNI_FALSE, JNI_FALSE, JNI_FALSE, 0);
    char message[512];
    std::snprintf(message, sizeof(message),
                  "JLI LAUNCH: JLI_Launch(java -version) returned %d%s",
                  status, status == 0 ? " (success)" : " (non-zero status)");
    dlclose(handle);
    return toJavaString(env, message);
}


// Load one candidate runtime library with the Android linker. This is a readiness
// check only: it does not call any FCL entry point or start a JVM.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeWindowBridge_nativeProbeSharedLibrary(
    JNIEnv* env, jobject /* thiz */, jstring libraryPath) {
    if (libraryPath == nullptr) return toJavaString(env, "Library probe: path is missing");
    const char* rawPath = env->GetStringUTFChars(libraryPath, nullptr);
    if (rawPath == nullptr) return toJavaString(env, "Library probe: could not read path");
    const std::string path(rawPath);
    env->ReleaseStringUTFChars(libraryPath, rawPath);
    if (path.empty() || path.front() != '/' || path.find("/../") != std::string::npos ||
        path.size() < 4 || path.compare(path.size() - 3, 3, ".so") != 0) {
        return toJavaString(env, "Library probe: expected a safe absolute .so path");
    }
    dlerror();
    void* handle = dlopen(path.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) {
        const char* error = dlerror();
        char message[768];
        std::snprintf(message, sizeof(message), "LOAD FAILED: %s", error ? error : "unknown linker error");
        return toJavaString(env, message);
    }
    dlclose(handle);
    return toJavaString(env, "LOAD OK: Android linker resolved this library");
}


// Process-wide environment and native-library bridge used by the future FCL adapter.
// Handles stay loaded for the process lifetime because JVM/LWJGL may retain symbols.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeRuntimeBridge_nativeSetEnvironment(
    JNIEnv* env, jobject /* thiz */, jstring nameValue, jstring contentValue) {
    if (nameValue == nullptr || contentValue == nullptr) {
        return toJavaString(env, "ENV: name or value is missing");
    }
    const char* rawName = env->GetStringUTFChars(nameValue, nullptr);
    const char* rawValue = env->GetStringUTFChars(contentValue, nullptr);
    if (rawName == nullptr || rawValue == nullptr) {
        if (rawName) env->ReleaseStringUTFChars(nameValue, rawName);
        if (rawValue) env->ReleaseStringUTFChars(contentValue, rawValue);
        return toJavaString(env, "ENV: could not read name or value");
    }
    const std::string name(rawName);
    const std::string value(rawValue);
    env->ReleaseStringUTFChars(nameValue, rawName);
    env->ReleaseStringUTFChars(contentValue, rawValue);

    if (name.empty() || name.size() > 128 ||
        !((name[0] >= 'A' && name[0] <= 'Z') || name[0] == '_') ||
        value.size() > 32768 || value.find('\0') != std::string::npos) {
        return toJavaString(env, "ENV: invalid environment variable name or value");
    }
    for (char character : name) {
        if (!((character >= 'A' && character <= 'Z') ||
              (character >= '0' && character <= '9') || character == '_')) {
            return toJavaString(env, "ENV: variable names must use A-Z, 0-9 and underscore");
        }
    }
    if (setenv(name.c_str(), value.c_str(), 1) != 0) {
        char message[256];
        std::snprintf(message, sizeof(message), "ENV: setenv failed (errno=%d)", errno);
        return toJavaString(env, message);
    }
    return toJavaString(env, "ENV: set");
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeRuntimeBridge_nativeSetWorkingDirectory(
    JNIEnv* env, jobject /* thiz */, jstring directoryValue) {
    if (directoryValue == nullptr) return toJavaString(env, "CHDIR: directory is missing");
    const char* rawPath = env->GetStringUTFChars(directoryValue, nullptr);
    if (rawPath == nullptr) return toJavaString(env, "CHDIR: could not read directory");
    const std::string path(rawPath);
    env->ReleaseStringUTFChars(directoryValue, rawPath);
    struct stat status {};
    if (path.empty() || path.front() != '/' || stat(path.c_str(), &status) != 0 ||
        !S_ISDIR(status.st_mode)) {
        return toJavaString(env, "CHDIR: expected an existing absolute directory");
    }
    if (chdir(path.c_str()) != 0) {
        char message[512];
        std::snprintf(message, sizeof(message), "CHDIR: failed (errno=%d)", errno);
        return toJavaString(env, message);
    }
    char current[PATH_MAX] = {};
    if (getcwd(current, sizeof(current)) == nullptr) {
        return toJavaString(env, "CHDIR: changed directory, but getcwd failed");
    }
    return toJavaString(env, current);
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_block_launcher_AndroidNativeRuntimeBridge_nativeLoadLibrary(
    JNIEnv* env, jobject /* thiz */, jstring libraryValue) {
    if (libraryValue == nullptr) return toJavaString(env, "DLOPEN: library path is missing");
    const char* rawPath = env->GetStringUTFChars(libraryValue, nullptr);
    if (rawPath == nullptr) return toJavaString(env, "DLOPEN: could not read library path");
    const std::string path(rawPath);
    env->ReleaseStringUTFChars(libraryValue, rawPath);
    if (path.empty() || path.front() != '/' || path.size() < 4 ||
        path.compare(path.size() - 3, 3, ".so") != 0 ||
        path.find("/../") != std::string::npos) {
        return toJavaString(env, "DLOPEN: expected an absolute .so path without parent traversal");
    }

    std::lock_guard<std::mutex> lock(gRuntimeLibraryMutex);
    if (gRuntimeLibraryHandles.find(path) != gRuntimeLibraryHandles.end()) {
        return toJavaString(env, "DLOPEN: already loaded");
    }
    dlerror();
    void* handle = dlopen(path.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (handle == nullptr) {
        const char* error = dlerror();
        char message[1024];
        std::snprintf(message, sizeof(message), "DLOPEN: failed: %.900s",
                      error ? error : "unknown linker error");
        return toJavaString(env, message);
    }
    gRuntimeLibraryHandles.emplace(path, handle);
    return toJavaString(env, "DLOPEN: loaded and retained");
}


// Native-side bounded input queue. A future GLFW adapter can drain this queue
// from its game thread and translate events to glfwSet* callbacks.
extern "C" JNIEXPORT void JNICALL
Java_dev_block_launcher_MinecraftNativeInputQueue_nativePushEvent(
    JNIEnv* /* env */, jobject /* thiz */, jint type, jint action,
    jfloat x, jfloat y, jint keyCode, jint button, jfloat scrollX, jfloat scrollY) {
    std::lock_guard<std::mutex> lock(gInputMutex);
    if (gInputQueue.size() >= kMaxQueuedInputEvents) gInputQueue.pop_front();
    gInputQueue.push_back({
        static_cast<float>(type), static_cast<float>(action), x, y,
        static_cast<float>(keyCode), static_cast<float>(button), scrollX, scrollY
    });
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_dev_block_launcher_MinecraftNativeInputQueue_nativeDrainEvents(
    JNIEnv* env, jobject /* thiz */) {
    std::deque<NativeInputEvent> events;
    {
        std::lock_guard<std::mutex> lock(gInputMutex);
        events.swap(gInputQueue);
    }
    const jsize valueCount = static_cast<jsize>(events.size() * 8);
    jfloatArray result = env->NewFloatArray(valueCount);
    if (result == nullptr || valueCount == 0) return result;
    std::vector<jfloat> values;
    values.reserve(static_cast<size_t>(valueCount));
    for (const NativeInputEvent& event : events) {
        values.insert(values.end(), {
            event.type, event.action, event.x, event.y,
            event.keyCode, event.button, event.scrollX, event.scrollY
        });
    }
    env->SetFloatArrayRegion(result, 0, valueCount, values.data());
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_block_launcher_MinecraftNativeInputQueue_nativePendingEventCount(
    JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(gInputMutex);
    return static_cast<jint>(gInputQueue.size());
}
