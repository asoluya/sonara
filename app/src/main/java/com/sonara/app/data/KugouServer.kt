package com.sonara.app.data

import android.content.Context
import java.io.File

/**
 * JNI entry points into the C++ bridge (app/src/main/cpp/kugou-bridge.cpp),
 * which dlopen()s libkugou_server.so — the Rust Kugou local API server
 * vendored from md3Music (native/kugou-server) — and forwards its C ABI.
 */
internal object KugouServerBridge {
    @Volatile var libraryLoaded: Boolean = false
        private set

    init {
        libraryLoaded = runCatching { System.loadLibrary("aura_usb_audio") }.isSuccess
    }

    external fun nativeStart(port: Int, dataDir: String): Int
    external fun nativeStop()
    external fun nativeIsRunning(): Int
    external fun nativePort(): Int
}

/**
 * Lifecycle owner for the on-device Kugou API server. The server listens on
 * 127.0.0.1 with a random port and persists its device registration under
 * the app's private files dir. Startup is lazy (first Kugou request) and
 * fully fail-soft: without libkugou_server.so in the APK, [ensureStarted]
 * returns 0 and the Kugou source reports itself unavailable.
 */
object KugouServer {
    @Volatile private var startedPort: Int = 0
    @Volatile private var attempted: Boolean = false

    fun isRunning(): Boolean {
        if (!KugouServerBridge.libraryLoaded) return false
        return runCatching { KugouServerBridge.nativeIsRunning() == 1 }.getOrDefault(false)
    }

    fun port(): Int {
        if (!KugouServerBridge.libraryLoaded) return startedPort
        val live = runCatching { KugouServerBridge.nativePort() }.getOrDefault(0)
        if (live > 0) startedPort = live
        return live
    }

    fun baseUrl(): String? = port().takeIf { it > 0 }?.let { "http://127.0.0.1:$it" }

    /** Starts the server if needed; returns the listening port or 0 when unavailable. */
    @Synchronized
    fun ensureStarted(context: Context): Int {
        if (isRunning()) return port()
        if (!KugouServerBridge.libraryLoaded) return 0
        val dir = File(context.filesDir, "kugou-server").apply { mkdirs() }
        val result = runCatching { KugouServerBridge.nativeStart(0, dir.absolutePath) }.getOrDefault(0)
        attempted = true
        if (result > 0) startedPort = result
        return result
    }

    fun stop() {
        if (!KugouServerBridge.libraryLoaded) return
        runCatching { KugouServerBridge.nativeStop() }
        startedPort = 0
    }

    /** True once a start was attempted this process (used to avoid retry storms). */
    fun wasAttempted(): Boolean = attempted
}
