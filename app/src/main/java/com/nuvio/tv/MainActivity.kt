package com.nuvio.tv

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Stars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.tv.ui.components.LocalStartupLoadingState
import com.nuvio.tv.ui.components.LocalStartupSplashEnabled
import com.nuvio.tv.ui.components.StartupLoadingState
import com.nuvio.tv.ui.components.StartupDestination
import com.nuvio.tv.ui.components.shouldShowStartupSplash
import com.nuvio.tv.ui.components.startupDestinationForRoute
import com.nuvio.tv.core.runtime.PluginRuntimeHooks
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import androidx.tv.material3.contentColorFor
import androidx.tv.material3.rememberDrawerState
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.nuvio.tv.R
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.auth.DeviceSessionRegistration
import com.nuvio.tv.core.deeplink.DeepLinkHandler
import com.nuvio.tv.core.deeplink.DeepLinkParser
import com.nuvio.tv.core.player.PlayerWindowBackdrop
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.sync.ProfileSyncService
import com.nuvio.tv.core.sync.StartupSyncService
import com.nuvio.tv.core.tracking.TrackingProgressRefreshCoordinator
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.data.local.AppOnboardingDataStore
import com.nuvio.tv.data.local.AuthSessionNoticeDataStore
import com.nuvio.tv.data.local.ExperienceModeDataStore
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.StartupAuthNotice
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.data.repository.MemberAccessRepository
import com.nuvio.tv.data.remote.supabase.AvatarRepository
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.CardDepthStyle
import com.nuvio.tv.domain.model.CosmeticEntitlement
import com.nuvio.tv.domain.model.DiscoverLocation
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.MemberAccess
import com.nuvio.tv.domain.model.ProfileBackgroundSelection
import com.nuvio.tv.domain.model.resolveProfileBackgroundSelection
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.resolveAppTheme
import com.nuvio.tv.domain.model.resolveCustomThemeColors
import com.nuvio.tv.domain.deeplink.AppDeepLink
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.ui.components.NuvioScrollDefaults
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.components.LocalCardDepthStyle
import com.nuvio.tv.ui.components.ProfileAvatarCircle
import com.nuvio.tv.ui.components.AppleHomeChrome
import com.nuvio.tv.ui.components.AppleTvColors
import com.nuvio.tv.ui.components.AppleTvType
import com.nuvio.tv.ui.navigation.NuvioNavHost
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.membership.LocalMemberAccess
import com.nuvio.tv.ui.screens.account.AuthQrSignInScreen
import com.nuvio.tv.ui.screens.addon.EssentialAddonSetupScreen
import com.nuvio.tv.ui.screens.profile.ProfileSelectionScreen
import com.nuvio.tv.ui.theme.NuvioComponents
import com.nuvio.tv.ui.theme.NuvioLayout
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioPrimitives
import com.nuvio.tv.ui.theme.NuvioRadii
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.ThemeColors
import com.nuvio.tv.ui.theme.accentBrush
import com.nuvio.tv.ui.theme.brandWordmarkResource
import com.nuvio.tv.ui.util.LocalFastHorizontalNavigationEnabled
import com.nuvio.tv.ui.util.LocalRecompositionHighlighterEnabled
import com.nuvio.tv.ui.util.rememberDrawerItemFocusRequesters
import com.nuvio.tv.updater.UpdateViewModel
import com.nuvio.tv.updater.ui.UpdateBannerHost
import dagger.hilt.android.AndroidEntryPoint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val LocalSidebarExpanded = compositionLocalOf { false }
val LocalContentFocusRequester = compositionLocalOf { FocusRequester.Default }

data class SplashBackground(
    val profileColorHex: String? = null,
    val backgroundUrl: String? = null,
    val backgroundCacheKey: String? = null,
    val skipGradient: Boolean = false,
    val brandWordmarkRes: Int? = null
)
val LocalSplashBackground = compositionLocalOf { SplashBackground() }

private const val SIDEBAR_AUTO_COLLAPSE_DELAY_MS = 3_000L

private const val MAX_SUPPORTED_FONT_SCALE = 1.15f
private const val STILL_WATCHING_AFTER_MS = 4L * 60 * 60 * 1000
/** RCTV: how often the website's messages are looked for while the app is on screen. */
private const val ANNOUNCEMENTS_CHECK_MS = 2L * 60 * 1000

data class DrawerItem(
    val route: String,
    val label: String,
    val iconRes: Int? = null,
    val icon: ImageVector? = null
)

private data class MainUiPrefs(
    val theme: AppTheme = AppTheme.WHITE,
    val customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    val memberAccess: MemberAccess = MemberAccess.None,
    val font: AppFont = AppFont.INTER,
    val amoledMode: Boolean = false,
    val amoledSurfacesMode: Boolean = false,
    val hasChosenLayout: Boolean? = null,
    val experienceMode: ExperienceMode? = null,
    val experienceModeLoaded: Boolean = false,
    val addonSetupSkipped: Boolean = false,
    val sidebarCollapsed: Boolean = false,
    val modernSidebarEnabled: Boolean = false,
    val modernSidebarBlurPref: Boolean = true,
    val discoverLocation: DiscoverLocation? = null,
    val smoothBringIntoViewEnabled: Boolean = true,
    val fastHorizontalNavigationEnabled: Boolean = false,
    val composeHighlighterEnabled: Boolean = false,
    val settingsUiStyle: SettingsUiStyle = SettingsUiStyle.GLASS,
    val cardDepthStyle: CardDepthStyle = CardDepthStyle()
)

