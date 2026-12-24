package com.nuvio.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.StrictMode
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import com.nuvio.tv.core.image.ImageRetryInterceptor
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.gif.GifDecoder
import coil3.gif.AnimatedImageDecoder
import coil3.svg.SvgDecoder
import coil3.request.crossfade
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.bitmapFactoryMaxParallelism

import okio.Path.Companion.toOkioPath
import com.nuvio.tv.core.diagnostics.SentryInitializer
import com.nuvio.tv.core.image.StaleWhileRevalidateCacheStrategy
import com.nuvio.tv.core.runtime.PluginRuntimeHooks
import com.nuvio.tv.core.sync.StartupSyncService
import com.nuvio.tv.core.sync.androidtv.AndroidTvChannelSyncService
import com.nuvio.tv.core.network.IPv4FirstDns
import com.nuvio.tv.data.local.ImagePerformancePreferences
import com.nuvio.tv.data.local.SentrySettingsDataStore
import com.nuvio.tv.data.simkl.SimklAnimeIdPreferenceHolder
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class NuvioApplication : Application(), SingletonImageLoader.Factory {

    // RCTV (Sentry RCTV-TV-7/8, the Shield): Lazy, so the helper process (":speech") never builds
    // them: building them there started the Supabase client, whose settings only exist in the app's
    // own process ("Failed to create default settings for SettingsSessionManager"), and the helper
    // closed before it began. The app's process builds every one at start (onCreate), as before.
    @Inject lateinit var startupSyncService: dagger.Lazy<StartupSyncService>
    @Inject lateinit var androidTvChannelSyncService: dagger.Lazy<AndroidTvChannelSyncService>
    @Inject lateinit var sentrySettingsDataStore: dagger.Lazy<SentrySettingsDataStore>
    /** RCTV (owner): every Sentry report says whose account, TV and profile it is (SentryWho). */
    @Inject lateinit var rctvAccessManager: dagger.Lazy<com.nuvio.tv.core.rctvcontrol.RctvAccessManager>
    @Inject lateinit var profileManager: dagger.Lazy<com.nuvio.tv.core.profile.ProfileManager>
    @Inject lateinit var imagePerformancePreferences: dagger.Lazy<ImagePerformancePreferences>
    @Inject lateinit var simklAnimeIdPreferenceHolder: dagger.Lazy<SimklAnimeIdPreferenceHolder>
    /** RCTV: created at start so every part of the app (the player's next episode too) ranks with it. */
    @Inject lateinit var smartScraper: dagger.Lazy<com.nuvio.tv.core.smartscraper.SmartScraper>
    // RCTV: which addon is which server (set up from the phone), for the engine from the start.
    @Inject lateinit var addonRoleStore: dagger.Lazy<com.nuvio.tv.data.local.AddonRoleStore>
    // RCTV (owner, 17 Dec): a TV show added to the Library from anywhere is recorded (DvrLibraryShows).
    @Inject lateinit var dvrLibraryShows: dagger.Lazy<com.nuvio.tv.data.dvr.DvrLibraryShows>

    companion object {
        /**
         * Shared cookie jar for CloudStream extension HTTP requests.
         * Accessible so the player's OkHttpClient can share cookies
         * obtained during scraping (e.g., session tokens needed for playback).
         */
        val extensionCookieJar: CookieJar = object : CookieJar {
            private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val hostCookies = store[url.host] ?: return emptyList()
                synchronized(hostCookies) {
                    return hostCookies.filter { cookie ->
                        cookie.expiresAt > System.currentTimeMillis()
                    }
                }
            }

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val hostCookies = store.getOrPut(url.host) { mutableListOf() }
                synchronized(hostCookies) {
                    cookies.forEach { newCookie ->
                        hostCookies.removeAll { it.name == newCookie.name }
                        hostCookies.add(newCookie)
                    }
                }
            }
        }
    }

    /**
     * RCTV: the TV is running out of memory with the app on screen: the images kept in memory for
     * later go, and what's no longer used is freed right away (a TV with 2 GB closes the app first).
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
            com.nuvio.tv.data.remote.espn.EspnSportsClient.clearSharedRosters()
            Thread({ runCatching { Runtime.getRuntime().gc() } }, "rctv-free-memory").start()
        }
    }

    /**
     * RCTV (owner, the Shield): the helper process's crash recorder starts here, before anything
     * else in that process (its start-up crashed with nothing kept: the recorder started later).
     */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (isSpeechProcess()) com.nuvio.tv.core.diagnostics.CrashLog.installForHelper(base)
    }

    override fun onCreate() {
        super.onCreate()
        // RCTV: the subtitle sync's sound reader runs in a process of its own (":speech"); none of
        // the app's start-up (crash screen, memory guard, channels, plugins) belongs there. Its
        // crash is kept for bug reports (it never closes the app): see attachBaseContext. RCTV (owner,
        // 24 Dec 2026): the remote's mic button watcher (":mic") likewise needs none of it.
        if (isSpeechProcess() || isMicProcess()) return
        // Built now, in the app's own process (as when they were injected): see the fields.
        startupSyncService.get()
        androidTvChannelSyncService.get()
        sentrySettingsDataStore.get()
        imagePerformancePreferences.get()
        simklAnimeIdPreferenceHolder.get()
        smartScraper.get()
        addonRoleStore.get()
        SentryInitializer.start(this, sentrySettingsDataStore.get())
        com.nuvio.tv.core.diagnostics.SentryWho.start(rctvAccessManager.get(), profileManager.get())
        dvrLibraryShows.get().start()
        // RCTV: what kind of TV this is, read once off the main thread (the TV's video chips are listed).
        Thread({ runCatching { com.nuvio.tv.core.device.DeviceClass.drawsVideoInPages() } }, "device-class").start()
        // RCTV (owner: trailers stopping and going on the Mi Box): a TV with 2 GB or less takes
        // YouTube's fast (60 fps) pictures at 720p.
        com.nuvio.tv.data.trailer.InAppYouTubeExtractor.smallTv = runCatching {
            val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem <= 2048L * 1024 * 1024
        }.getOrDefault(false)
        // RCTV (owner): Firebase (crashes, bug reports, how the app is used), when the build has it.
        com.nuvio.tv.core.diagnostics.FirebaseDiagnostics.start(this, sentrySettingsDataStore.get())
        // RCTV: a crash's error is kept and shown the next time the app opens.
        com.nuvio.tv.core.diagnostics.CrashLog.install(this)
        // RCTV (MEM-08): native garbage is collected as soon as it grows fast, never left to pile
        // up until the system closes the app (Sports, Teams and Search on the Mi Box 4).
        com.nuvio.tv.core.diagnostics.NativeMemoryGuard.start()
        // RCTV (owner, the TCL closed near the end of a 32-bit app's room): near it, the images kept
        // for later and the sports data kept for reuse go, as when the TV asks for memory.
        com.nuvio.tv.core.diagnostics.NativeMemoryGuard.roomFreer = {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
            com.nuvio.tv.data.remote.espn.EspnSportsClient.clearSharedRosters()
        }
        com.nuvio.tv.core.diagnostics.SessionTrail.memoryGuardProbe = com.nuvio.tv.core.diagnostics.NativeMemoryGuard::summary
        com.nuvio.tv.core.diagnostics.SessionTrail.growthProbe = com.nuvio.tv.core.diagnostics.NativeMemoryGuard::growthSummary
        // RCTV (RCTV-AUD-001): how full the images' memory cache is, in the session notes.
        com.nuvio.tv.core.diagnostics.SessionTrail.imageCacheProbe = {
            SingletonImageLoader.get(this).memoryCache?.let { it.size to it.maxSize }
        }
        PluginRuntimeHooks.onApplicationCreate(this)
        androidTvChannelSyncService.get().start()
        // Load locale synchronously so it's available before Activity.attachBaseContext.
        // SharedPreferences reads are fast (cached in memory after first access).
        val tag = getSharedPreferences("app_locale", Context.MODE_PRIVATE)
            .getString("locale_tag", null)
        LocaleCache.localeTag = tag ?: ""
    }

    private fun isSpeechProcess(): Boolean =
        currentProcessName().endsWith(com.nuvio.tv.core.subsync.SpeechAnalysisService.PROCESS_SUFFIX)

    private fun isMicProcess(): Boolean =
        currentProcessName().endsWith(com.nuvio.tv.core.voice.MicButtonWatcher.PROCESS_SUFFIX)

    private fun currentProcessName(): String = runCatching {
        java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000').substringBefore('\u0000')
    }.getOrNull().orEmpty()

    override fun newImageLoader(context: android.content.Context): ImageLoader {
        val imageOkHttpClient by lazy {
            val imageDispatcher = okhttp3.Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 16
            }
            // Generous enough for big backdrops on TV Wi-Fi while a page loads many images at once
            // (the old 5 s read / 12 s total left some cards and heroes blank). Failed downloads are
            // tried again by ImageRetryInterceptor.
            OkHttpClient.Builder()
                .dispatcher(imageDispatcher)
                .dns(IPv4FirstDns())
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    try {
                        chain.proceed(chain.request())
                    } catch (e: java.net.SocketTimeoutException) {
                        // One more try right away, with the same limits.
                        chain.proceed(chain.request())
                    }
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        val imageLoaderRef: () -> ImageLoader = { SingletonImageLoader.get(this) }

        return ImageLoader.Builder(this)
            .components {
                // RCTV: sports and channel logos arrive the size of their tile (first, so a failure
                // falls back to the image's own address with every other step as before).
                add(com.nuvio.tv.core.image.ServerImageInterceptor())
                add(CustomPosterFallbackInterceptor())
                // Network hiccups get another try, so no tile, poster or hero stays blank.
                add(ImageRetryInterceptor())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(
                    coil3.network.okhttp.OkHttpNetworkFetcherFactory(
                        callFactory = { imageOkHttpClient },
                        cacheStrategy = {
                            StaleWhileRevalidateCacheStrategy(
                                revalidationClient = { imageOkHttpClient },
                                imageLoaderProvider = imageLoaderRef,
                            )
                        },
                    )
                )
            }
            .memoryCache {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memoryInfo)
                val totalRamMb = memoryInfo.totalMem / (1024 * 1024)
                // Low-RAM devices (≤2GB): use 0.15 — larger cache reduces GC pressure
                // from rapid bitmap eviction during scrolling.
                // Mid-range devices (≤3GB): use 0.20 for decent image caching.
                // Normal devices (>3GB): use 0.25 for snappy image loading.
                val cachePercent = when {
                    totalRamMb <= 2048 -> 0.15
                    totalRamMb <= 3072 -> 0.20
                    else -> 0.25
                }
                MemoryCache.Builder()
                    .maxSizePercent(context, cachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .crossfade(false)
            .precision(coil3.size.Precision.INEXACT)
            // RCTV (MEM-01): images are hardware bitmaps (Coil's default), so their pixels live in
            // graphics memory, not in the app's native memory. On Android 9 a software bitmap's
            // pixels are native memory: with every image software, Sports reached 1.4 GB native and
            // the process 2.9 GB of address space (VmSize) with 800 MB still free on the TV, the
            // limit of a 32-bit app. Code that reads an image's pixels asks for software itself
            // (CollectionCardGlow, ClassicFocusGradientBackdrop, TmdbEntityBrowseScreen), and Coil
            // gives software bitmaps to transformations (sports logos, blur, guide logos) by itself.
            .allowHardware(true)
            .allowRgb565(imagePerformancePreferences.get().rgb565Enabled)
            // RCTV (MEM-01): on a TV with 2 GB or less (the Mi Box 4), 2 images decode at once
            // instead of 4. On Sports, a burst of logo and poster decodes took native memory from
            // 215 to 528 MB in one second, faster than any cleanup could follow.
            .bitmapFactoryMaxParallelism(
                if (((getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                        ?.let { manager -> ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem }
                        ?: Long.MAX_VALUE) <= 2048L * 1024 * 1024
                ) 2 else 4
            )
            // RCTV: every image shown is noted (how big it is in memory), so a close for memory says
            // which screen's images took it.
            .eventListener(object : coil3.EventListener() {
                // RCTV (MEM-09): image work, for what was going on while native memory grew.
                override fun decodeStart(request: coil3.request.ImageRequest, decoder: coil3.decode.Decoder, options: coil3.request.Options) {
                    com.nuvio.tv.core.diagnostics.NativeMemoryGuard.touch("images")
                    // RCTV (Sentry RCTV-TV-2, a crash inside Android's picture decoder on the Mi
                    // Box): which picture is decoding, so a next crash says which (never its address).
                    com.nuvio.tv.core.diagnostics.ImageDecodeNotes.decoding(
                        key = request,
                        data = request.data,
                        decoderName = decoder.javaClass.simpleName,
                        width = (options.size.width as? coil3.size.Dimension.Pixels)?.px,
                        height = (options.size.height as? coil3.size.Dimension.Pixels)?.px
                    )
                }

                override fun decodeEnd(
                    request: coil3.request.ImageRequest,
                    decoder: coil3.decode.Decoder,
                    options: coil3.request.Options,
                    result: coil3.decode.DecodeResult?
                ) {
                    com.nuvio.tv.core.diagnostics.ImageDecodeNotes.decoded(request)
                }

                override fun transformStart(request: coil3.request.ImageRequest, input: android.graphics.Bitmap) {
                    com.nuvio.tv.core.diagnostics.NativeMemoryGuard.touch("logos")
                }

                override fun onSuccess(request: coil3.request.ImageRequest, result: coil3.request.SuccessResult) {
                    runCatching {
                        com.nuvio.tv.core.diagnostics.SessionTrail.noteImage(
                            request.data.toString(),
                            result.image.width,
                            result.image.height
                        )
                    }
                }
            })
            .build()
    }
}
