// JNI bridge to the vendored Kugou local API server (native/kugou-server,
// built as libkugou_server.so from md3Music's kugou_api_server Rust crate).
//
// The Rust library exports a plain C ABI (start_server / stop_server /
// is_server_running / get_server_port) rather than JNI symbols, so this
// bridge dlopen()s it at runtime and forwards the calls. Loading is lazy:
// if the .so is absent (e.g. a build without the Rust step), every entry
// point degrades to "not running" instead of crashing the app.

#include <jni.h>
#include <dlfcn.h>
#include <mutex>

namespace {

using StartServerFn = int (*)(int, const char*);
using StopServerFn = void (*)();
using IsRunningFn = int (*)();
using GetPortFn = int (*)();

struct KugouSymbols {
    StartServerFn start = nullptr;
    StopServerFn stop = nullptr;
    IsRunningFn is_running = nullptr;
    GetPortFn get_port = nullptr;
    bool attempted = false;
    bool loaded = false;
};

std::mutex g_mutex;
KugouSymbols g_symbols;

KugouSymbols& symbols() {
    if (!g_symbols.attempted) {
        g_symbols.attempted = true;
        void* handle = dlopen("libkugou_server.so", RTLD_NOW | RTLD_LOCAL);
        if (handle != nullptr) {
            g_symbols.start = reinterpret_cast<StartServerFn>(dlsym(handle, "start_server"));
            g_symbols.stop = reinterpret_cast<StopServerFn>(dlsym(handle, "stop_server"));
            g_symbols.is_running = reinterpret_cast<IsRunningFn>(dlsym(handle, "is_server_running"));
            g_symbols.get_port = reinterpret_cast<GetPortFn>(dlsym(handle, "get_server_port"));
            g_symbols.loaded = g_symbols.start != nullptr && g_symbols.stop != nullptr &&
                                 g_symbols.is_running != nullptr && g_symbols.get_port != nullptr;
        }
    }
    return g_symbols;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_sonara_app_data_KugouServerBridge_nativeStart(JNIEnv* env, jobject /* thiz */,
                                                       jint port, jstring data_dir) {
    std::lock_guard<std::mutex> lock(g_mutex);
    KugouSymbols& s = symbols();
    if (!s.loaded || data_dir == nullptr) return 0;
    const char* dir = env->GetStringUTFChars(data_dir, nullptr);
    if (dir == nullptr) return 0;
    jint result = s.start(port, dir);
    env->ReleaseStringUTFChars(data_dir, dir);
    return result;
}

JNIEXPORT void JNICALL
Java_com_sonara_app_data_KugouServerBridge_nativeStop(JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_mutex);
    KugouSymbols& s = symbols();
    if (s.loaded) s.stop();
}

JNIEXPORT jint JNICALL
Java_com_sonara_app_data_KugouServerBridge_nativeIsRunning(JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_mutex);
    KugouSymbols& s = symbols();
    return s.loaded ? s.is_running() : 0;
}

JNIEXPORT jint JNICALL
Java_com_sonara_app_data_KugouServerBridge_nativePort(JNIEnv* /* env */, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_mutex);
    KugouSymbols& s = symbols();
    return s.loaded ? s.get_port() : 0;
}

}  // extern "C"