@AndroidEntryPoint
open class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeDataStore: ThemeDataStore

    @Inject
    lateinit var layoutPreferenceDataStore: LayoutPreferenceDataStore

    @Inject
    lateinit var experienceModeDataStore: ExperienceModeDataStore

    @Inject
    lateinit var memberAccessRepository: MemberAccessRepository

    @Inject
    lateinit var addonRepository: AddonRepository

    @Inject
    lateinit var trackingProgressRefreshCoordinator: TrackingProgressRefreshCoordinator

    @Inject
    lateinit var startupSyncService: StartupSyncService

    @Inject
    lateinit var androidTvChannelSyncService: com.nuvio.tv.core.sync.androidtv.AndroidTvChannelSyncService

    @Inject
    lateinit var profileSyncService: ProfileSyncService

    @Inject
    lateinit var profileManager: ProfileManager

    @Inject
    lateinit var authManager: AuthManager

    @Inject
    lateinit var deviceSessionRegistration: DeviceSessionRegistration

    @Inject
    lateinit var authSessionNoticeDataStore: AuthSessionNoticeDataStore

    @Inject
    lateinit var appOnboardingDataStore: AppOnboardingDataStore

    @Inject
    lateinit var avatarRepository: AvatarRepository

    @Inject
    lateinit var profileBackgroundRepository: com.nuvio.tv.data.remote.supabase.ProfileBackgroundRepository

    @Inject
    lateinit var trailerPlayerPool: com.nuvio.tv.core.player.TrailerPlayerPool

    @Inject
    lateinit var externalPlaybackTracker: com.nuvio.tv.core.player.ExternalPlaybackTracker

    @Inject
    lateinit var deepLinkHandler: DeepLinkHandler

    /** RCTV (owner, 23 Dec 2026): the remote's microphone inside RCTV (made only when it's on). */
    @Inject
    lateinit var voiceController: dagger.Lazy<com.nuvio.tv.core.voice.VoiceController>

    @Inject
    lateinit var titleArtService: com.nuvio.tv.core.tmdb.TmdbTitleArtService

    @Inject
    lateinit var rowLayoutRepository: com.nuvio.tv.data.layout.RowLayoutRepository

    @Inject
    lateinit var liveTvGuideLoader: com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader

    /** RCTV Control: this TV's activation and its account's plan (Light or Full). */
    @Inject
    lateinit var rctvAccess: com.nuvio.tv.core.rctvcontrol.RctvAccessManager

    /** RCTV Control: the account's profiles, the same on every TV. */
    @Inject
    lateinit var rctvProfileSync: com.nuvio.tv.core.rctvcontrol.RctvProfileSyncService

    /** RCTV (owner): the channel the app was left on (it opens on it again). */
    @Inject
    lateinit var liveTvDataStore: com.nuvio.tv.data.local.LiveTvDataStore

    /**
     * RCTV (owner: "no puede volver a pasar"; Julio's TV upstairs, off, still counted as watching):
     * what's told as the app leaves goes on after it's gone (not tied to this screen).
     */
    private val leavingScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * RCTV (owner: "si se apaga la cajita, la aplicación salga de la aplicación"): the box or the TV
     * off, or the box asleep: nothing keeps playing or holding a connection, and the app closes.
     * Opening it again, it goes back to the channel it was on (or that minute of its recording).
     */
    private val screenOffReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            letGoOfPlayback()
            if (!isFinishing) finishAndRemoveTask()
        }
    }

    /**
     * RCTV (owner, 24 Dec 2026): the remote's Google button while RCTV is open. Android TV gives it
     * to Google first; the "RCTV Mic Button" (turned on in the TV's Accessibility settings) brings
     * RCTV back in front and says so here, and RCTV listens. Which Google window it was goes to the
     * log and to Sentry (MicButtonNotes). Only this app can send it (not exported).
     */
    private val micFromGoogleReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            val sent = intent ?: return
            val action = sent.action ?: return
            val taken = action == com.nuvio.tv.core.voice.MicButtonWatcher.ACTION_MIC
            if (!taken && action != com.nuvio.tv.core.voice.MicButtonWatcher.ACTION_SEEN) return
            val from = sent.getStringExtra(com.nuvio.tv.core.voice.MicButtonWatcher.EXTRA_FROM).orEmpty()
            val window = sent.getStringExtra(com.nuvio.tv.core.voice.MicButtonWatcher.EXTRA_WINDOW).orEmpty()
            val moved = sent.getBooleanExtra(com.nuvio.tv.core.voice.MicButtonWatcher.EXTRA_MOVED, false)
            Log.i("RctvVoice", "MIC_KEY: google window ${if (taken) "taken" else "seen"} $from/$window moved=$moved")
            com.nuvio.tv.core.voice.MicButtonNotes.note(taken, from, window, moved)
            if (taken && com.nuvio.tv.core.voice.VoiceControl.ENABLED) voiceController.get().onMicFromGoogle()
        }
    }

    /**
     * RCTV (owner): the TV turned off with the box left on can't be seen by the app: after 4 hours
     * without a button press while something plays, "Are you still watching?"; no answer in 60
     * seconds and everything stops and the app closes (as with the box off).
     */
    @Volatile private var lastPressAt = System.currentTimeMillis()

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastPressAt = System.currentTimeMillis()
        com.nuvio.tv.ui.components.StillWatching.answered()
    }

    /**
     * RCTV (owner, 16 Dec: "que salga en medio de todos sin tener que irse de la app"): a message
     * published on the website reaches a TV that's already on within a couple of minutes, whatever
     * it's showing.
     */
    private fun watchForAnnouncements() {
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    kotlinx.coroutines.delay(ANNOUNCEMENTS_CHECK_MS)
                    rctvPublicFiles.refresh()
                }
            }
        }
    }

    private fun watchForNobodyThere() {
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    kotlinx.coroutines.delay(60_000L)
                    val idle = System.currentTimeMillis() - lastPressAt
                    if (idle < STILL_WATCHING_AFTER_MS || !rctvAccess.isWatching()) continue
                    if (com.nuvio.tv.ui.components.StillWatching.ask()) {
                        lastPressAt = System.currentTimeMillis()
                    } else {
                        letGoOfPlayback()
                        if (!isFinishing) finishAndRemoveTask()
                        return@repeatOnLifecycle
                    }
                }
            }
        }
    }

    /** Everything this TV plays lets go: the minimized playback, and the account's count of it. */
    private fun letGoOfPlayback() {
        com.nuvio.tv.core.playback.PlaybackSession.stopMinimized()
        rctvAccess.releaseAllPlayback()
        val leftAt = System.currentTimeMillis()
        leavingScope.launch { runCatching { liveTvDataStore.noteResumeLeftAt(leftAt) } }
    }

    /** RCTV: watched, in the Library, in the IMDb watchlist, for the marks on every thumbnail. */
    @Inject
    lateinit var titleStatusService: com.nuvio.tv.core.titlestatus.TitleStatusService

    /** RCTV Control: the public files the owner publishes (Streaming Services order, announcements). */
    @Inject
    lateinit var rctvPublicFiles: com.nuvio.tv.core.rctvcontrol.RctvPublicFiles

    /** RCTV redesign (owner, team page "Notify Me"): the notice when a team's game is about to start. */
    @Inject
    lateinit var teamGameAlerts: com.nuvio.tv.ui.screens.sports.TeamGameAlerts

    @Inject
    lateinit var rctvHomeBanners: com.nuvio.tv.core.rctvcontrol.RctvHomeBanners

    /** RCTV Control: the account's addons (LatinoDebrid, Addon LATAM) on the profile watching. */
    @Inject
    lateinit var rctvManagedAddons: com.nuvio.tv.core.rctvcontrol.RctvManagedAddons

    /** RCTV Control (owner, 29 Dec 2026): the account's plugins, only from the website. */
    @Inject
    lateinit var rctvManagedPlugins: com.nuvio.tv.core.rctvcontrol.RctvManagedPlugins

    /** RCTV Control: each profile's library, watched titles and progress in its account (not Nuvio's cloud). */
    @Inject
    lateinit var rctvWatchSync: com.nuvio.tv.core.rctvcontrol.RctvWatchSync

    /** RCTV (owner): each profile's favorites (sports, teams, channels, IMDb link...) in its account too. */
    @Inject
    lateinit var rctvProfilePrefs: com.nuvio.tv.core.rctvcontrol.RctvProfilePrefsSync

    /** RCTV: what loads behind "Creating Your Experience" (Live TV channels and guide, sports). */
    @Inject
    lateinit var experiencePreparer: com.nuvio.tv.core.rctvcontrol.RctvExperiencePreparer

    /** RCTV (owner): "Please Update Your Experience" a day after everything last loaded. */
    @Inject
    lateinit var experienceUpdater: com.nuvio.tv.core.rctvcontrol.RctvExperienceUpdater

    /** RCTV (owner): the bug report system (its list shows over any screen). */
    @Inject
    lateinit var bugReports: com.nuvio.tv.core.bugreport.BugReports

    /** RCTV: the profiles of this TV that already went through "Customize your experience". */
    @Inject
    lateinit var rctvCustomize: com.nuvio.tv.core.rctvcontrol.RctvCustomizeStore

    private val pendingDeepLinkUrl = MutableStateFlow<String?>(null)
    private val pendingLaunchIntent = MutableStateFlow<Intent?>(null)

    private lateinit var jankStats: JankStats

    /** Activity-level launcher for external video players. Survives all navigation changes. */
    private val externalPlayerLauncher = registerForActivityResult(
        com.nuvio.tv.core.player.ExternalPlayerResultContract()
    ) { result ->
        Log.d("MainActivity", "External player ActivityResult: $result")
        externalPlaybackTracker.onActivityResult(result)
    }

    /** True until the first onResume after onCreate completes. */
    private var isFirstResumeAfterCreate = false

    @OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun attachBaseContext(newBase: Context) {
        val tag = LocaleCache.localeTag.takeIf { it != LocaleCache.UNSET }

        if (!tag.isNullOrEmpty()) {
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            super.attachBaseContext(newBase.createConfigurationContext(config))
        } else {
            // Cache not ready yet (very early cold start) — use system locale
            // The IO coroutine in Application.onCreate will finish before any activity
            // is usually created, but if not, we just use system locale until next launch
            super.attachBaseContext(newBase)
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        isFirstResumeAfterCreate = true
        window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))

        // Wire the Activity-level launcher to the tracker
        externalPlaybackTracker.activityLauncher = externalPlayerLauncher

        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                android.content.IntentFilter(Intent.ACTION_SCREEN_OFF),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                micFromGoogleReceiver,
                android.content.IntentFilter(com.nuvio.tv.core.voice.MicButtonWatcher.ACTION_MIC).apply {
                    addAction(com.nuvio.tv.core.voice.MicButtonWatcher.ACTION_SEEN)
                },
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        watchForNobodyThere()
        watchForAnnouncements()
        teamGameAlerts.start(lifecycleScope)

        // The Live TV guide loads in the background, so the Guide and the channels' pages (from
        // Home's Top Channels) open at once.
        liveTvGuideLoader.prewarm()

        // RCTV: bug reports that couldn't go before (offline, or no service connected yet).
        bugReports.retryPendingSoon()

        PluginRuntimeHooks.onActivityCreate(this)

        window?.decorView?.post {
            val snapshot = com.nuvio.tv.core.player.DisplayCapabilities.detect(this)
            com.nuvio.tv.core.player.DisplayCapabilities.logSummary(snapshot)
        }

        // Extract extras set by the Continue Watching launcher channel preview programs.
        val launchContentId = intent?.getStringExtra("contentId")
        val launchContentType = intent?.getStringExtra("contentType")
        val launchMode = intent?.getStringExtra("launchMode")
        val launchVideoId = intent?.getStringExtra("videoId")
        val launchName = intent?.getStringExtra("name")
        val launchPoster = intent?.getStringExtra("poster")
        val launchBackdrop = intent?.getStringExtra("backdrop")
        val launchLogo = intent?.getStringExtra("logo")
        val launchSeason = intent?.getIntExtra("season", -1)?.takeIf { it >= 0 }
        val launchEpisode = intent?.getIntExtra("episode", -1)?.takeIf { it >= 0 }
        val launchEpisodeTitle = intent?.getStringExtra("episodeTitle")
        captureDeepLinkIntent(intent)

        // RCTV Control: the account's plan stays current while the app is on screen (on opening,
        // every few minutes, and when a trial ends).
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                launch { rctvAccess.keepCurrent() }
                // The account's profiles and addons follow the website.
                launch { rctvProfileSync.run() }
                launch { rctvManagedAddons.run() }
                launch { rctvManagedPlugins.run() }
                // The library, watched titles and progress follow the account on every TV.
                launch { rctvWatchSync.run() }
                // And the profile's favorites: sports, leagues, teams, games, channels, IMDb link.
                launch { rctvProfilePrefs.run() }
            }
        }

        setContent {
            // Every horizontal card in the app finds its title art (TMDB backdrop with the name on it),
            // and every row follows the website's layout (vertical or horizontal).
            val rowLayout by rowLayoutRepository.config.collectAsState()
            val rctvAccessState by rctvAccess.state.collectAsState()
            val rctvPlan = rctvAccessState.plan
            // RCTV: a Kids profile (movies and shows up to 13, family and kids channels, no Sports).
            val kidsProfileActive by profileManager.kidsProfileActive.collectAsState()
            val titleStatus by titleStatusService.status.collectAsState()
            // RCTV Control: the website's Home banners this profile sees now.
            val homeBannersNow by rctvHomeBanners.visible.collectAsState()
            CompositionLocalProvider(
                com.nuvio.tv.ui.components.LocalTitleStatus provides titleStatus,
                com.nuvio.tv.ui.components.LocalTitleArtResolver provides titleArtService,
                com.nuvio.tv.ui.components.LocalRowLayout provides rowLayout,
                com.nuvio.tv.ui.components.LocalRctvPlan provides rctvPlan,
                com.nuvio.tv.ui.components.LocalKidsProfile provides kidsProfileActive,
                // Movies & TV's banners (the new Home's, "main_...", are its own).
                com.nuvio.tv.ui.components.LocalRctvHomeBanners provides homeBannersNow.filterNot { it.afterRow.startsWith("main_") },
                com.nuvio.tv.ui.components.LocalRctvAccess provides rctvAccess
            ) {
            var hasSelectedProfileThisSession by rememberSaveable { mutableStateOf(false) }
            var startupSession by remember { mutableIntStateOf(0) }
            // Triggered immediately on profile click (before system confirms selection).
            var splashTriggered by remember { mutableStateOf(false) }
            // Overrides splash background with the currently focused profile
            // so the splash matches the profile selection background.
            var focusedSplashColor by remember { mutableStateOf<String?>(null) }
            var focusedSplashBgUrl by remember { mutableStateOf<String?>(null) }
            var focusedSplashCacheKey by remember { mutableStateOf<String?>(null) }
            var focusedSplashTheme by remember { mutableStateOf<AppTheme?>(null) }
            var onboardingCompletedThisSession by remember { mutableStateOf(false) }
            var onboardingProfileSyncInProgress by remember { mutableStateOf(false) }
            val hasSeenAuthQrFlow = remember(appOnboardingDataStore) {
                appOnboardingDataStore.hasSeenAuthQrOnFirstLaunch.map<Boolean, Boolean?> { it }
            }
            val hasSeenAuthQrOnFirstLaunch by hasSeenAuthQrFlow.collectAsState(initial = null)
            val authState by authManager.authState.collectAsState()
            val context = LocalContext.current

            LaunchedEffect(authSessionNoticeDataStore, context) {
                authSessionNoticeDataStore.pendingNotice.collect { notice ->
                    if (notice == StartupAuthNotice.NUVIO) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                            context,
                            context.getString(R.string.auth_notice_nuvio_logged_out),
                            Toast.LENGTH_LONG
                        ).show()
                        authSessionNoticeDataStore.consumeNotice(notice)
                    }
                }
            }

            LaunchedEffect(hasSeenAuthQrOnFirstLaunch, authState) {
                if (hasSeenAuthQrOnFirstLaunch == false && authState is AuthState.FullAccount) {
                    appOnboardingDataStore.setHasSeenAuthQrOnFirstLaunch(true)
                    onboardingCompletedThisSession = true
                }
            }

            val activeProfileId by profileManager.activeProfileId.collectAsState()
            val startupSplashEnabled by profileManager.startupSplashEnabled.collectAsState()
            val startupLoadingState = remember(activeProfileId, startupSession) { StartupLoadingState() }
            // RCTV: "Creating Your Experience" is on the screen (Home loads behind it).
            var startupCovering by remember { mutableStateOf(false) }
            val profiles by profileManager.profiles.collectAsState()
            val hasEverSelectedProfile by profileManager.hasEverSelectedProfile.collectAsState()
            val rememberLastProfileEnabled by profileManager.rememberLastProfileEnabled.collectAsState()
            val activeProfile = remember(activeProfileId, profiles) {
                profiles.firstOrNull { it.id == activeProfileId }
            }
            var profilePinStates by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
            // RCTV (owner's design): the first time a profile opens on this TV with the Full plan,
            // "Customize your experience" (leagues, teams, networks, series) before Home. Decided
            // once each time a profile opens (null: not yet).
            val customizeDone by rctvCustomize.done.collectAsState()
            // RCTV (owner): a profile that already went through it on another TV of the account
            // doesn't again: its favorites are read from the account first (a few seconds at most).
            val profilePrefsChecked by rctvProfilePrefs.checked.collectAsState()
            // RCTV (owner): the account's profiles (and the profile last used) are on this TV before
            // any profile opens, so it never opens one and then changes to another.
            val accountProfilesReady by rctvProfileSync.ready.collectAsState()
            val activeProfileLoaded by profileManager.activeProfileReady.collectAsState()
            var customizeNow by remember(activeProfileId, startupSession) { mutableStateOf<Boolean?>(null) }

            // RCTV (owner): on an RCTV account, its profiles' PINs (kept on the TV too, so a locked
            // profile asks for its PIN from the moment the app opens).
            val rctvPinSlots by rctvAccess.pinSlots.collectAsState()
            LaunchedEffect(authState, profiles, rctvPinSlots, rctvAccessState.needsActivation) {
                if (!rctvAccessState.needsActivation) {
                    profilePinStates = profiles.associate { it.id to (it.id in rctvPinSlots) }
                } else if (authState is AuthState.FullAccount) {
                    profileSyncService.pullProfileLockStates()
                        .onSuccess { profilePinStates = it }
                        .onFailure { profilePinStates = emptyMap() }
                } else {
                    profilePinStates = emptyMap()
                }
            }

            val activeProfileHasPin = remember(activeProfileId, profilePinStates) {
                profilePinStates[activeProfileId] == true
            }

            var profileSwitchedManually by remember { mutableStateOf(false) }
            // Set when the profile photo in the menu is pressed: show "Who's watching?" even
            // with a single profile (that screen can also add profiles).
            var forceProfileSelection by remember { mutableStateOf(false) }
            // RCTV (owner): a TV that just joined an account starts on "Who's watching?" (to choose
            // and name the profile) before anything else.
            val freshRctvAccount by rctvAccess.freshAccount.collectAsState()
            val shouldAutoSelectProfile = rememberLastProfileEnabled &&
                hasEverSelectedProfile && !activeProfileHasPin &&
                !hasSelectedProfileThisSession && !profileSwitchedManually && !freshRctvAccount
            if (shouldAutoSelectProfile && !splashTriggered) {
                splashTriggered = true
                hasSelectedProfileThisSession = true
            }
            LaunchedEffect(shouldAutoSelectProfile) {
                if (shouldAutoSelectProfile) {
                    if (authManager.authState.value is AuthState.FullAccount) {
                        startupSyncService.requestSyncNow()
                    }
                    // Preload profile background catalog so the splash can show it
                    activeProfile?.profileBackgroundId?.let {
                        profileBackgroundRepository.loadSelectedAndPreload(it)
                    }
                }
            }

            var avatarCatalog by remember { mutableStateOf(emptyList<com.nuvio.tv.data.remote.supabase.AvatarCatalogItem>()) }
            val avatarMemberAccess by memberAccessRepository.access.collectAsState()
            val hasProfileAvatarAccess = avatarMemberAccess.entitlements
                .includes(CosmeticEntitlement.PROFILE_AVATARS)

            LaunchedEffect(hasProfileAvatarAccess) {
                avatarCatalog = runCatching {
                    avatarRepository.getAvatarCatalog(hasProfileAvatarAccess)
                }
                    .getOrDefault(emptyList())
            }

            val activeProfileAvatarImageUrl = remember(activeProfile, avatarCatalog) {
                activeProfile?.avatarUrl?.takeIf { it.isNotBlank() }
                    ?: activeProfile?.avatarId?.let { avatarRepository.getAvatarImageUrl(it, avatarCatalog) }
            }

            val mainUiPrefsFlow = remember(
                activeProfileId,
                startupSession,
                themeDataStore,
                layoutPreferenceDataStore,
                experienceModeDataStore,
                memberAccessRepository
            ) {
                val activeThemeFlow = combine(
                    themeDataStore.themeSelection,
                    memberAccessRepository.access
                ) { selection, memberAccess ->
                    selection.copy(
                        theme = resolveAppTheme(selection.theme, memberAccess.entitlements),
                        customColors = resolveCustomThemeColors(selection.customColors, memberAccess.tier)
                    ) to memberAccess
                }
                // Group flows into two batches to reduce intermediate flow allocations.
                // Each batch uses a single combine() instead of chaining .combine() calls,
                // which avoids N intermediate flow objects and redundant emissions on startup.
                val themeAndExperienceFlow = combine(
                    activeThemeFlow,
                    themeDataStore.selectedFont,
                    themeDataStore.amoledMode,
                    themeDataStore.amoledSurfacesMode,
                    experienceModeDataStore.mode,
                ) { themeAndAccess, font, amoledMode, amoledSurfacesMode, experienceMode ->
                    MainUiPrefs(
                        theme = themeAndAccess.first.theme ?: AppTheme.WHITE,
                        customThemeColors = themeAndAccess.first.customColors,
                        memberAccess = themeAndAccess.second,
                        font = font,
                        amoledMode = amoledMode,
                        amoledSurfacesMode = amoledSurfacesMode,
                        experienceMode = experienceMode,
                        experienceModeLoaded = true,
                    )
                }
                val layoutAndFeaturesFlow = combine(
                    layoutPreferenceDataStore.hasChosenLayout,
                    layoutPreferenceDataStore.sidebarCollapsedByDefault,
                    layoutPreferenceDataStore.modernSidebarEnabled,
                    layoutPreferenceDataStore.modernSidebarBlurEnabled,
                    layoutPreferenceDataStore.discoverLocation,
                ) { hasChosenLayout, sidebarCollapsed, modernSidebarEnabled, modernSidebarBlurPref, discoverLocation ->
                    MainUiPrefs(
                        hasChosenLayout = hasChosenLayout,
                        sidebarCollapsed = sidebarCollapsed,
                        modernSidebarEnabled = modernSidebarEnabled,
                        modernSidebarBlurPref = modernSidebarBlurPref,
                        discoverLocation = discoverLocation,
                    )
                }
                val extraFeaturesFlow = combine(
                    experienceModeDataStore.addonSetupSkipped,
                    layoutPreferenceDataStore.smoothBringIntoViewEnabled,
                    layoutPreferenceDataStore.fastHorizontalNavigationEnabled,
                    layoutPreferenceDataStore.composeHighlighterEnabled,
                    themeDataStore.settingsUiStyle,
                ) { addonSetupSkipped, smoothBringIntoView, fastHorizontalNav, composeHighlighter, settingsUiStyle ->
                    MainUiPrefs(
                        addonSetupSkipped = addonSetupSkipped,
                        smoothBringIntoViewEnabled = smoothBringIntoView,
                        fastHorizontalNavigationEnabled = fastHorizontalNav,
                        composeHighlighterEnabled = composeHighlighter,
                        settingsUiStyle = settingsUiStyle,
                    )
                }
                combine(
                    themeAndExperienceFlow,
                    layoutAndFeaturesFlow,
                    extraFeaturesFlow,
                    layoutPreferenceDataStore.cardDepthStyle
                ) { themePrefs, layoutPrefs, extraPrefs, cardDepthStyle ->
                    themePrefs.copy(
                        hasChosenLayout = layoutPrefs.hasChosenLayout,
                        sidebarCollapsed = layoutPrefs.sidebarCollapsed,
                        modernSidebarEnabled = layoutPrefs.modernSidebarEnabled,
                        modernSidebarBlurPref = layoutPrefs.modernSidebarBlurPref,
                        discoverLocation = layoutPrefs.discoverLocation,
                        addonSetupSkipped = extraPrefs.addonSetupSkipped,
                        smoothBringIntoViewEnabled = extraPrefs.smoothBringIntoViewEnabled,
                        fastHorizontalNavigationEnabled = extraPrefs.fastHorizontalNavigationEnabled,
                        composeHighlighterEnabled = extraPrefs.composeHighlighterEnabled,
                        settingsUiStyle = extraPrefs.settingsUiStyle,
                        cardDepthStyle = cardDepthStyle
                    )
                }
            }
            val mainUiPrefs by key(activeProfileId, startupSession) {
                mainUiPrefsFlow.collectAsState(initial = MainUiPrefs(hasChosenLayout = null))
            }
            val installedAddons by key(activeProfileId, startupSession) {
                remember(addonRepository) {
                    addonRepository.getInstalledAddons()
                }.collectAsState(initial = null)
            }
            val discoverLocation = mainUiPrefs.discoverLocation

            NuvioTheme(
                appTheme = mainUiPrefs.theme,
                customThemeColors = mainUiPrefs.customThemeColors,
                appFont = mainUiPrefs.font,
                amoledMode = mainUiPrefs.amoledMode,
                amoledSurfacesMode = mainUiPrefs.amoledSurfacesMode,
                settingsUiStyle = mainUiPrefs.settingsUiStyle
            ) {
                // RCTV: the app closed on an error last time: what it was, once.
                var lastCrash by remember { mutableStateOf<String?>(null) }
                // RCTV: the error was a helper's (the subtitle sync's sound reader): the app kept going.
                var lastCrashHelper by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    // Read off the main thread (a frozen app's trace is a file).
                    var helperProblem = false
                    lastCrash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val crash = com.nuvio.tv.core.diagnostics.CrashLog.take(context)
                            ?: com.nuvio.tv.core.diagnostics.CrashLog.takeLastExit(context)
                        // RCTV: a close with no error kept: where the app was and how its memory stood.
                        val trail = com.nuvio.tv.core.diagnostics.SessionTrail.takeUnexpectedEnd()
                        // RCTV (owner, the SHIELD: a close for memory came with only its reason):
                        // the last notes, whatever they say of the app, when the system gave a reason.
                        val notes = com.nuvio.tv.core.diagnostics.SessionTrail.takeLastNotes()
                        val shown = if (crash == null) {
                            trail
                        } else if (trail != null && (
                                com.nuvio.tv.core.diagnostics.CrashLog.isSystemExit(crash) ||
                                    // RCTV (owner, out of memory with no trace): where it was, what
                                    // played and how the memory stood say what filled it.
                                    crash.contains("OutOfMemoryError")
                                )
                        ) {
                            crash + "\n" + trail.lines().drop(2).joinToString("\n")
                        } else if (notes != null && com.nuvio.tv.core.diagnostics.CrashLog.isSystemExit(crash)) {
                            crash + "\n" + notes
                        } else {
                            crash
                        }
                        // RCTV: kept for a bug report ("App crashed / Closed unexpectedly").
                        shown?.let { com.nuvio.tv.core.diagnostics.CrashLog.keepForReports(context, it) }
                        // RCTV (owner): nothing closed the app: a helper's error, with all its detail.
                        val toShow = shown ?: com.nuvio.tv.core.diagnostics.CrashLog.takeHelperProblem(context)
                            ?.also { helperProblem = true }
                        // RCTV (owner: "every error in Sentry"): what the TV shows goes there too
                        // (a close the system made with no error never reaches it otherwise).
                        toShow?.let { com.nuvio.tv.core.diagnostics.CrashReportsToSentry.send(it, helper = helperProblem) }
                        toShow
                    }
                    lastCrashHelper = helperProblem
                }
                lastCrash?.let { trace ->
                    com.nuvio.tv.ui.components.CrashReportDialog(
                        trace = trace,
                        onDismiss = { lastCrash = null },
                        appKeptGoing = lastCrashHelper
                    )
                }
                val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
                val bringIntoViewSpec = if (mainUiPrefs.smoothBringIntoViewEnabled) {
                    NuvioScrollDefaults.smoothScrollSpec
                } else {
                    defaultBringIntoViewSpec
                }
                val systemDensity = LocalDensity.current
                val clampedFontScaleDensity = remember(systemDensity) {
                    Density(
                        density = systemDensity.density,
                        fontScale = systemDensity.fontScale.coerceAtMost(MAX_SUPPORTED_FONT_SCALE)
                    )
                }
                val highlighterEnabled = BuildConfig.IS_DEBUG_BUILD && mainUiPrefs.composeHighlighterEnabled
                com.nuvio.tv.ui.util.RecompositionHighlighterFlag.enabled = highlighterEnabled
                val profileBgSelection = resolveProfileBackgroundSelection(
                    profile = activeProfile,
                    entitlements = mainUiPrefs.memberAccess.entitlements
                )
                val profileBgCatalog by profileBackgroundRepository.catalog.collectAsState()
                // Cache splash background in SharedPreferences so the splash
                // can show the correct background on cold start when
                // "remember last profile" skips the profile selection screen.
                val splashPrefs = remember {
                    context.getSharedPreferences("startup_splash", android.content.Context.MODE_PRIVATE)
                }
                val splashPreferencesReady = mainUiPrefs.hasChosenLayout != null && mainUiPrefs.experienceModeLoaded
                val splashBackground = remember(
                    profileBgSelection, profileBgCatalog, activeProfile, activeProfileId,
                    focusedSplashColor, focusedSplashBgUrl, focusedSplashCacheKey,
                    focusedSplashTheme, splashPreferencesReady, mainUiPrefs.theme
                ) {
                    val bgUrl = when (profileBgSelection) {
                        is ProfileBackgroundSelection.Custom -> profileBgSelection.url
                        is ProfileBackgroundSelection.Catalog -> {
                            profileBgCatalog.firstOrNull { it.id == profileBgSelection.id }
                                ?.imageFile?.toURI()?.toString()
                        }
                        else -> null
                    }
                    val colorHex = activeProfile?.avatarColorHex
                    // Only overwrite bg_url when we have a real value or when
                    // we know the profile has no background at all.
                    if (splashPreferencesReady && colorHex != null) {
                        splashPrefs.edit().putString("color_$activeProfileId", colorHex).apply()
                    }
                    if (splashPreferencesReady && bgUrl != null) {
                        splashPrefs.edit()
                            .putString("bg_url_$activeProfileId", bgUrl)
                            .apply()
                    } else if (splashPreferencesReady && profileBgSelection == null && activeProfile != null) {
                        splashPrefs.edit()
                            .remove("bg_url_$activeProfileId")
                            .apply()
                    }
                    val activeTheme = mainUiPrefs.theme
                    if (splashPreferencesReady && activeTheme != AppTheme.WHITE) {
                        splashPrefs.edit().putString("theme_$activeProfileId", activeTheme.name).apply()
                    } else if (splashPreferencesReady) {
                        splashPrefs.edit().remove("theme_$activeProfileId").apply()
                    }
                    // Fall back to cached values only on cold start (no focused override)
                    val hasFocusedOverride = focusedSplashColor != null
                    val fallbackColor = if (colorHex == null && !hasFocusedOverride) splashPrefs.getString("color_$activeProfileId", null) else null
                    val fallbackBg = if (
                        bgUrl == null && !hasFocusedOverride && (!splashPreferencesReady || profileBgSelection != null)
                    ) splashPrefs.getString("bg_url_$activeProfileId", null) else null
                    val resolvedBgUrl = if (hasFocusedOverride) focusedSplashBgUrl else (bgUrl ?: fallbackBg)
                    val skipGradient = !hasFocusedOverride && resolvedBgUrl == null &&
                        profileBgSelection is ProfileBackgroundSelection.Catalog
                    // Resolve branded logo: focused theme (profile screen) > active theme > cached theme > default
                    val resolvedTheme = focusedSplashTheme
                        ?: activeTheme.takeIf { splashPreferencesReady }
                        ?: splashPrefs.getString("theme_$activeProfileId", null)
                            ?.let { name -> AppTheme.entries.firstOrNull { it.name == name } }
                        ?: AppTheme.WHITE
                    SplashBackground(
                        profileColorHex = if (hasFocusedOverride) focusedSplashColor else (colorHex ?: fallbackColor),
                        backgroundUrl = resolvedBgUrl,
                        backgroundCacheKey = if (hasFocusedOverride) focusedSplashCacheKey else when (profileBgSelection) {
                            is ProfileBackgroundSelection.Catalog -> profileBgCatalog
                                .firstOrNull { it.id == profileBgSelection.id }
                                ?.let { "profile-background-${it.id}-v${it.assetVersion}" }
                            is ProfileBackgroundSelection.Custom -> "custom-profile-background-${profileBgSelection.url}"
                            null -> null
                        },
                        skipGradient = skipGradient,
                        brandWordmarkRes = resolvedTheme.brandWordmarkResource
                    )
                }
                CompositionLocalProvider(
                    LocalDensity provides clampedFontScaleDensity,
                    LocalBringIntoViewSpec provides bringIntoViewSpec,
                    LocalFastHorizontalNavigationEnabled provides mainUiPrefs.fastHorizontalNavigationEnabled,
                    LocalRecompositionHighlighterEnabled provides highlighterEnabled,
                    LocalCardDepthStyle provides mainUiPrefs.cardDepthStyle,
                    LocalMemberAccess provides mainUiPrefs.memberAccess,
                    com.nuvio.tv.core.player.LocalTrailerPlayerPool provides trailerPlayerPool,
                    LocalSplashBackground provides splashBackground,
                    LocalStartupLoadingState provides startupLoadingState,
                    LocalStartupSplashEnabled provides startupSplashEnabled,
                    com.nuvio.tv.ui.components.LocalStartupCovering provides startupCovering
                ) {
                val transparentPlayerBackdrop = PlayerWindowBackdrop.isTransparentRequested
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    colors = SurfaceDefaults.colors(
                        containerColor = if (transparentPlayerBackdrop) {
                            Color.Transparent
                        } else {
                            NuvioTheme.colors.Background
                        },
                        contentColor = contentColorFor(NuvioTheme.colors.Background)
                    )
                ) {
                    // Wrap everything in a Box. This prevents any black flash between
                    // profile selection and the home content
                    // RCTV: while "Creating Your Experience" covers Home, the remote does nothing
                    // (nothing opens unseen behind it).
                    // RCTV: "Updating Your Experience…" too; Back there lets it finish behind.
                    val updatingProgress by experienceUpdater.progress.collectAsState()
                    Box(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                        if (updatingProgress != null) {
                            if (event.key == androidx.compose.ui.input.key.Key.Back &&
                                event.type == androidx.compose.ui.input.key.KeyEventType.KeyUp
                            ) {
                                experienceUpdater.hide()
                            }
                            true
                        } else {
                            startupCovering
                        }
                    }) {

                    var startupDestination = StartupDestination.Loading
                    val surfaceContentReady = hasSeenAuthQrOnFirstLaunch != null &&
                        authState !is AuthState.Loading

                    if (!surfaceContentReady) {
                        // Still loading auth state; nothing to show yet.
                    } else if (rctvAccessState.needsActivation || rctvAccessState.locked) {
                        // RCTV Control: first the account's code; its plan decides the menus. RCTV
                        // redesign (owner): also each time the app opens with "Remember my code" off.
                        startupDestination = StartupDestination.Setup
                        com.nuvio.tv.ui.screens.account.RctvActivationScreen(
                            onActivate = { code, remember -> rctvAccess.enter(code, remember) },
                            onBackPress = { finish() }
                        )
                    } else if (!(accountProfilesReady && activeProfileLoaded)) {
                        // RCTV (owner): a few seconds at most, on the same screen the app opens with.
                        startupDestination = StartupDestination.Setup
                        com.nuvio.tv.ui.components.RctvExperienceScreen(progress = 0f)
                    } else {
                    // RCTV (owner): after the account's code, straight to the profiles: no Nuvio
                    // sign-in page (the account, its profiles and its library are RCTV's website's).

                    val shouldShowProfileSelection =
                        !hasSelectedProfileThisSession && (profiles.size > 1 || activeProfileHasPin || forceProfileSelection || freshRctvAccount)

                    if (shouldShowProfileSelection) {
                        startupDestination = if (splashTriggered) StartupDestination.Loading else StartupDestination.ProfileSelection
                        ProfileSelectionScreen(
                            onProfileClicked = {
                                splashTriggered = true
                            },
                            onProfileSelectionFailed = {
                                splashTriggered = false
                            },
                            onProfileFocusChanged = { colorHex, bgUrl, cacheKey ->
                                if (!splashTriggered) {
                                    focusedSplashColor = colorHex
                                    focusedSplashBgUrl = bgUrl
                                    focusedSplashCacheKey = cacheKey
                                }
                            },
                            onProfileThemeFocused = { theme ->
                                if (!splashTriggered) {
                                    focusedSplashTheme = theme
                                }
                            },
                            onProfileSelected = {
                                forceProfileSelection = false
                                rctvAccess.freshAccountDone()
                                hasSelectedProfileThisSession = true
                                if (authManager.authState.value is AuthState.FullAccount) {
                                    startupSyncService.requestSyncNow()
                                }
                            },
                            // Opened from the menu with one profile: Back returns to the app.
                            onBackPress = if (forceProfileSelection && profiles.size <= 1 && !activeProfileHasPin) {
                                {
                                    forceProfileSelection = false
                                    splashTriggered = true
                                    hasSelectedProfileThisSession = true
                                }
                            } else {
                                null
                            }
                        )
                    } else {

                    val layoutChosen = mainUiPrefs.hasChosenLayout
                    val prefsLoading = layoutChosen == null || !mainUiPrefs.experienceModeLoaded || installedAddons == null
                    if (!prefsLoading) {
                    // RCTV: no "Essential or Advanced" page and no layout page after the first page
                    // (Continue as Guest): the app opens straight on Home, in Advanced mode with the
                    // Apple TV layout. Both are saved the first time, so Settings shows them.
                    val effectiveExperienceMode = mainUiPrefs.experienceMode ?: ExperienceMode.ADVANCED
                    val needsDefaultMode = mainUiPrefs.experienceMode == null
                    LaunchedEffect(needsDefaultMode, layoutChosen) {
                        if (needsDefaultMode) {
                            runCatching { experienceModeDataStore.setMode(ExperienceMode.ADVANCED) }
                        }
                        if (!layoutChosen) {
                            runCatching { layoutPreferenceDataStore.setLayout(HomeLayout.CLASSIC) }
                        }
                    }
                    val needsEssentialAddonSetup =
                        effectiveExperienceMode == ExperienceMode.ESSENTIAL &&
                            installedAddons.orEmpty().isEmpty() &&
                            !mainUiPrefs.addonSetupSkipped
                    val pendingDeepLink by pendingDeepLinkUrl.collectAsState()

                    LaunchedEffect(pendingDeepLink) {
                        val url = pendingDeepLink ?: return@LaunchedEffect
                        val deepLink = DeepLinkParser.parse(url)
                        if (deepLink is AppDeepLink.AddonInstall && (needsEssentialAddonSetup || !layoutChosen)) {
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(R.string.addon_installing), Toast.LENGTH_SHORT).show()
                            val installResult = deepLinkHandler.installAddon(deepLink.manifestUrl)
                            if (pendingDeepLinkUrl.value == url) {
                                pendingDeepLinkUrl.value = null
                            }
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, installResult.message, Toast.LENGTH_LONG).show()
                        }
                    }

                    if (customizeNow == null) {
                        val done = customizeDone
                        val profile = activeProfile
                        val accountRead = profile == null || profile.id in done.orEmpty() ||
                            !rctvProfilePrefs.active || profile.id in profilePrefsChecked
                        if (done != null && profile != null && accountRead) {
                            customizeNow = rctvPlan == com.nuvio.tv.core.rctvcontrol.RctvPlan.FULL &&
                                !profile.isKids && profile.id !in done
                        }
                    }

                    if (needsEssentialAddonSetup) {
                        startupDestination = StartupDestination.Setup
                        EssentialAddonSetupScreen(
                            onSkip = {
                                lifecycleScope.launch {
                                    experienceModeDataStore.setAddonSetupSkipped(true)
                                }
                            }
                        )
                    } else if (customizeNow != false) {
                        // RCTV: "Customize your experience"; Finish or Skip, and Home opens behind
                        // "Creating Your Experience". Still deciding (a moment): nothing yet.
                        if (customizeNow == true) {
                            startupDestination = StartupDestination.Setup
                            com.nuvio.tv.ui.screens.customize.RctvCustomizeScreen(
                                profileId = activeProfileId,
                                onDone = { customizeNow = false }
                            )
                        }
                    } else {
                    val sidebarCollapsed = mainUiPrefs.sidebarCollapsed
                    val modernSidebarEnabled = mainUiPrefs.modernSidebarEnabled
                    val modernSidebarBlurEnabled =
                        mainUiPrefs.modernSidebarBlurPref && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                    val hideBuiltInHeadersForFloatingPill = modernSidebarEnabled && !sidebarCollapsed

                    val startDestination = Screen.Home.route
                    val navController = rememberNavController()
                    var optimisticRoute by remember { mutableStateOf<String?>(null) }
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val actualRoute = navBackStackEntry?.destination?.route
                    val currentRoute = optimisticRoute ?: actualRoute
                    startupDestination = startupDestinationForRoute(actualRoute ?: startDestination)

                    LaunchedEffect(actualRoute) {
                        optimisticRoute = null
                        com.nuvio.tv.core.diagnostics.SessionTrail.setScreen(actualRoute)
                        com.nuvio.tv.core.diagnostics.FirebaseDiagnostics.screen(actualRoute)
                    }

                    // Auto-play next episode for EXTERNAL players: the tracker resolves the
                    // next episode and we navigate into the same Screen.Stream auto-play route
                    // the internal onPlaybackEnded path uses. Collected from the root composable
                    // so it survives StreamScreen's self-pop and a process kill (metadata is
                    // recovered from disk and the event replayed).
                    LaunchedEffect(navController) {
                        externalPlaybackTracker.autoPlayNext.collect { next ->
                            if (!externalPlaybackTracker.claimAutoPlayNextNavigation(next)) {
                                return@collect
                            }
                            Log.d(
                                "MainActivity",
                                "autoPlayNext received: S${next.nextSeason}E${next.nextEpisode} " +
                                    "videoId=${next.nextVideoId}; navigating to Stream"
                            )
                            navController.navigate(
                                Screen.Stream.createRoute(
                                    videoId = next.nextVideoId,
                                    contentType = next.contentType,
                                    title = next.contentName,
                                    poster = next.poster,
                                    backdrop = next.backdrop,
                                    logo = next.logo,
                                    season = next.nextSeason,
                                    episode = next.nextEpisode,
                                    year = next.year,
                                    contentId = next.contentId,
                                    contentName = next.contentName,
                                    returnToDetailOnBack = next.contentType.equals("series", ignoreCase = true),
                                    profileId = next.profileId
                                )
                            ) {
                                // Replace any lingering Stream screen (e.g. the previous
                                // episode's, restored from the backstack after a process restart).
                                popUpTo(Screen.Stream.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }

                    // Navigate to content when launched from the Continue Watching channel row.
                    LaunchedEffect(navController) {
                        if (launchContentId != null && launchContentType != null && layoutChosen) {
                            if (launchMode == "stream" && launchVideoId != null && launchName != null) {
                                navController.navigate(
                                    Screen.Stream.createRoute(
                                        videoId = launchVideoId,
                                        contentType = launchContentType,
                                        title = launchName,
                                        poster = launchPoster,
                                        backdrop = launchBackdrop,
                                        logo = launchLogo,
                                        season = launchSeason,
                                        episode = launchEpisode,
                                        episodeName = launchEpisodeTitle,
                                        contentId = launchContentId,
                                        contentName = launchName,
                                        returnToDetailOnBack = launchContentType.equals("series", ignoreCase = true),
                                        returnToHomeOnBack = true
                                    )
                                )
                            } else {
                                navController.navigate(
                                    Screen.Detail.createRoute(
                                        itemId = launchContentId,
                                        itemType = launchContentType
                                    )
                                )
                            }
                        }
                    }

                    val pendingLaunch by pendingLaunchIntent.collectAsState()
                    LaunchedEffect(navController, layoutChosen, pendingLaunch) {
                        val intent = pendingLaunch ?: return@LaunchedEffect
                        if (!layoutChosen) return@LaunchedEffect
                        pendingLaunchIntent.value = null
                        val contentId = intent.getStringExtra("contentId") ?: return@LaunchedEffect
                        val contentType = intent.getStringExtra("contentType") ?: return@LaunchedEffect
                        val videoId = intent.getStringExtra("videoId")
                        val name = intent.getStringExtra("name")
                        if (videoId != null && name != null) {
                            navController.navigate(
                                Screen.Stream.createRoute(
                                    videoId = videoId,
                                    contentType = contentType,
                                    title = name,
                                    poster = intent.getStringExtra("poster"),
                                    backdrop = intent.getStringExtra("backdrop"),
                                    logo = intent.getStringExtra("logo"),
                                    season = intent.getIntExtra("season", -1).takeIf { it >= 0 },
                                    episode = intent.getIntExtra("episode", -1).takeIf { it >= 0 },
                                    episodeName = intent.getStringExtra("episodeTitle"),
                                    contentId = contentId,
                                    contentName = name,
                                    returnToDetailOnBack = contentType.equals("series", ignoreCase = true),
                                    returnToHomeOnBack = true
                                )
                            )
                        } else {
                            navController.navigate(
                                Screen.Detail.createRoute(
                                    itemId = contentId,
                                    itemType = contentType
                                )
                            )
                        }
                    }

                    LaunchedEffect(navController, layoutChosen, pendingDeepLink) {
                        val url = pendingDeepLink ?: return@LaunchedEffect
                        if (!layoutChosen) return@LaunchedEffect
                        when (val deepLink = DeepLinkParser.parse(url)) {
                            is AppDeepLink.Meta -> {
                                pendingDeepLinkUrl.value = null
                                navController.navigate(
                                    Screen.Detail.createRoute(
                                        itemId = deepLink.id,
                                        itemType = deepLink.type
                                    )
                                ) {
                                    launchSingleTop = true
                                }
                            }
                            is AppDeepLink.AddonInstall -> {
                                navController.navigate(Screen.AddonManager.route) {
                                    launchSingleTop = true
                                }
                                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(R.string.addon_installing), Toast.LENGTH_SHORT).show()
                                val installResult = deepLinkHandler.installAddon(deepLink.manifestUrl)
                                if (pendingDeepLinkUrl.value == url) {
                                    pendingDeepLinkUrl.value = null
                                }
                                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, installResult.message, Toast.LENGTH_LONG).show()
                            }
                            null -> {
                                pendingDeepLinkUrl.value = null
                            }
                        }
                    }

                    val view = LocalView.current
                    LaunchedEffect(currentRoute) {
                        val holder = PerformanceMetricsState.getHolderForHierarchy(view)
                        if (currentRoute != null) {
                            holder.state?.putState("Screen", currentRoute)
                        }
                    }

                    LaunchedEffect(discoverLocation, currentRoute) {
                        if (discoverLocation == null) return@LaunchedEffect
                        val onDiscoverRoute = currentRoute == Screen.Discover.route ||
                            currentRoute?.startsWith("${Screen.Discover.route}/") == true
                        if (discoverLocation == DiscoverLocation.OFF && onDiscoverRoute) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = false }
                                launchSingleTop = true
                            }
                        }
                    }

                    val rctvLight = rctvPlan == com.nuvio.tv.core.rctvcontrol.RctvPlan.LIGHT
                    val rootRoutes = remember(discoverLocation, rctvLight, kidsProfileActive) {
                        buildSet {
                            add(Screen.Home.route)
                            add(Screen.Search.route)
                            add(Screen.Library.route)
                            add(Screen.Settings.route)
                            // RCTV Control: Light is movies and series only (no Guide, Sports or
                            // "Movies & TV", whose Home is already movies and series).
                            if (!rctvLight) {
                                add(Screen.LiveTv.route)
                                // A Kids profile has no Sports (its games play on sports channels).
                                if (!kidsProfileActive) add(Screen.Sports.route)
                                // "Movies & TV" (a copy of Home) is always in the menu. Disney+ left the
                                // menu (it opens from the Streaming Services row, so Back returns Home).
                                add(Screen.MoviesTv.route)
                            }
                            if (discoverLocation == DiscoverLocation.IN_SIDEBAR) {
                                add(Screen.Discover.route)
                            }
                            // RCTV (owner): "What to Watch?" (not on a Kids profile).
                            if (!kidsProfileActive) add(Screen.WhatToWatch.route)
                        }
                    }

                    val strNavHome = stringResource(R.string.nav_home)
                    val strNavSearch = stringResource(R.string.nav_search)
                    val strNavLibrary = stringResource(R.string.nav_library)
                    val strNavGuide = stringResource(R.string.nav_guide)
                    val strNavSports = stringResource(R.string.nav_sports)
                    val strNavMoviesTv = stringResource(R.string.nav_movies_tv)
                    val strNavWhatToWatch = stringResource(R.string.nav_what_to_watch)
                    val strNavSettings = stringResource(R.string.nav_settings)
                    // Apple TV order: Search, Home, Guide, Sports, Movies & TV, Library, Settings.
                    // RCTV Control, Light: Search, Home (movies and series), Library, Settings.
                    val drawerItems = remember(
                        strNavHome,
                        strNavSearch,
                        strNavLibrary,
                        strNavGuide,
                        strNavSports,
                        strNavMoviesTv,
                        strNavWhatToWatch,
                        strNavSettings,
                        rctvLight,
                        kidsProfileActive
                    ) {
                        val everyItem = listOf(
                            DrawerItem(
                                route = Screen.Search.route,
                                label = strNavSearch,
                                icon = Icons.Default.Search
                            ),
                            DrawerItem(
                                route = Screen.Home.route,
                                label = strNavHome,
                                icon = Icons.Default.Home
                            ),
                            DrawerItem(
                                route = Screen.LiveTv.route,
                                label = strNavGuide,
                                icon = Icons.Default.LiveTv
                            ),
                            DrawerItem(
                                route = Screen.Sports.route,
                                label = strNavSports,
                                icon = Icons.Default.SportsSoccer
                            ),
                            DrawerItem(
                                route = Screen.MoviesTv.route,
                                label = strNavMoviesTv,
                                icon = Icons.Default.Movie
                            ),
                            DrawerItem(
                                route = Screen.WhatToWatch.route,
                                label = strNavWhatToWatch,
                                icon = Icons.Default.Casino
                            ),
                            DrawerItem(
                                route = Screen.Library.route,
                                label = strNavLibrary,
                                icon = Icons.Default.VideoLibrary
                            ),
                            DrawerItem(
                                route = Screen.Settings.route,
                                label = strNavSettings,
                                icon = Icons.Default.Settings
                            )
                        )
                        // RCTV (owner): Light's menu in this order: Home, Search, Library, Settings.
                        val planItems = if (rctvLight) {
                            everyItem.filter { it.route in RCTV_LIGHT_MENU_ROUTES }
                                .sortedBy { RCTV_LIGHT_MENU_ORDER.indexOf(it.route) }
                        } else {
                            everyItem
                        }
                        if (kidsProfileActive) {
                            planItems.filterNot { it.route == Screen.Sports.route || it.route == Screen.WhatToWatch.route }
                        } else {
                            planItems
                        }
                    }

                    // RCTV Control: when the plan becomes Light (a trial ended, the website changed it),
                    // whatever is Full only (the Guide, a channel, Sports, a live channel playing) closes
                    // and Home shows.
                    LaunchedEffect(rctvLight, kidsProfileActive, actualRoute, navBackStackEntry) {
                        if (!rctvLight && !kidsProfileActive) return@LaunchedEffect
                        val route = actualRoute ?: return@LaunchedEffect
                        val livePlaying = route == Screen.Player.route &&
                            navBackStackEntry?.arguments?.getString("contentType") == "live"
                        val leave = if (rctvLight) {
                            route in RCTV_FULL_ONLY_ROUTES || livePlaying
                        } else {
                            // A Kids profile: no Sports pages.
                            route in KIDS_HIDDEN_ROUTES
                        }
                        if (leave) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = false }
                                launchSingleTop = true
                            }
                        }
                    }
                    val selectedDrawerRoute = drawerItems.firstOrNull { item ->
                        currentRoute == item.route || currentRoute?.startsWith("${item.route}/") == true
                    }?.route
                    val selectedDrawerItem = drawerItems.firstOrNull { it.route == selectedDrawerRoute } ?: drawerItems.first()

                    val confirmExitEnabled by profileManager.confirmExitEnabled.collectAsState()
                    var backPressedOnce by remember { mutableStateOf(false) }
                    LaunchedEffect(backPressedOnce) {
                        if (backPressedOnce) {
                            delay(2000L)
                            backPressedOnce = false
                        }
                    }
                    val handleExitApp: () -> Unit = {
                        if (!confirmExitEnabled || backPressedOnce) {
                            com.nuvio.tv.core.diagnostics.SessionTrail.markClosedOnPurpose()
                            finishAffinity()
                            finishAndRemoveTask()
                            if (confirmExitEnabled) {
                                // Kill the process to free RAM on low-memory devices.
                                android.os.Process.killProcess(android.os.Process.myPid())
                            }
                        } else {
                            backPressedOnce = true
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(this@MainActivity, getString(R.string.confirm_exit_toast), Toast.LENGTH_SHORT).show()
                        }
                    }

                    val updateViewModel: UpdateViewModel = hiltViewModel(this@MainActivity)
                    val updateState by updateViewModel.uiState.collectAsState()
                    val updateBannerState = updateState.copy(
                        showBanner = updateState.showBanner && currentRoute?.startsWith("player/") != true
                    )

                    UpdateBannerHost(
                        state = updateBannerState,
                        onDismissBanner = updateViewModel::dismissBanner,
                        onDownload = updateViewModel::downloadUpdate,
                        onInstall = updateViewModel::installUpdateOrRequestPermission,
                        onDismissUnknownSources = updateViewModel::dismissUnknownSourcesDialog,
                        onOpenUnknownSources = updateViewModel::openUnknownSourcesSettings,
                        onFeedbackShown = updateViewModel::consumeFeedbackMessage
                    ) {
                        val handleSwitchProfile = {
                            forceProfileSelection = true
                            startupSession++
                            splashTriggered = false
                            profileSwitchedManually = true
                            focusedSplashColor = null
                            focusedSplashBgUrl = null
                            focusedSplashCacheKey = null
                            focusedSplashTheme = null
                            hasSelectedProfileThisSession = false
                        }
                        val onPlayerScreen = actualRoute == Screen.Player.route
                        // RCTV redesign (owner: "Watch now" on a team's game notice): the game plays
                        // (on its channel when it's on; its page when it hasn't started).
                        val watchTeamGame = com.nuvio.tv.ui.screens.sports.rememberSportsGameOpener(
                            onOpenGamePage = { event -> navController.navigate(com.nuvio.tv.ui.navigation.gameDetailRoute(event)) },
                            onPlayChannel = { channel ->
                                navController.navigate(
                                    Screen.Player.createRoute(
                                        streamUrl = channel.streamUrl,
                                        title = channel.name,
                                        contentType = "live",
                                        contentName = channel.name,
                                        logo = channel.logoUrl
                                    )
                                )
                            },
                            onOpenRoute = { route -> navController.navigate(route) }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                // RCTV (owner): Play on the remote opens the player again on what goes
                                // on playing behind the app (the Now Playing banner does too).
                                .onPreviewKeyEvent { event ->
                                    // RCTV redesign: a team's game notice takes OK (Watch now) and Back.
                                    if (teamGameAlerts.handleKey(event, watchTeamGame)) return@onPreviewKeyEvent true
                                    val playKey = event.key == Key.MediaPlayPause || event.key == Key.MediaPlay
                                    if (playKey && !onPlayerScreen && com.nuvio.tv.core.playback.PlaybackSession.isMinimized) {
                                        if (event.type == KeyEventType.KeyUp) {
                                            com.nuvio.tv.core.playback.PlaybackSession.resume(navController)
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                }
                        ) {
                            // RCTV (owner): the pages under the Now Playing banner: Down from the banner goes
                            // back to where it was on the page (Up to it from anywhere, Down back there).
                            val pageFocus = remember { FocusRequester() }
                            // RCTV (owner): the app's menu, also for the Now Playing bar (Left there opens it).
                            val appMenuBridge = remember { com.nuvio.tv.ui.components.AppMenuBridge() }
                            // RCTV (owner, as YouTube TV): while something goes on playing behind the
                            // app, the pages start under the Now Playing bar (the playback shows in it).
                            val nowPlayingBar by com.nuvio.tv.core.playback.PlaybackSession.nowPlaying.collectAsState()
                            // RCTV (owner): on every page while something plays, each page whole under
                            // it. Moving down Home or Movies & TV (off the banner) it slides away, the
                            // page up with it; back up on the banner, it's there again.
                            val barHidden = com.nuvio.tv.ui.components.NowPlayingBarScroll.pageScrolled &&
                                (currentRoute == Screen.Home.route || currentRoute == Screen.MoviesTv.route)
                            val barShown = nowPlayingBar != null && !onPlayerScreen && !barHidden
                            val barSpace by androidx.compose.animation.core.animateDpAsState(
                                targetValue = if (barShown) com.nuvio.tv.ui.components.NowPlayingBarHeight else 0.dp,
                                animationSpec = androidx.compose.animation.core.tween(com.nuvio.tv.ui.components.BAR_SLIDE_MS),
                                label = "nowPlayingBarSpace"
                            )
                            // RCTV (owner): Up from the top of any page reaches the bar, also where the
                            // page itself stops Up there (a title's buttons): Up moves on the page as
                            // always, and only when it can't go anywhere it goes to the bar.
                            val barFocus = remember { FocusRequester() }
                            val pageFocusManager = LocalFocusManager.current
                            @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                            val pageModifier = Modifier
                                .fillMaxSize()
                                .padding(top = barSpace)
                                // RCTV (owner): OK held on the bar closed it; the rest of that press
                                // doesn't press the banner the focus came back to.
                                .onPreviewKeyEvent { event -> com.nuvio.tv.ui.components.NowPlayingBarKeys.swallow(event) }
                                .onKeyEvent { event ->
                                    if (!barShown || event.type != KeyEventType.KeyDown || event.key != Key.DirectionUp) {
                                        return@onKeyEvent false
                                    }
                                    if (pageFocusManager.moveFocus(FocusDirection.Up)) true
                                    else runCatching { barFocus.requestFocus() }.isSuccess
                                }
                                .focusRequester(pageFocus)
                                .focusRestorer { FocusRequester.Default }
                            Box(modifier = pageModifier) {
                            if (modernSidebarEnabled) {
                                ModernSidebarScaffold(
                                    menuBridge = appMenuBridge,
                                    longPressBackHeld = longPressBackHeld,
                                    navController = navController,
                                    startDestination = startDestination,
                                    currentRoute = currentRoute,
                                    rootRoutes = rootRoutes,
                                    drawerItems = drawerItems,
                                    selectedDrawerRoute = selectedDrawerRoute,
                                    selectedDrawerItem = selectedDrawerItem,
                                    sidebarCollapsed = sidebarCollapsed,
                                    modernSidebarBlurEnabled = modernSidebarBlurEnabled,
                                    hideBuiltInHeaders = hideBuiltInHeadersForFloatingPill,
                                    activeProfileName = activeProfile?.name ?: "",
                                    activeProfileColorHex = activeProfile?.avatarColorHex ?: "#1E88E5",
                                    activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                                    showProfileSelector = profiles.isNotEmpty(),
                                    onSwitchProfile = handleSwitchProfile,
                                    onNavigate = { optimisticRoute = it },
                                    onExitApp = handleExitApp
                                )
                            } else {
                                LegacySidebarScaffold(
                                    longPressBackHeld = longPressBackHeld,
                                    navController = navController,
                                    startDestination = startDestination,
                                    currentRoute = currentRoute,
                                    rootRoutes = rootRoutes,
                                    drawerItems = drawerItems,
                                    selectedDrawerRoute = selectedDrawerRoute,
                                    sidebarCollapsed = sidebarCollapsed,
                                    hideBuiltInHeaders = false,
                                    activeProfileName = activeProfile?.name ?: "",
                                    activeProfileColorHex = activeProfile?.avatarColorHex ?: "#1E88E5",
                                    activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                                    showProfileSelector = profiles.size > 1,
                                    onSwitchProfile = handleSwitchProfile,
                                    onNavigate = { optimisticRoute = it },
                                    onExitApp = handleExitApp
                                )
                            }
                            }

                            // RCTV Control: a message the owner published on the website, shown once.
                            // RCTV (owner, 16 Dec: "no importa si están viendo cualquier cosa"): in the
                            // middle of whatever screen is on, a movie or a channel playing too (only not
                            // over "Creating Your Experience").
                            val rctvAnnouncements by rctvPublicFiles.announcements.collectAsState()
                            val rctvDismissed by rctvPublicFiles.dismissed.collectAsState()
                            // (Looked at again on each screen change too: a message with a start time.)
                            val rctvAnnouncement = remember(rctvAnnouncements, rctvDismissed, startupCovering, currentRoute) {
                                if (startupCovering) {
                                    null
                                } else {
                                    rctvAnnouncements.firstOrNull {
                                        it.id !in rctvDismissed && it.isShownAt(System.currentTimeMillis())
                                    }
                                }
                            }
                            // RCTV redesign (owner, "Notify Me"): a team's game about to start, at the bottom.
                            com.nuvio.tv.ui.screens.sports.TeamGameAlertBanner(alerts = teamGameAlerts)
                            rctvAnnouncement?.let { announcement ->
                                com.nuvio.tv.ui.components.NuvioDialog(
                                    onDismiss = { rctvPublicFiles.dismiss(announcement.id) },
                                    title = announcement.title,
                                    subtitle = announcement.body.takeIf { it.isNotBlank() }
                                ) {
                                    androidx.tv.material3.Button(onClick = { rctvPublicFiles.dismiss(announcement.id) }) {
                                        androidx.tv.material3.Text(stringResource(R.string.rctv_announcement_ok))
                                    }
                                }
                            }

                            // RCTV (owner): a day after everything last loaded, Home asks to update it all.
                            // (Asked once "Creating Your Experience" is gone: an opening counts as an update.)
                            var updateDue by remember { mutableStateOf(false) }
                            LaunchedEffect(startupCovering) {
                                updateDue = false
                                if (startupCovering) return@LaunchedEffect
                                while (true) {
                                    updateDue = experienceUpdater.isDue()
                                    delay(UPDATE_CHECK_MS)
                                }
                            }
                            if (updateDue && updatingProgress == null && rctvAnnouncement == null &&
                                currentRoute == Screen.Home.route && !startupCovering
                            ) {
                                com.nuvio.tv.ui.components.NuvioDialog(
                                    onDismiss = {
                                        experienceUpdater.later()
                                        updateDue = false
                                    },
                                    title = stringResource(R.string.rctv_update_title),
                                    subtitle = stringResource(R.string.rctv_update_body)
                                ) {
                                    androidx.tv.material3.Button(onClick = {
                                        updateDue = false
                                        experienceUpdater.update()
                                    }) {
                                        androidx.tv.material3.Text(stringResource(R.string.rctv_update_now))
                                    }
                                    androidx.tv.material3.Button(onClick = {
                                        experienceUpdater.later()
                                        updateDue = false
                                    }) {
                                        androidx.tv.material3.Text(stringResource(R.string.rctv_update_later))
                                    }
                                }
                            }

                            // RCTV (owner, 24 Dec 2026: "que la aplicación me lo diga, yo le doy Go to Settings"):
                            // every TV whose RCTV Mic Button is off is asked on Home, once a day, and Go to
                            // Settings opens the TV's Accessibility settings (MicButtonSetup). Never over
                            // another message or the daily update.
                            val micContext = androidx.compose.ui.platform.LocalContext.current
                            var micAsk by remember { mutableStateOf(false) }
                            LaunchedEffect(startupCovering) {
                                micAsk = false
                                if (startupCovering || !com.nuvio.tv.core.voice.VoiceControl.ENABLED) return@LaunchedEffect
                                while (true) {
                                    micAsk = runCatching { com.nuvio.tv.core.voice.MicButtonSetup.isDue(micContext) }.getOrDefault(false)
                                    delay(UPDATE_CHECK_MS)
                                }
                            }
                            if (micAsk && !updateDue && updatingProgress == null && rctvAnnouncement == null &&
                                currentRoute == Screen.Home.route && !startupCovering
                            ) {
                                com.nuvio.tv.ui.components.NuvioDialog(
                                    onDismiss = {
                                        com.nuvio.tv.core.voice.MicButtonSetup.asked(micContext)
                                        micAsk = false
                                    },
                                    title = stringResource(R.string.mic_setup_title),
                                    subtitle = stringResource(R.string.mic_setup_body)
                                ) {
                                    androidx.tv.material3.Button(onClick = {
                                        com.nuvio.tv.core.voice.MicButtonSetup.asked(micContext)
                                        micAsk = false
                                        com.nuvio.tv.core.voice.MicButtonSetup.openSettings(micContext)
                                    }) {
                                        androidx.tv.material3.Text(stringResource(R.string.mic_setup_go))
                                    }
                                    androidx.tv.material3.Button(onClick = {
                                        com.nuvio.tv.core.voice.MicButtonSetup.asked(micContext)
                                        micAsk = false
                                    }) {
                                        androidx.tv.material3.Text(stringResource(R.string.mic_setup_later))
                                    }
                                }
                            }

                            // RCTV (owner, as YouTube TV): what goes on playing while the app is browsed:
                            // the Now Playing banner at the top of every page.
                            com.nuvio.tv.ui.components.NowPlayingBannerHost(
                                navController = navController,
                                onPlayerScreen = onPlayerScreen,
                                onBackToPage = { runCatching { pageFocus.requestFocus() }.isSuccess },
                                hidden = barHidden,
                                nameFocusRequester = barFocus,
                                // The Guide shows the playback behind itself: the bar leaves it there.
                                showVideo = currentRoute != Screen.LiveTv.route,
                                onOpenMenu = appMenuBridge::openIfAvailable,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )

                            // RCTV (owner): a page's full-screen panel (a program's details) over
                            // everything, the bar included, as before there was a bar.
                            com.nuvio.tv.ui.components.AboveNowPlayingBarHost()

                            // RCTV (owner): a live game's two teams while its channel is found.
                            com.nuvio.tv.ui.screens.player.GameOpeningHost()

                            // RCTV (owner, 23 Dec 2026): what the remote's microphone asked for, and its bubble.
                            if (com.nuvio.tv.core.voice.VoiceControl.ENABLED) {
                                com.nuvio.tv.core.voice.VoiceHost(
                                    navController = navController,
                                    controller = voiceController.get(),
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }

                            // RCTV Cloud DVR (owner): a third ★ PRIORITY asks, in the middle of any
                            // screen, which of the 2 that have it gives it up.
                            com.nuvio.tv.ui.components.DvrPriorityDialogHost()

                            // RCTV (owner): "Are you still watching?" after 4 hours without a button press.
                            com.nuvio.tv.ui.components.StillWatchingHost()

                            // RCTV (owner): the bug report's list, over any screen, when the bug button opens it.
                            val bugReportOpen by bugReports.isOpen.collectAsState()
                            if (bugReportOpen) {
                                com.nuvio.tv.ui.components.BugReportDialog(
                                    onPick = { category -> bugReports.submit(category).await() },
                                    onDismiss = { bugReports.close() }
                                )
                            }

                            val autoNextOverlay by externalPlaybackTracker.autoNextOverlay.collectAsState()
                            autoNextOverlay?.let { ov ->
                                com.nuvio.tv.ui.screens.player.LoadingOverlay(
                                    visible = true,
                                    backdropUrl = ov.backdrop,
                                    logoUrl = ov.logo,
                                    title = ov.title,
                                    message = ov.message ?: stringResource(R.string.external_auto_next_loading),
                                    progress = ov.progress,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } 
            } 
        } 
    }

                    LaunchedEffect(startupDestination, startupLoadingState) {
                        if (startupDestination == StartupDestination.Content) {
                            startupLoadingState.complete = true
                            startupLoadingState.experienceReady = true
                        }
                    }
                    // RCTV, "Creating Your Experience": besides Home's rows, the Live TV channels and
                    // guide and the sports load behind it; its bar fills as they come in, and it goes
                    // when they're all in (or after MAX_WAIT_MS: the rest keeps loading).
                    val experienceShowing = startupSplashEnabled &&
                        (startupDestination == StartupDestination.Loading || startupDestination == StartupDestination.Home)
                    LaunchedEffect(startupLoadingState, experienceShowing) {
                        if (!experienceShowing || startupLoadingState.experienceReady) return@LaunchedEffect
                        val startedAt = android.os.SystemClock.elapsedRealtime()
                        var loaded = 0f
                        val preparing = launch {
                            // A load that fails must never keep the screen up: it just counts as done.
                            try {
                                experiencePreparer.prepare { loaded = it }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                            }
                        }
                        var allIn = false
                        try {
                            while (true) {
                                val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
                                val homeReady = startupLoadingState.complete
                                // Home has no steps to count: its half creeps up until it's in.
                                val home = if (homeReady) 1f else (elapsed / EXPERIENCE_HOME_EXPECTED_MS.toFloat()).coerceAtMost(0.85f)
                                val rest = if (preparing.isCompleted) 1f else loaded
                                startupLoadingState.progress = maxOf(startupLoadingState.progress, ((home + rest) / 2f).coerceAtMost(0.96f))
                                if (homeReady && preparing.isCompleted) {
                                    allIn = true
                                    break
                                }
                                if (elapsed >= com.nuvio.tv.core.rctvcontrol.RctvExperiencePreparer.MAX_WAIT_MS) break
                                delay(EXPERIENCE_TICK_MS)
                            }
                        } finally {
                            preparing.cancel()
                            experiencePreparer.finish()
                        }
                        // RCTV (owner, as YouTube TV): a channel list older than an hour is read again
                        // now, behind this screen, once Home is in (never with it); its bar keeps
                        // moving meanwhile. At most RctvExperiencePreparer.OPEN_REFRESH_MAX_MS.
                        if (allIn) {
                            val creeping = launch {
                                while (true) {
                                    delay(EXPERIENCE_TICK_MS)
                                    val shown = startupLoadingState.progress
                                    startupLoadingState.progress = shown + (0.99f - shown) * 0.04f
                                }
                            }
                            try {
                                experiencePreparer.refreshOldChannels()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                            } finally {
                                creeping.cancel()
                            }
                        }
                        startupLoadingState.progress = 1f
                        // RCTV: everything just loaded: "Please Update Your Experience" a day from now.
                        experienceUpdater.noteUpdated()
                        // The bar fills before it goes.
                        delay(EXPERIENCE_FILL_MS)
                        startupLoadingState.experienceReady = true
                    }
                    val showSplash = shouldShowStartupSplash(
                        enabled = startupSplashEnabled,
                        complete = startupLoadingState.complete && startupLoadingState.experienceReady,
                        destination = startupDestination
                    )
                    val animatedSplashAlpha by animateFloatAsState(
                        targetValue = if (showSplash) 1f else 0f,
                        animationSpec = tween(if (showSplash) 0 else 400),
                        label = "startupSplashAlpha"
                    )
                    val splashAlpha = if (showSplash) 1f else animatedSplashAlpha
                    LaunchedEffect(splashAlpha, startupDestination) {
                        if (splashAlpha == 0f && startupDestination != StartupDestination.ProfileSelection) {
                            focusedSplashColor = null
                            focusedSplashBgUrl = null
                            focusedSplashCacheKey = null
                            focusedSplashTheme = null
                        }
                    }
                    SideEffect { startupCovering = splashAlpha > 0f }
                    if (splashAlpha > 0f) {
                        // RCTV (owner's design): "Creating Your Experience" with the RCTV logo and a
                        // bar that fills as everything loads (it replaced the plain splash).
                        com.nuvio.tv.ui.components.RctvExperienceScreen(
                            progress = startupLoadingState.progress,
                            modifier = Modifier.graphicsLayer { alpha = splashAlpha }
                        )
                    }
                    updatingProgress?.let { updating ->
                        com.nuvio.tv.ui.components.RctvExperienceScreen(
                            progress = updating,
                            title = stringResource(R.string.rctv_updating_title)
                        )
                    }
                    }
                }
                }
            }
            }
        }

        jankStats = JankStats.createAndTrack(window) { frameData ->
            if (frameData.isJank) {
                Log.w(
                    "JankStats",
                    "JANK: ${frameData.frameDurationUiNanos / 1_000_000}ms | states: ${frameData.states}"
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::jankStats.isInitialized) jankStats.isTrackingEnabled = true
        // Picks up row layout changes made on the website (vertical / horizontal rows).
        rowLayoutRepository.refresh()
        // RCTV Control: the Streaming Services order and announcements published on the website.
        rctvPublicFiles.refresh()
        memberAccessRepository.refreshIfStale()
        lifecycleScope.launch {
            deviceSessionRegistration.requestForegroundRegistration()
            startupSyncService.requestForegroundSync()
        }
        lifecycleScope.launch {
            val refreshIntent = if (isFirstResumeAfterCreate) {
                isFirstResumeAfterCreate = false
                TrackingRefreshIntent.INVALIDATED
            } else {
                TrackingRefreshIntent.AUTOMATIC
            }
            trackingProgressRefreshCoordinator.refreshConnected(refreshIntent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLinkIntent(intent)
        captureLaunchIntent(intent)
    }

    private fun captureDeepLinkIntent(intent: Intent?) {
        val url = intent?.dataString?.trim()?.takeIf(String::isNotBlank) ?: return
        pendingDeepLinkUrl.value = url
    }

    private fun captureLaunchIntent(intent: Intent?) {
        val contentId = intent?.getStringExtra("contentId") ?: return
        val launchMode = intent.getStringExtra("launchMode") ?: return
        if (launchMode != "stream") return
        pendingLaunchIntent.value = intent
    }

    override fun onPause() {
        super.onPause()
        if (::jankStats.isInitialized) jankStats.isTrackingEnabled = false
    }

    // Intercept Back at the Activity level, before any Compose BackHandler, so the auto-next loader
    // can always be dismissed. Compose back-dispatch ordering kept putting the destination screen's
    // handler above the loader's, so Back never reached it.
    // Tracks whether a long-press Back sequence is in progress. When true, all Back
    // key events are consumed at the Activity level so that repeated DOWN events from a
    // held Back key don't cascade through Compose BackHandlers (e.g. opening the sidebar
    // and then immediately exiting the app).
    val longPressBackHeld = mutableStateOf(false)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // RCTV (owner, 23 Dec 2026): which key each remote's microphone sends, in the log (a problem
        // report shows it), so it's known before the voice is turned on.
        val micKey = event.keyCode == KeyEvent.KEYCODE_SEARCH || event.keyCode == KeyEvent.KEYCODE_VOICE_ASSIST ||
            event.keyCode == KeyEvent.KEYCODE_ASSIST
        if (micKey && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            Log.i("RctvVoice", "MIC_KEY: ${KeyEvent.keyCodeToString(event.keyCode)}")
        }
        // RCTV (owner): inside RCTV the microphone is the app's, not Google's (only once it's on).
        if (com.nuvio.tv.core.voice.VoiceControl.ENABLED && micKey) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) voiceController.get().onMicPressed()
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (longPressBackHeld.value) {
                if (event.action == KeyEvent.ACTION_UP) longPressBackHeld.value = false
                return true
            }
        }
        // RCTV: a game's teams showing while its channel is found: Back stops looking, the rest wait.
        if (com.nuvio.tv.ui.screens.player.GameOpening.swallow(event)) return true
        if (event.keyCode == KeyEvent.KEYCODE_BACK &&
            externalPlaybackTracker.autoNextOverlay.value != null
        ) {
            if (event.action == KeyEvent.ACTION_UP) {
                Log.d("ExtAutoNext", "dispatchKeyEvent BACK -> dismissAutoNextOverlay (loader showing)")
                externalPlaybackTracker.dismissAutoNextOverlay()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        // Returning from an external player: raise the auto-next loader before the player's
        // result is dispatched and before the window repaints, so the transition shows the
        // loader instantly with no episode-list flash. No-op unless a series episode is being
        // tracked; onActivityResult keeps it for a completion or dismisses it otherwise.
        externalPlaybackTracker.raiseAutoNextOverlayOnReturn()
        super.onStart()
        com.nuvio.tv.core.runtime.AppForeground.set(true)
        startupSyncService.startPeriodicSurfacePulls()
        androidTvChannelSyncService.onForegroundChanged(true)
    }

    override fun onStop() {
        externalPlaybackTracker.onExternalPlayerCoveredApp()
        super.onStop()
        // Off screen first, so nothing asks the account for a TV again while it's let go.
        com.nuvio.tv.core.runtime.AppForeground.set(false)
        // RCTV: the app left (Home, the TV off): what was playing behind it stops, as the player did
        // (nothing keeps running, nor the decoder held, while the app isn't on screen). RCTV (owner:
        // "no puede volver a pasar"): and the account no longer counts this TV as watching (live TV
        // or movies), so another TV can watch at once.
        letGoOfPlayback()
        // RCTV: a game being looked for isn't opened behind the app's back.
        com.nuvio.tv.ui.screens.player.GameOpening.cancel()
        startupSyncService.stopPeriodicSurfacePulls()
        // App going to background (e.g. user returning to the launcher): reconcile the
        // Continue Watching channel once so Projectivy repaints it with fresh progress.
        androidTvChannelSyncService.onForegroundChanged(false)
        // RCTV redesign (owner: "Remember my code" off, "pide el código siempre"): the code page next
        // time the app shows (not while an outside player has it: it comes back to what it was playing).
        if (!isChangingConfigurations && !externalPlaybackTracker.isTracking) rctvAccess.lockIfNotRemembered()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        runCatching { unregisterReceiver(micFromGoogleReceiver) }
        super.onDestroy()
        PluginRuntimeHooks.onActivityDestroy()
    }
}

@Composable
private fun SidebarFocusRecoveryEffect(
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    drawerItemFocusRequesters: Map<String, FocusRequester>,
    sidebarOwnsFocus: Boolean
) {
    LaunchedEffect(drawerItems, sidebarOwnsFocus, selectedDrawerRoute) {
        if (!sidebarOwnsFocus) {
            return@LaunchedEffect
        }
        if (selectedDrawerRoute != null && drawerItems.any { it.route == selectedDrawerRoute }) {
            return@LaunchedEffect
        }
        val fallbackRoute = drawerItems.firstOrNull()?.route ?: return@LaunchedEffect
        val requester = drawerItemFocusRequesters[fallbackRoute] ?: return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        runCatching { requester.requestFocus() }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LegacySidebarScaffold(
    longPressBackHeld: MutableState<Boolean>,
    navController: NavHostController,
    startDestination: String,
    currentRoute: String?,
    rootRoutes: Set<String>,
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    sidebarCollapsed: Boolean,
    hideBuiltInHeaders: Boolean,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    onNavigate: (String) -> Unit,
    onExitApp: () -> Unit
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerItemFocusRequesters = rememberDrawerItemFocusRequesters(drawerItems)
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val showSidebar = currentRoute in rootRoutes

    LaunchedEffect(currentRoute) {
        longPressBackHeld.value = false
        drawerState.setValue(DrawerValue.Closed)
    }

    val sidebarTokens = NuvioComponents.tokens.sidebar
    val closedDrawerWidth = if (sidebarCollapsed) NuvioTheme.spacing.none else sidebarTokens.legacyCollapsedWidth
    val openDrawerWidth = sidebarTokens.legacyExpandedWidth
    val openDrawerItemWidth = sidebarTokens.itemWidth

    val focusManager = LocalFocusManager.current
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val contentFocusRequester = remember { FocusRequester() }
    var pendingContentFocusTransfer by remember { mutableStateOf(false) }
    var pendingSidebarFocusRequest by remember { mutableStateOf(false) }
    // Bumped on every key event the drawer sees so the auto-collapse timer
    // resets while the user navigates between drawer items.
    var legacyDrawerInteractionVersion by remember { mutableStateOf(0) }


    // RCTV (owner's rule): Back opens the menu only on Home, Guide, Sports and Movies & TV; on every
    // other page it goes back.
    BackHandler(enabled = currentRoute in menuOnBackRoutes && drawerState.currentValue == DrawerValue.Closed) {
        pendingSidebarFocusRequest = true
        drawerState.setValue(DrawerValue.Open)
    }

    // RCTV (owner's rule): Back with the menu open closes the app, on every page.
    BackHandler(enabled = currentRoute in rootRoutes && drawerState.currentValue == DrawerValue.Open) {
        if (longPressBackHeld.value) return@BackHandler
        onExitApp()
    }

    LaunchedEffect(drawerState.currentValue, pendingContentFocusTransfer) {
        if (!pendingContentFocusTransfer || drawerState.currentValue != DrawerValue.Closed) {
            return@LaunchedEffect
        }
        repeat(2) { withFrameNanos { } }
        runCatching { contentFocusRequester.requestFocus() }
        pendingContentFocusTransfer = false
    }

    LaunchedEffect(drawerState.currentValue, selectedDrawerRoute, showSidebar, pendingSidebarFocusRequest) {
        if (!showSidebar || !pendingSidebarFocusRequest || drawerState.currentValue != DrawerValue.Open) {
            return@LaunchedEffect
        }
        val targetRoute = selectedDrawerRoute ?: drawerItems.firstOrNull()?.route ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        val requester = drawerItemFocusRequesters[targetRoute] ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        repeat(2) { withFrameNanos { } }
        runCatching { requester.requestFocus() }
        pendingSidebarFocusRequest = false
    }

    SidebarFocusRecoveryEffect(
        drawerItems = drawerItems,
        selectedDrawerRoute = selectedDrawerRoute,
        drawerItemFocusRequesters = drawerItemFocusRequesters,
        sidebarOwnsFocus = showSidebar && drawerState.currentValue == DrawerValue.Open
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = { drawerValue ->
            if (showSidebar) {
                val drawerWidth = if (drawerValue == DrawerValue.Open) openDrawerWidth else closedDrawerWidth
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(drawerWidth)
                        .background(NuvioTheme.colors.Background)
                        .padding(NuvioTheme.spacing.card.outer)
                        .selectableGroup()
                        .onPreviewKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyDown) {
                                legacyDrawerInteractionVersion++
                            }
                            val closeKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                            if (keyEvent.key == closeKey && keyEvent.type == KeyEventType.KeyDown) {
                                drawerState.setValue(DrawerValue.Closed)
                                pendingContentFocusTransfer = false
                                true
                            } else {
                                false
                            }
                        }
                ) {
                    val isExpanded = drawerValue == DrawerValue.Open
                    val itemWidth by animateDpAsState(
                        targetValue = if (isExpanded) openDrawerItemWidth else NuvioTheme.sizes.avatars.md,
                        animationSpec = tween(durationMillis = NuvioMotion.tokens.durations.fast, easing = NuvioMotion.tokens.easings.standard),
                        label = "legacySidebarItemWidth"
                    )

                    if (isExpanded) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                        ) {
                            Spacer(modifier = Modifier.height(30.dp))
                            if (showProfileSelector && activeProfileName.isNotEmpty()) {
                                var isProfileFocused by remember { mutableStateOf(false) }
                                val profileItemShape = NuvioTheme.shapes.navItem
                                val profileLeadingInset = NuvioTheme.spacing.lg + NuvioTheme.spacing.xxs
                                val profileAvatarSize = NuvioTheme.sizes.sidebar.leadingVisual
                                val profileLabelStart = 60.dp
                                val profileGapAfterAvatar =
                                    (profileLabelStart - profileLeadingInset - profileAvatarSize).coerceAtLeast(NuvioTheme.spacing.none)
                                val profileBgColor = if (isProfileFocused) NuvioTheme.colors.FocusBackground else Color.Transparent
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .width(itemWidth)
                                            .height(sidebarTokens.itemHeight)
                                            .background(color = profileBgColor, shape = profileItemShape)
                                            .onFocusChanged { isProfileFocused = it.isFocused }
                                            .clickable {
                                                onSwitchProfile()
                                                drawerState.setValue(DrawerValue.Closed)
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Spacer(modifier = Modifier.width(profileLeadingInset))
                                        ProfileAvatarCircle(
                                            name = activeProfileName,
                                            colorHex = activeProfileColorHex,
                                            size = profileAvatarSize,
                                            avatarImageUrl = activeProfileAvatarImageUrl,
                                            imageCrossfade = false
                                        )
                                        Spacer(modifier = Modifier.width(profileGapAfterAvatar))
                                        Text(
                                            text = activeProfileName,
                                            color = if (isProfileFocused) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Start,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            } else {
                                BrandWordmark(
                                    contentDescription = stringResource(R.string.app_name),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(y = 28.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(menuItemSpacing(drawerItems.size)),
                        horizontalAlignment = Alignment.Start
                    ) {
                        drawerItems.forEach { item ->
                            key(item.route) {
                                LegacySidebarButton(
                                    label = item.label,
                                    iconRes = item.iconRes,
                                    icon = item.icon,
                                    selected = selectedDrawerRoute == item.route,
                                    expanded = isExpanded,
                                    onClick = {
                                        keyboardController?.hide()
                                        onNavigate(item.route)
                                        navigateToDrawerRoute(
                                            navController = navController,
                                            currentRoute = currentRoute,
                                            targetRoute = item.route
                                        )
                                        drawerState.setValue(DrawerValue.Closed)
                                        pendingContentFocusTransfer = currentRoute == item.route
                                    },
                                    modifier = Modifier.focusRequester(
                                        drawerItemFocusRequesters.getValue(item.route)
                                    )
                                        .width(itemWidth)
                                        .offset(x = NuvioTheme.spacing.md)
                                )
                        }
                    }
                }
            }
        }
        }
    ) {
        val contentStartPadding by animateDpAsState(
            targetValue = if (showSidebar && !sidebarCollapsed) {
                NuvioLayout.tokens.sidebarContentOffset
            } else {
                NuvioTheme.spacing.none
            },
            animationSpec = tween(NuvioMotion.tokens.durations.medium),
            label = "contentStartPadding"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = contentStartPadding)
                .onPreviewKeyEvent { keyEvent ->
                    // Long-press Back on a root route directly opens the sidebar,
                    // bypassing the "scroll row to start" BackHandler in home content.
                    if (keyEvent.key == Key.Back) {
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            showSidebar &&
                            drawerState.currentValue == DrawerValue.Closed &&
                            currentRoute in rootRoutes &&
                            keyEvent.nativeKeyEvent.isLongPress
                        ) {
                            if (!longPressBackHeld.value) {
                                longPressBackHeld.value = true
                                pendingSidebarFocusRequest = true
                                drawerState.setValue(DrawerValue.Open)
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (longPressBackHeld.value) {
                            if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
                .onKeyEvent { keyEvent ->
                    val openKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                    if (
                        showSidebar &&
                        drawerState.currentValue == DrawerValue.Closed &&
                        keyEvent.type == KeyEventType.KeyDown &&
                        keyEvent.key == openKey
                    ) {
                        if (focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)) {
                            true
                        } else {
                            pendingSidebarFocusRequest = true
                            drawerState.setValue(DrawerValue.Open)
                            true
                        }
                    } else {
                        false
                    }
                }
        ) {
            CompositionLocalProvider(
                LocalSidebarExpanded provides (drawerState.currentValue == DrawerValue.Open),
                LocalContentFocusRequester provides contentFocusRequester
            ) {
                NuvioNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    hideBuiltInHeaders = hideBuiltInHeaders
                )
            }
        }
    }
}

@Composable
private fun LegacySidebarButton(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val itemShape = NuvioTheme.shapes.navItem
    val backgroundColor by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.FocusBackground
            expanded && selected -> NuvioTheme.colors.Secondary
            else -> Color.Transparent
        },
        label = "legacySidebarItemBackground"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.OnSecondary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "legacySidebarItemContent"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isFocused -> NuvioTheme.colors.TextPrimary
            expanded && selected -> NuvioTheme.colors.OnSecondary
            selected -> NuvioTheme.colors.Secondary
            !expanded -> NuvioTheme.colors.TextTertiary
            else -> NuvioTheme.colors.TextSecondary
        },
        label = "legacySidebarItemIconTint"
    )
    val selectedCollapsedIconBrush = if (selected && !expanded) {
        NuvioTheme.palette.accentBrush()
    } else {
        null
    }
    val itemScale by animateFloatAsState(
        targetValue = if (isFocused && expanded) 1.1f else 1f,
        animationSpec = tween(durationMillis = NuvioMotion.tokens.durations.fast, easing = NuvioMotion.tokens.easings.standard),
        label = "legacySidebarItemScale"
    )

    Card(
        onClick = onClick,
        modifier = modifier
            .height(NuvioComponents.tokens.sidebar.itemHeight)
            .graphicsLayer {
                scaleX = itemScale
                scaleY = itemScale
                transformOrigin = TransformOrigin.Center
            }
            .focusProperties { canFocus = expanded }
            .onFocusChanged { isFocused = it.hasFocus },
        colors = CardDefaults.colors(
            containerColor = backgroundColor,
            focusedContainerColor = backgroundColor,
        ),
        border = CardDefaults.border(
            border = androidx.tv.material3.Border.None,
            focusedBorder = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(NuvioStrokes.tokens.thin, Color.Transparent),
                shape = itemShape
            )
        ),
        shape = CardDefaults.shape(shape = itemShape),
        scale = CardDefaults.scale(focusedScale = 1f, pressedScale = 1f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        DrawerItemIcon(
            iconRes = iconRes,
            icon = icon,
            tint = iconTint,
            brush = selectedCollapsedIconBrush,
            modifier = Modifier
                .size(NuvioComponents.tokens.sidebar.iconSize)
                .align(Alignment.CenterStart)
                .offset(x = 13.dp)
        )
        if (expanded) {
            com.nuvio.tv.ui.components.AutoResizeText(
                text = label,
                color = contentColor,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 54.dp, end = 14.dp)
            )
        }
    }
}
}

