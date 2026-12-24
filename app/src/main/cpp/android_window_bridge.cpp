#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <mutex>

namespace {
constexpr const char* kTag = "NexoraWindow";
std::mutex gWindowMutex;
ANativeWindow* gWindow = nullptr;

void replaceWindow(ANativeWindow* next) {
    std::lock_guard<std::mutex> lock(gWindowMutex);
    ANativeWindow* previous = gWindow;
    gWindow = next;
    if (previous != nullptr) ANativeWindow_release(previous);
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
