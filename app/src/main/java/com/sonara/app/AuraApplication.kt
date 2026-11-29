package com.sonara.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.sonara.app.data.*
import com.sonara.app.ui.I18n
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okio.Path.Companion.toOkioPath

class AuraApplication : Application(), SingletonImageLoader.Factory {
    lateinit var nowPlaying: com.sonara.app.playback.NowPlayingSettings; private set
    lateinit var rearScreen: com.sonara.app.rear.RearScreenSettings; private set
    lateinit var llmTranslation: com.sonara.app.lyrics.LlmTranslationSettings; private set
    lateinit var rearPrivilege: com.sonara.app.rear.RearScreenPrivilegeManager; private set
    lateinit var effects: com.sonara.app.audio.EffectsStore; private set
    lateinit var auraSing: com.sonara.app.sing.AuraSingEngine; private set
    lateinit var auraMix: com.sonara.app.auramix.AuraMixSettings; private set
    lateinit var settings: AuraSettings; private set
    lateinit var cutoutRing: CutoutRingSettings; private set
    lateinit var cutoutRingController: com.sonara.app.ui.CutoutRingOverlayController; private set
    internal lateinit var navigationMaterial: com.sonara.app.ui.navigation.NavigationMaterialStore; private set
    lateinit var history: LibraryHistory; private set
    lateinit var kugou: KugouApi; private set
    override fun onCreate() {
        super.onCreate()
        settings = AuraSettings(this)
        navigationMaterial = com.sonara.app.ui.navigation.NavigationMaterialStore(this)
        nowPlaying = com.sonara.app.playback.NowPlayingSettings(this)
        rearScreen = com.sonara.app.rear.RearScreenSettings(this)
        llmTranslation = com.sonara.app.lyrics.LlmTranslationSettings(this)
        rearPrivilege = com.sonara.app.rear.RearScreenPrivilegeManager(this)
        effects = com.sonara.app.audio.EffectsStore(this)
        effects.registerProcessUsbMonitor()
        auraSing = com.sonara.app.sing.AuraSingEngine(this)
        auraMix = com.sonara.app.auramix.AuraMixSettings(this)
        history = LibraryHistory(this)
        kugou = KugouApi(this)
        I18n.initialize(this, settings.value.language)
        cutoutRing = CutoutRingSettings(this)
        cutoutRingController = com.sonara.app.ui.CutoutRingOverlayController(this, cutoutRing)
        com.sonara.app.download.MusicDownloads.resume(this)
        if (com.sonara.app.widget.WidgetUpdateCoordinator.hasActiveWidgets(this)) {
            com.sonara.app.widget.WidgetUpdateCoordinator.requestUpdate(this)
        }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cutoutRingController.onConfigurationChanged()
        if (com.sonara.app.widget.WidgetUpdateCoordinator.hasActiveWidgets(this)) {
            com.sonara.app.widget.WidgetUpdateCoordinator.requestUpdate(this)
        }
    }
    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(CloudImageResizeInterceptor())
            add(OkHttpNetworkFetcherFactory(callFactory = { CloudHttpClient.media }))
            add(LocalAudioArtworkFetcher.Factory(context))
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, .15).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("artwork").toOkioPath()).maxSizeBytes(256L * 1024 * 1024).build() }
        .build()
    fun kugouAudioCacheScope(): String {
        val id = kugou.userId().trim()
        return if (id.isNotEmpty() && id != "0") "k$id" else "guest"
    }
}