@Composable
private fun ModernSidebarScaffold(
    menuBridge: com.nuvio.tv.ui.components.AppMenuBridge,
    longPressBackHeld: MutableState<Boolean>,
    navController: NavHostController,
    startDestination: String,
    currentRoute: String?,
    rootRoutes: Set<String>,
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    selectedDrawerItem: DrawerItem,
    sidebarCollapsed: Boolean,
    modernSidebarBlurEnabled: Boolean,
    hideBuiltInHeaders: Boolean,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    onNavigate: (String) -> Unit,
    onExitApp: () -> Unit
) {
    val showSidebar = currentRoute in rootRoutes
    // A streaming service's page opens the menu on Back too (see AppMenuBridge): only the
    // expanded menu, no pill. Back with the menu open then returns Home.
    // RCTV (owner): never in the full player (a channel, movie or episode on the whole screen):
    // there Left is the player's, and the menu never shows.
    val onPlayerRoute = currentRoute?.startsWith("player/") == true
    val serviceHome = !showSidebar && !onPlayerRoute && menuBridge.pageOpensMenu
    val menuRoute = (showSidebar || serviceHome) && !onPlayerRoute
    // On a service's page the menu has Home picked (that's where Back goes).
    val menuSelectedRoute = selectedDrawerRoute ?: if (serviceHome) Screen.Home.route else null
    val sidebarTokens = NuvioComponents.tokens.sidebar
    val collapsedSidebarWidth = if (sidebarCollapsed) NuvioTheme.spacing.none else sidebarTokens.collapsedWidth
    val openSidebarWidth = sidebarTokens.expandedWidth

    val focusManager = LocalFocusManager.current
    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val contentFocusRequester = remember { FocusRequester() }
    val drawerItemFocusRequesters = rememberDrawerItemFocusRequesters(drawerItems)
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    var isSidebarExpanded by remember { mutableStateOf(false) }
    var sidebarCollapsePending by remember { mutableStateOf(false) }
    var pendingContentFocusTransfer by remember { mutableStateOf(false) }
    var pendingSidebarFocusRequest by remember { mutableStateOf(false) }
    var focusedDrawerIndex by remember { mutableStateOf(-1) }
    // RCTV (owner): whether the menu has the focus (so it's never open without it).
    var sidebarHasFocus by remember { mutableStateOf(false) }
    var isFloatingPillIconOnly by remember { mutableStateOf(false) }
    var pillExpandRequestCount by remember { mutableIntStateOf(0) }
    val keepFloatingPillExpanded = false
    val keepSidebarFocusDuringCollapse =
        isSidebarExpanded || sidebarCollapsePending || pendingContentFocusTransfer
    val hasSidebarProfileItem = showProfileSelector && activeProfileName.isNotEmpty()
    val sidebarTopBoundaryIndex = if (hasSidebarProfileItem) drawerItems.size else 0

    SideEffect {
        menuBridge.open = {
            isSidebarExpanded = true
            sidebarCollapsePending = false
            pendingSidebarFocusRequest = true
        }
        menuBridge.close = {
            if (isSidebarExpanded) {
                pendingSidebarFocusRequest = false
                isSidebarExpanded = false
                sidebarCollapsePending = false
            }
        }
        menuBridge.isMenuOpen = { isSidebarExpanded }
        menuBridge.canOpen = { menuRoute }
        menuBridge.exitApp = { onExitApp() }
    }
    androidx.compose.runtime.DisposableEffect(menuBridge) {
        onDispose {
            menuBridge.canOpen = { false }
            menuBridge.open = {}
        }
    }

    LaunchedEffect(menuRoute) {
        if (!menuRoute) {
            isSidebarExpanded = false
            sidebarCollapsePending = false
            pendingContentFocusTransfer = false
            pendingSidebarFocusRequest = false
            isFloatingPillIconOnly = false
        }
    }

    // Collapse sidebar when navigating between root routes (e.g. Settings -> Home via Back)
    LaunchedEffect(currentRoute) {
        if (isSidebarExpanded && showSidebar) {
            sidebarCollapsePending = true
        }
    }

    LaunchedEffect(keepFloatingPillExpanded, showSidebar) {
        if (!showSidebar || keepFloatingPillExpanded) {
            isFloatingPillIconOnly = false
        }
    }

    // Expand pill label briefly after navigating to a different root route
    LaunchedEffect(selectedDrawerRoute) {
        if (showSidebar && !isSidebarExpanded) {
            isFloatingPillIconOnly = false
            pillExpandRequestCount++
        }
    }

    // RCTV (owner's rule): Back opens the menu only on Home, Guide, Sports and Movies & TV; on every
    // other page it goes back.
    BackHandler(enabled = currentRoute in menuOnBackRoutes && !isSidebarExpanded && !sidebarCollapsePending) {
        isSidebarExpanded = true
        sidebarCollapsePending = false
        pendingSidebarFocusRequest = true
    }

    // RCTV (owner's rule): Back with the menu open closes the app, on every page.
    BackHandler(enabled = currentRoute in rootRoutes && isSidebarExpanded && !sidebarCollapsePending) {
        if (longPressBackHeld.value) return@BackHandler
        onExitApp()
    }

    LaunchedEffect(sidebarCollapsePending, isSidebarExpanded, menuRoute) {
        if (!menuRoute || !sidebarCollapsePending) {
            return@LaunchedEffect
        }
        if (!isSidebarExpanded) {
            sidebarCollapsePending = false
            return@LaunchedEffect
        }
        delay(95L)
        isSidebarExpanded = false
        sidebarCollapsePending = false
    }

    // Auto-collapse the expanded sidebar after a short period of inactivity.
    // The timer resets every time focus moves between drawer items, so the

    // Auto-collapse the floating pill back to icon-only when the user reveals
    // its label (DPAD UP from content) and then leaves it idle. The DPAD DOWN
    // path already collapses it instantly, this just covers the case where the
    // user releases UP and walks away.
    LaunchedEffect(isFloatingPillIconOnly, keepFloatingPillExpanded, showSidebar, isSidebarExpanded, pillExpandRequestCount) {
        if (!showSidebar || isFloatingPillIconOnly || keepFloatingPillExpanded || isSidebarExpanded) {
            return@LaunchedEffect
        }
        delay(SIDEBAR_AUTO_COLLAPSE_DELAY_MS)
        isFloatingPillIconOnly = true
    }

    val sidebarVisible = (showSidebar && (isSidebarExpanded || !sidebarCollapsed)) || (serviceHome && isSidebarExpanded)
    val sidebarHazeState = remember { HazeState() }
    // Panel is always laid out at full expanded width; open/close is
    // purely a graphicsLayer transform (scale + alpha) so Compose never
    // re-layouts and haze doesn't re-render blur every frame.
    val sidebarWidth = if (sidebarVisible) openSidebarWidth else collapsedSidebarWidth
    val animationDuration = if (sidebarVisible) 400 else 300
    val animationEasing = if (sidebarVisible) FastOutSlowInEasing else FastOutLinearInEasing

    val sidebarSlideX = NuvioTheme.spacing.none
    val sidebarSurfaceAlpha by animateFloatAsState(
        targetValue = if (isSidebarExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = if (isSidebarExpanded) 280 else 200, easing = animationEasing),
        label = "sidebarSurfaceAlpha"
    )
    val shouldApplySidebarHaze = menuRoute && modernSidebarBlurEnabled
    val sidebarTransition = updateTransition(
        targetState = isSidebarExpanded,
        label = "sidebarTransition"
    )
    // Labels and icons are always at full size — the panel is rendered
    // complete and the open/close animation is purely graphicsLayer.
    val sidebarLabelAlpha = 1f
    val sidebarExpandProgress by sidebarTransition.animateFloat(
        transitionSpec = {
            if (targetState) {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelIn, easing = FastOutSlowInEasing)
            } else {
                tween(durationMillis = NuvioMotion.tokens.durations.sidebarPanelOut, easing = LinearOutSlowInEasing)
            }
        },
        label = "sidebarExpandProgress"
    ) { expanded ->
        if (expanded) 1f else 0f
    }

    // derivedStateOf prevents per-frame recomposition — only triggers when the boolean crosses the threshold
    val sidebarShowExpandedPanel by remember { derivedStateOf { sidebarExpandProgress > 0.01f } }
    val sidebarShowCollapsedPill by remember { derivedStateOf { sidebarExpandProgress < 0.98f } }

    val sidebarIconScale = 1f
    val sidebarBloomScale = 1f
    val sidebarDeflateOffsetX = NuvioTheme.spacing.none
    val sidebarDeflateOffsetY = NuvioTheme.spacing.none

    LaunchedEffect(isSidebarExpanded, sidebarCollapsePending, pendingContentFocusTransfer, menuRoute) {
        if (!menuRoute || !pendingContentFocusTransfer || isSidebarExpanded || sidebarCollapsePending) {
            return@LaunchedEffect
        }
        repeat(2) { withFrameNanos { } }
        runCatching { contentFocusRequester.requestFocus() }
        pendingContentFocusTransfer = false
    }

    LaunchedEffect(isSidebarExpanded, pendingSidebarFocusRequest, menuRoute, menuSelectedRoute) {
        if (!menuRoute || !pendingSidebarFocusRequest || !isSidebarExpanded) {
            return@LaunchedEffect
        }
        val targetRoute = menuSelectedRoute ?: drawerItems.firstOrNull()?.route ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        val requester = drawerItemFocusRequesters[targetRoute] ?: run {
            pendingSidebarFocusRequest = false
            return@LaunchedEffect
        }
        repeat(2) { withFrameNanos { } }
        // RCTV (owner): the menu always gets the focus once it shows, so Up and Down move in it
        // right away (it used to show without it now and then, and only Back got out). Tried
        // again for a moment: the menu may not be laid out yet, or the page may hold on to it.
        var attempt = 0
        do {
            if (attempt == SIDEBAR_FOCUS_FORCE_AFTER) focusManager.clearFocus(force = true)
            runCatching { requester.requestFocus() }
            withFrameNanos { }
            attempt++
        } while (!sidebarHasFocus && attempt < SIDEBAR_FOCUS_ATTEMPTS)
        pendingSidebarFocusRequest = false
        // Still not there (very rare): the menu doesn't stay open without the focus.
        if (!sidebarHasFocus) isSidebarExpanded = false
    }

    SidebarFocusRecoveryEffect(
        drawerItems = drawerItems,
        selectedDrawerRoute = menuSelectedRoute,
        drawerItemFocusRequesters = drawerItemFocusRequesters,
        sidebarOwnsFocus = menuRoute && isSidebarExpanded
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                // Consume all Back key events after long-press until released,
                // preventing the exit-app BackHandler from firing during the hold.
                if (longPressBackHeld.value && keyEvent.key == Key.Back) {
                    if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                    return@onPreviewKeyEvent true
                }
                false
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (shouldApplySidebarHaze) Modifier.hazeSource(state = sidebarHazeState)
                    else Modifier
                )
                .onPreviewKeyEvent { keyEvent ->
                    // Long-press Back on a root route directly opens the sidebar,
                    // bypassing the "scroll row to start" BackHandler in home content.
                    if (keyEvent.key == Key.Back) {
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            showSidebar &&
                            !isSidebarExpanded &&
                            !sidebarCollapsePending &&
                            currentRoute in rootRoutes &&
                            keyEvent.nativeKeyEvent.isLongPress
                        ) {
                            if (!longPressBackHeld.value) {
                                longPressBackHeld.value = true
                                isSidebarExpanded = true
                                sidebarCollapsePending = false
                                pendingSidebarFocusRequest = true
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (longPressBackHeld.value) {
                            if (keyEvent.type == KeyEventType.KeyUp) longPressBackHeld.value = false
                            return@onPreviewKeyEvent true
                        }
                    }
                    if (
                        isSidebarExpanded &&
                        !sidebarCollapsePending &&
                        keyEvent.type == KeyEventType.KeyDown &&
                        isBlockedContentKey(keyEvent.key)
                    ) {
                        // RCTV (owner): the menu is open but the page still had the focus: the
                        // press brings it to the menu (never stuck until Back).
                        if (!sidebarHasFocus) pendingSidebarFocusRequest = true
                        true
                    } else {
                        false
                    }
                }
                .onKeyEvent { keyEvent ->
                    if (menuRoute && !isSidebarExpanded && keyEvent.type == KeyEventType.KeyDown) {
                        if (showSidebar && !keepFloatingPillExpanded) {
                            when (keyEvent.key) {
                                Key.DirectionDown -> isFloatingPillIconOnly = true
                                Key.DirectionUp -> {
                                    isFloatingPillIconOnly = false
                                    pillExpandRequestCount++
                                }
                                else -> Unit
                            }
                        }
                        val openKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        if (keyEvent.key == openKey) {
                            if (focusManager.moveFocus(if (isRtl) FocusDirection.Right else FocusDirection.Left)) {
                                true
                            } else {
                                isSidebarExpanded = true
                                sidebarCollapsePending = false
                                pendingSidebarFocusRequest = true
                                true
                            }
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
        ) {
            CompositionLocalProvider(
                LocalSidebarExpanded provides isSidebarExpanded,
                LocalContentFocusRequester provides contentFocusRequester,
                com.nuvio.tv.ui.components.LocalAppMenuBridge provides menuBridge
            ) {
                NuvioNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    hideBuiltInHeaders = hideBuiltInHeaders
                )
            }
        }

        if (menuRoute && (sidebarVisible || sidebarShowExpandedPanel)) {
            val panelShape = RoundedCornerShape(sidebarTokens.panelRadius)
            val showExpandedPanel = isSidebarExpanded || sidebarShowExpandedPanel

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(openSidebarWidth)
                    .padding(start = NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs, top = NuvioTheme.spacing.lg, bottom = NuvioTheme.spacing.md, end = NuvioTheme.spacing.sm)
                    .graphicsLayer {
                        val progress = sidebarExpandProgress
                        alpha = sidebarSurfaceAlpha
                        val s = 0.92f + 0.08f * progress
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .onFocusChanged { sidebarHasFocus = it.hasFocus }
                    .selectableGroup()
                    .onPreviewKeyEvent { keyEvent ->
                        if (!isSidebarExpanded || keyEvent.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        when (keyEvent.key) {
                            Key.DirectionUp -> {
                                // RCTV (owner: "le doy para abajo y no se selecciona nada"): the
                                // next item up gets the focus by name, never a guess at what's
                                // above (that could land in the page behind the menu).
                                val above = (focusedDrawerIndex - 1).takeIf { focusedDrawerIndex in 1..drawerItems.lastIndex }
                                when {
                                    focusedDrawerIndex == sidebarTopBoundaryIndex -> Unit
                                    above != null -> drawerItems[above].route.let { route ->
                                        runCatching { drawerItemFocusRequesters[route]?.requestFocus() }
                                    }
                                    // The first item: up to the profile (just above it).
                                    else -> focusManager.moveFocus(FocusDirection.Up)
                                }
                                true
                            }

                            Key.DirectionDown -> {
                                // RCTV (owner): the same going down: from the profile to the first
                                // item, then one by one; the last one stays (never into the page).
                                val below = when {
                                    focusedDrawerIndex == drawerItems.size && hasSidebarProfileItem -> 0
                                    focusedDrawerIndex in 0 until drawerItems.lastIndex -> focusedDrawerIndex + 1
                                    else -> null
                                }
                                below?.let { index ->
                                    drawerItems.getOrNull(index)?.route?.let { route ->
                                        runCatching { drawerItemFocusRequesters[route]?.requestFocus() }
                                    }
                                }
                                true
                            }

                            Key.DirectionRight, Key.DirectionLeft -> {
                                val collapseKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                                if (keyEvent.key == collapseKey) {
                                    pendingContentFocusTransfer = false
                                    sidebarCollapsePending = true
                                    true
                                } else {
                                    false
                                }
                            }

                            else -> false
                        }
                    }
            ) {
                // Gone with the menu: it doesn't have the focus any more.
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sidebarHasFocus = false } }
                if (showExpandedPanel) {
                    ModernSidebarBlurPanel(
                        drawerItems = drawerItems,
                        selectedDrawerRoute = menuSelectedRoute,
                        keepSidebarFocusDuringCollapse = keepSidebarFocusDuringCollapse,
                        sidebarLabelAlpha = sidebarLabelAlpha,
                        sidebarIconScale = sidebarIconScale,
                        sidebarExpandProgress = sidebarExpandProgress,
                        isSidebarExpanded = isSidebarExpanded,
                        sidebarCollapsePending = sidebarCollapsePending,
                        blurEnabled = modernSidebarBlurEnabled,
                        sidebarHazeState = sidebarHazeState,
                        panelShape = panelShape,
                        drawerItemFocusRequesters = drawerItemFocusRequesters,
                        onDrawerItemFocused = { focusedDrawerIndex = it },
                        onDrawerItemClick = { targetRoute ->
                            keyboardController?.hide()
                            onNavigate(targetRoute)
                            navigateToDrawerRoute(
                                navController = navController,
                                currentRoute = currentRoute,
                                targetRoute = targetRoute
                            )
                            pendingSidebarFocusRequest = false
                            isSidebarExpanded = false
                            sidebarCollapsePending = false
                            pendingContentFocusTransfer = currentRoute == targetRoute
                        },
                        activeProfileName = activeProfileName,
                        activeProfileColorHex = activeProfileColorHex,
                        activeProfileAvatarImageUrl = activeProfileAvatarImageUrl,
                        showProfileSelector = showProfileSelector,
                        onSwitchProfile = onSwitchProfile
                    )
                }
            }

            // On the home page the pill shows only at the top, like Apple TV.
            val pillChromeVisible = (currentRoute != Screen.Home.route && currentRoute != Screen.MoviesTv.route) ||
                AppleHomeChrome.showSectionPill.value
            val pillChromeAlpha by animateFloatAsState(
                targetValue = if (pillChromeVisible) 1f else 0f,
                animationSpec = tween(durationMillis = 200),
                label = "homePillChrome"
            )
            if (
                // A streaming service's page has its own logo up top: no pill there.
                showSidebar &&
                !sidebarCollapsed &&
                sidebarShowCollapsedPill &&
                selectedDrawerRoute != Screen.Search.route &&
                pillChromeAlpha > 0.01f
            ) {
                CollapsedSidebarPill(
                    label = selectedDrawerItem.label,
                    iconRes = selectedDrawerItem.iconRes,
                    icon = selectedDrawerItem.icon,
                    iconOnly = isFloatingPillIconOnly && !keepFloatingPillExpanded,
                    blurEnabled = modernSidebarBlurEnabled,
                    hazeState = if (modernSidebarBlurEnabled) sidebarHazeState else null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                (NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs).roundToPx(),
                                (NuvioTheme.spacing.xl + sidebarDeflateOffsetY).roundToPx()
                            )
                        }
                        .graphicsLayer {
                            val progress = sidebarExpandProgress
                            alpha = (1f - progress) * pillChromeAlpha
                            val s = 0.9f + (0.1f * (1f - progress))
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0f)
                        },
                    onExpand = {
                        isSidebarExpanded = true
                        sidebarCollapsePending = false
                        pendingSidebarFocusRequest = true
                    }
                )
            }
        }
    }
}

@Composable
private fun CollapsedSidebarPill(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    iconOnly: Boolean,
    blurEnabled: Boolean,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit
) {
    // A "‹" hint, then a small pill with the section icon in a circle. RCTV redesign (owner): the
    // menu's own colors (midnight, a thin border, the blue-gray badge).
    val pillShape = RoundedCornerShape(NuvioRadii.tokens.full)
    val pillColor = RctvMenuColors.Panel

    Row(
        modifier = modifier
            .focusProperties { canFocus = false }
            .clickable(onClick = onExpand)
            .padding(horizontal = NuvioTheme.spacing.hairline, vertical = NuvioTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(pillShape)
                .then(
                    if (blurEnabled && hazeState != null) {
                        Modifier.hazeEffect(state = hazeState) {
                            blurRadius = 24.dp
                            inputScale = HazeInputScale.Fixed(0.66f)
                        }
                    } else {
                        Modifier
                    }
                )
                .background(color = pillColor, shape = pillShape)
                .border(width = 1.dp, color = RctvMenuColors.Edge, shape = pillShape)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(RctvMenuColors.Badge),
                    contentAlignment = Alignment.Center
                ) {
                    DrawerItemIcon(
                        iconRes = iconRes,
                        icon = icon,
                        tint = RctvMenuColors.Glyph,
                        modifier = Modifier.size(15.dp)
                    )
                }

                AnimatedVisibility(
                    visible = !iconOnly,
                    enter = expandHorizontally(
                            animationSpec = tween(NuvioMotion.tokens.durations.fast, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.Start,
                            clip = true
                        ),
                    exit = shrinkHorizontally(
                            animationSpec = tween(NuvioMotion.tokens.durations.fast, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.Start,
                            clip = true
                        )
                ) {
                    Text(
                        text = label,
                        color = RctvMenuColors.Label,
                        style = RctvMenuColors.label(false).copy(fontSize = 13.5.sp),
                        modifier = Modifier.padding(start = 7.dp, end = 8.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Menu sections where Back, once the menu is open, goes Home instead of leaving the app: on the
 * Guide and Sports, Back goes up to the top, then opens the menu, then returns Home.
 */
/** RCTV (owner's rule): the only pages where Back opens the menu (on every other page Back goes back). */
private val menuOnBackRoutes: Set<String> = setOf(
    Screen.Home.route,
    Screen.LiveTv.route,
    Screen.Sports.route,
    Screen.MoviesTv.route
)

/** RCTV (owner): Light's menu order. */
private val RCTV_LIGHT_MENU_ORDER: List<String> = listOf(
    Screen.Home.route,
    Screen.Search.route,
    Screen.WhatToWatch.route,
    Screen.Library.route,
    Screen.Settings.route
)

/**
 * RCTV (owner): the space between the menu's buttons: a short menu (Light's four) spread out down
 * the side as in Full, not bunched in the middle.
 */
private fun menuItemSpacing(itemCount: Int) = if (itemCount <= 5) 34.dp else 10.dp

/** RCTV Control, Light plan: the menu's only sections (Home is movies and series). */
private val RCTV_LIGHT_MENU_ROUTES: Set<String> = setOf(
    Screen.Search.route,
    Screen.Home.route,
    Screen.WhatToWatch.route,
    Screen.Library.route,
    Screen.Settings.route
)

/** RCTV: a Kids profile has no Sports pages (their games play on sports channels). */
private val KIDS_HIDDEN_ROUTES: Set<String> = setOf(
    Screen.Sports.route,
    Screen.SportsFavorites.route,
    Screen.SportsTeams.route,
    Screen.SportsLeagueDetail.route,
    Screen.SportsTeamDetail.route,
    Screen.SportsGameDetail.route,
    // A Home banner's Live TV channel.
    Screen.RctvLiveChannel.route,
    // "What to Watch?" picks from every movie and series, not only children's.
    Screen.WhatToWatch.route
)

/** RCTV Control: pages only Full has (live TV, channels, sports); Light never stays on them. */
private val RCTV_FULL_ONLY_ROUTES: Set<String> = setOf(
    Screen.LiveTv.route,
    Screen.MoviesTv.route,
    Screen.ChannelProfile.route,
    Screen.Sports.route,
    Screen.SportsFavorites.route,
    Screen.SportsTeams.route,
    Screen.SportsLeagueDetail.route,
    Screen.SportsTeamDetail.route,
    Screen.SportsGameDetail.route,
    // A Home banner's Live TV channel.
    Screen.RctvLiveChannel.route
)

private fun navigateToDrawerRoute(
    navController: NavHostController,
    currentRoute: String?,
    targetRoute: String
) {
    if (currentRoute == targetRoute) {
        // Home and Movies & TV share Home's ViewModel, so both scroll back to the top this way.
        if (targetRoute == Screen.Home.route || targetRoute == Screen.MoviesTv.route) {
            // Scroll Home to top by clearing saved focus/scroll state on the ViewModel.
            val homeEntry = try {
                navController.getBackStackEntry(Screen.Home.route)
            } catch (_: IllegalArgumentException) {
                // "home" not yet on the back stack (e.g. nav graph not fully initialized).
                return
            }
            val homeViewModel = androidx.lifecycle.ViewModelProvider(homeEntry)[com.nuvio.tv.ui.screens.home.HomeViewModel::class.java]
            homeViewModel.requestScrollToTop()
        }
        return
    }
    try {
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    } catch (e: IllegalArgumentException) {
        Log.w("NuvioNavigation", "Route not found in nav graph: $targetRoute", e)
    }
}

/** RCTV (owner): frames the menu keeps asking for the focus once it opens, until it has it. */
private const val SIDEBAR_FOCUS_ATTEMPTS = 14

/** RCTV: after this many tries, the page's hold on the focus is let go first. */
private const val SIDEBAR_FOCUS_FORCE_AFTER = 3

private fun isBlockedContentKey(key: Key): Boolean {
    return key == Key.DirectionUp ||
        key == Key.DirectionDown ||
        key == Key.DirectionLeft ||
        key == Key.DirectionRight ||
        key == Key.DirectionCenter ||
        key == Key.Enter
}

@Composable
private fun DrawerItemIcon(
    iconRes: Int?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    tint: Color = androidx.tv.material3.LocalContentColor.current,
    brush: Brush? = null
) {
    val iconModifier = if (brush == null) {
        modifier
    } else {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = brush, blendMode = BlendMode.SrcIn)
                }
            }
    }
    val iconTint = if (brush == null) tint else Color.White
    when {
        icon != null -> Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )

        iconRes != null -> Icon(
            painter = rememberRawSvgPainter(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = iconModifier
        )
    }
}

@Composable
private fun rememberRawSvgPainter(rawIconRes: Int): Painter {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sizePx = with(density) { NuvioTheme.spacing.xl.roundToPx() }
    return rememberAsyncImagePainter(
        model = ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
            .data(rawIconRes)
            .size(sizePx)
            .build()
    )
}

object LocaleCache {
    const val UNSET = "__UNSET__"

    @Volatile
    var localeTag: String = UNSET
}

/** RCTV, "Creating Your Experience": how long Home's rows usually take (its half of the bar creeps up meanwhile). */
private const val EXPERIENCE_HOME_EXPECTED_MS = 8_000L
/** How often the bar is updated. */
private const val EXPERIENCE_TICK_MS = 150L
/** How long the full bar shows before the screen goes. */
private const val EXPERIENCE_FILL_MS = 500L
/** RCTV: how often Home checks whether to ask "Please Update Your Experience". */
private const val UPDATE_CHECK_MS = 60_000L
