package com.nuvio.tv.ui.navigation

import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.components.PlaybackAvailabilityProvider
import com.nuvio.tv.ui.components.LocalPlaybackAvailability
import com.nuvio.tv.ui.components.canStream
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.R

import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.nuvio.tv.core.build.AppFeaturePolicy
import com.nuvio.tv.ui.screens.CatalogSeeAllScreen
import com.nuvio.tv.ui.screens.detail.MetaDetailsScreen
import com.nuvio.tv.ui.screens.home.HomeScreen
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.ui.screens.home.refreshPosterLibraryStatus
import com.nuvio.tv.ui.screens.home.togglePosterLibrary
import com.nuvio.tv.ui.screens.addon.AddonManagerScreen
import com.nuvio.tv.ui.screens.addon.CatalogOrderScreen
import com.nuvio.tv.ui.screens.library.LibraryScreen
import com.nuvio.tv.ui.screens.livetv.IptvSourcesScreen
import com.nuvio.tv.ui.screens.livetv.LiveTvScreen
import com.nuvio.tv.ui.screens.livetv.LiveTvViewModel
import com.nuvio.tv.ui.screens.channelprofile.ChannelProfileScreen
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.screens.disneyplus.DisneyPlusScreen
import com.nuvio.tv.ui.screens.studios.StudioGroupScreen
import com.nuvio.tv.ui.screens.sports.GameDetailScreen
import com.nuvio.tv.ui.screens.sports.LeagueDetailScreen
import com.nuvio.tv.ui.screens.sports.SportsFavoritesScreen
import com.nuvio.tv.ui.screens.sports.SportsScreen
import com.nuvio.tv.ui.screens.sports.TeamDetailScreen
import com.nuvio.tv.ui.screens.sports.TeamsBrowseScreen
import com.nuvio.tv.ui.screens.player.PlayerExitReason
import com.nuvio.tv.ui.screens.player.PlayerScreen
import com.nuvio.tv.ui.screens.player.PostPlayRecommendation
import com.nuvio.tv.ui.screens.plugin.PluginScreen
import com.nuvio.tv.ui.screens.search.DiscoverScreen
import com.nuvio.tv.ui.screens.search.SearchScreen
import com.nuvio.tv.ui.screens.settings.AboutScreen
import com.nuvio.tv.ui.screens.settings.LayoutSettingsScreen
import com.nuvio.tv.ui.screens.settings.LicensesAttributionsScreen
import com.nuvio.tv.ui.screens.settings.PlaybackSettingsScreen
import com.nuvio.tv.ui.screens.settings.SettingsScreen
import com.nuvio.tv.ui.screens.settings.SupportersContributorsScreen
import com.nuvio.tv.ui.screens.settings.ThemeSettingsScreen
import com.nuvio.tv.ui.screens.settings.TrackingSettingsScreen
import com.nuvio.tv.ui.screens.settings.TmdbSettingsScreen
import com.nuvio.tv.ui.screens.stream.StreamScreen
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.account.AuthQrSignInScreen
import com.nuvio.tv.ui.screens.cast.CastDetailScreen
import com.nuvio.tv.ui.screens.profile.ProfileSelectionMode
import com.nuvio.tv.ui.screens.profile.ProfileSelectionScreen
import com.nuvio.tv.ui.screens.tmdb.TmdbEntityBrowseScreen
import com.nuvio.tv.ui.screens.home.HeroBackdropState

/** Builds the game detail route for any [SportsEvent] tapped from a scoreboard card, anywhere in Sports. */
/**
 * What choosing a game does: a live one plays right away on the channel showing it, in the
 * Guide's player like any channel; an upcoming or finished one opens its page.
 */
@androidx.compose.runtime.Composable
private fun rememberGameOpener(
    navController: NavHostController,
    /** RCTV: false: live at once (a game about to start has nothing to start over from). */
    withRecordings: Boolean = true
): (SportsEvent) -> Unit =
    com.nuvio.tv.ui.screens.sports.rememberSportsGameOpener(
        onOpenGamePage = { event -> navController.navigate(gameDetailRoute(event)) },
        // RCTV Cloud DVR: a live game being recorded can start from the beginning (its recording).
        onOpenRoute = if (withRecordings) { route -> navController.navigate(route) } else null,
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
        // A Banana Ball game streaming on YouTube (no channel showing it): played live, like a channel
        // (RCTV, owner's choice: in the app's player again).
        onPlayStream = { url, event ->
            navController.navigate(
                Screen.Player.createRoute(
                    streamUrl = url,
                    title = "${event.leagueName ?: event.sportName ?: ""} · YouTube".trimStart(' ', '·'),
                    contentType = "live",
                    contentName = event.name,
                    logo = event.homeTeamBadgeUrl
                )
            )
        }
    )

/**
 * RCTV: a Live TV program's movie or episode, played from its sources the Auto Stream way (the best
 * source picked, no list): "Watch From Beginning" ([fromBeginning]) or "Watch VOD".
 */
private fun liveVodRoute(target: com.nuvio.tv.data.livetv.LiveVodTarget, fromBeginning: Boolean): String =
    Screen.Stream.createRoute(
        videoId = target.videoId,
        contentType = target.contentType,
        title = target.title,
        poster = target.match.poster,
        backdrop = target.match.backdrop,
        logo = target.logo,
        season = target.season,
        episode = target.episode,
        episodeName = target.episodeName,
        year = target.year,
        contentId = target.imdbId,
        contentName = target.title,
        startFromBeginning = fromBeginning
    )

/** RCTV (owner): what a Catch Up recording opens the player with (never saved to Continue Watching). */
private const val CATCH_UP_CONTENT_TYPE = "catchup"

/** RCTV Control: where a Home banner's button goes. */
private fun rctvBannerRoute(action: com.nuvio.tv.core.rctvcontrol.RctvBannerAction): String = when (action) {
    is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Collection -> Screen.RctvCollection.createRoute(action.collectionId)
    is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Game -> gameDetailRoute(bannerGameEvent(action))
    is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Team ->
        Screen.SportsTeamDetail.createRoute(action.leagueId, action.teamId, action.name, action.logoUrl, action.color)
    is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.League ->
        Screen.SportsLeagueDetail.createRoute(action.leagueId, action.name, action.sportName, action.logoUrl)
    is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Channel -> Screen.RctvLiveChannel.createRoute(action.name)
}

/** A banner's game as an event: its page reads the score and the rest itself; until then, by its start time. */
private fun bannerGameEvent(action: com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Game): SportsEvent {
    val now = System.currentTimeMillis()
    val start = action.startMs
    val status = when {
        start == null || start > now -> com.nuvio.tv.domain.model.SportsEventStatus.UPCOMING
        now - start < 4L * 60 * 60 * 1000 -> com.nuvio.tv.domain.model.SportsEventStatus.LIVE
        else -> com.nuvio.tv.domain.model.SportsEventStatus.FINISHED
    }
    return SportsEvent(
        id = action.eventId,
        name = action.name,
        sportName = action.sportName.ifBlank { null },
        leagueId = action.leagueId,
        leagueName = action.leagueName.ifBlank { null },
        homeTeamId = action.home?.id,
        homeTeamName = action.home?.name.orEmpty(),
        homeTeamBadgeUrl = action.home?.logoUrl,
        awayTeamId = action.away?.id,
        awayTeamName = action.away?.name.orEmpty(),
        awayTeamBadgeUrl = action.away?.logoUrl,
        homeScore = null,
        awayScore = null,
        startTimeMs = start,
        venue = null,
        status = status
    )
}

/**
 * RCTV (owner): a banner's button. A game's PLAY plays it live right away (on the channel showing
 * it, like a game anywhere in Sports); one not on yet (or no channel showing it) opens its page.
 */
@Composable
private fun rememberBannerOpener(navController: NavHostController): (com.nuvio.tv.core.rctvcontrol.RctvBannerAction) -> Unit {
    val openGame = rememberGameOpener(navController)
    return { action ->
        if (action is com.nuvio.tv.core.rctvcontrol.RctvBannerAction.Game) {
            openGame(bannerGameEvent(action))
        } else {
            navController.navigate(rctvBannerRoute(action))
        }
    }
}

internal fun gameDetailRoute(event: SportsEvent): String = Screen.SportsGameDetail.createRoute(
    eventId = event.id,
    name = event.name,
    sportName = event.sportName,
    leagueId = event.leagueId,
    leagueName = event.leagueName,
    homeTeamId = event.homeTeamId,
    homeTeamName = event.homeTeamName,
    homeTeamBadgeUrl = event.homeTeamBadgeUrl,
    homeScore = event.homeScore,
    awayTeamId = event.awayTeamId,
    awayTeamName = event.awayTeamName,
    awayTeamBadgeUrl = event.awayTeamBadgeUrl,
    awayScore = event.awayScore,
    startTimeMs = event.startTimeMs,
    venue = event.venue,
    status = event.status.name,
    statusDetail = event.statusDetail
)

/** A team's page; null for a team without its league (it can't be looked up). */
private fun teamDetailRoute(team: com.nuvio.tv.domain.model.SportsTeam): String? {
    val leagueId = team.leagueId?.takeIf { it.contains(':') } ?: return null
    return Screen.SportsTeamDetail.createRoute(
        leagueId = leagueId,
        teamId = team.id,
        name = team.name,
        badgeUrl = team.badgeUrl,
        color = team.color
    )
}

/** Stream route for resuming a Continue Watching card from the Disney+ page (back returns to Disney+). */
private fun disneyContinueWatchingRoute(item: ContinueWatchingItem, startFromBeginning: Boolean = false): String = when (item) {
    is ContinueWatchingItem.InProgress -> Screen.Stream.createRoute(
        videoId = item.progress.videoId,
        contentType = item.progress.contentType,
        title = item.progress.name,
        poster = item.progress.poster,
        backdrop = item.progress.backdrop,
        logo = item.progress.logo,
        season = item.progress.season,
        episode = item.progress.episode,
        episodeName = item.progress.episodeTitle,
        contentId = item.progress.contentId,
        contentName = item.progress.name,
        returnToDetailOnBack = item.progress.contentType.equals("series", ignoreCase = true),
        startFromBeginning = startFromBeginning,
        contentLanguage = item.contentLanguage
    )
    is ContinueWatchingItem.NextUp -> Screen.Stream.createRoute(
        videoId = item.info.videoId,
        contentType = item.info.contentType,
        title = item.info.name,
        poster = item.info.poster,
        backdrop = item.info.backdrop,
        logo = item.info.logo,
        season = item.info.season,
        episode = item.info.episode,
        episodeName = item.info.episodeTitle,
        contentId = item.info.contentId,
        contentName = item.info.name,
        returnToDetailOnBack = item.info.contentType.equals("series", ignoreCase = true),
        startFromBeginning = startFromBeginning,
        contentLanguage = item.info.contentLanguage
    )
}

@Composable
fun NuvioNavHost(
    navController: NavHostController,
    startDestination: String = Screen.Home.route,
    hideBuiltInHeaders: Boolean = false
) {
    PlaybackAvailabilityProvider {
        PlaybackNavHost(navController, startDestination, hideBuiltInHeaders)
        // RCTV (owner: "una notificación arriba cuando faltan 10 minutos para un juego, 5 minutos y
        // 2 minutos… y ahí tú le das y te lleva el juego"): the Library's games, over everything;
        // Watch opens the game as Sports does, on the channel showing it (its pregame now).
        val openGame = rememberGameOpener(navController, withRecordings = false)
        val reminderContext = LocalContext.current
        com.nuvio.tv.ui.components.GameReminderHost(
            onWatch = { event ->
                if (event.id.startsWith(com.nuvio.tv.data.sports.GameReminders.SHOW_PREFIX)) {
                    // RCTV (owner, 17 Dec): a DVR show's reminder: its channel, live.
                    com.nuvio.tv.ui.components.showReminderChannel(reminderContext, event)?.let { channel ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                streamUrl = channel.streamUrl,
                                title = channel.name,
                                contentType = "live",
                                contentName = channel.name,
                                logo = channel.logoUrl
                            )
                        )
                    }
                } else {
                    openGame(event.copy(status = com.nuvio.tv.domain.model.SportsEventStatus.LIVE))
                }
            }
        )
    }
}

@Composable
private fun PlaybackNavHost(
    navController: NavHostController,
    startDestination: String,
    hideBuiltInHeaders: Boolean
) {
    val playbackAvailability = LocalPlaybackAvailability.current
    val context = LocalContext.current
    fun isStreamToPlayer(from: String, to: String): Boolean {
        return from.startsWith("stream/") && to.startsWith("player/")
    }

    fun isPlayerToStream(from: String, to: String): Boolean {
        return from.startsWith("player/") && to.startsWith("stream/")
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            val from = initialState.destination.route.orEmpty()
            val to = targetState.destination.route.orEmpty()
            val isAutoPlayNav = targetState.arguments
                ?.getString("autoPlayNav")
                ?.toBooleanStrictOrNull() == true
            if (isStreamToPlayer(from, to) && isAutoPlayNav) {
                EnterTransition.None
            } else {
                fadeIn(animationSpec = tween(PAGE_FADE_MS))
            }
        },
        exitTransition = {
            val from = initialState.destination.route.orEmpty()
            val to = targetState.destination.route.orEmpty()
            val isAutoPlayNav = targetState.arguments
                ?.getString("autoPlayNav")
                ?.toBooleanStrictOrNull() == true
            if (isStreamToPlayer(from, to) && isAutoPlayNav) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(PAGE_FADE_MS))
            }
        },
        popEnterTransition = {
            val from = initialState.destination.route.orEmpty()
            val to = targetState.destination.route.orEmpty()
            val isAutoPlayNav = initialState.arguments
                ?.getString("autoPlayNav")
                ?.toBooleanStrictOrNull() == true
            if (isPlayerToStream(from, to) && isAutoPlayNav) {
                EnterTransition.None
            } else {
                fadeIn(animationSpec = tween(PAGE_FADE_MS))
            }
        },
        popExitTransition = {
            val from = initialState.destination.route.orEmpty()
            val to = targetState.destination.route.orEmpty()
            val isAutoPlayNav = initialState.arguments
                ?.getString("autoPlayNav")
                ?.toBooleanStrictOrNull() == true
            if (isPlayerToStream(from, to) && isAutoPlayNav) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(PAGE_FADE_MS))
            }
        }
    ) {
        composable(Screen.Home.route) { backStackEntry ->
            val homeViewModel: HomeViewModel = androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
            // RCTV (owner): the whole app's Home (Live TV, Sports, movies and series); Movies & TV
            // keeps the Home of movies and series. Light (no Live TV or Sports) and Kids keep that one.
            val light = com.nuvio.tv.ui.components.LocalRctvPlan.current == com.nuvio.tv.core.rctvcontrol.RctvPlan.LIGHT
            val kids = com.nuvio.tv.ui.components.LocalKidsProfile.current
            if (light || kids) {
                HomeRouteContent(navController = navController, viewModel = homeViewModel)
            } else {
                MainHomeRouteContent(navController = navController, homeViewModel = homeViewModel)
            }
        }

        // "Movies & TV" in the menu: the Home of movies and series. It uses Home's own ViewModel
        // (the new Home reads its Continue Watching), so nothing loads twice.
        composable(Screen.MoviesTv.route) { backStackEntry ->
            val homeBackStackEntry = androidx.compose.runtime.remember(backStackEntry) {
                try { navController.getBackStackEntry(Screen.Home.route) } catch (_: Exception) { null }
            }
            val homeViewModel: HomeViewModel =
                if (homeBackStackEntry != null) {
                    androidx.hilt.navigation.compose.hiltViewModel(homeBackStackEntry)
                } else {
                    androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
                }
            HomeRouteContent(navController = navController, viewModel = homeViewModel)
        }

        composable(
            route = Screen.Detail.route,
            arguments = listOf(
                navArgument("itemId") { type = NavType.StringType },
                navArgument("itemType") { type = NavType.StringType },
                navArgument("addonBaseUrl") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("returnFocusSeason") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("returnFocusEpisode") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("returnToHomeOnBack") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("heroBackdropUrl") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("playOnLoad") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("manualSelection") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("liveAirings") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("exactEpisode") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                }
            )
        ) { backStackEntry ->
            val detailArgs = backStackEntry.arguments
            val savedState = backStackEntry.savedStateHandle
            val returnToHomeOnBack = detailArgs
                ?.getString("returnToHomeOnBack")
                ?.toBooleanStrictOrNull() == true
            val returnFocusSeason by savedState.getStateFlow(
                "returnFocusSeason", detailArgs?.getString("returnFocusSeason")?.toIntOrNull()
            ).collectAsState()
            val returnFocusEpisode by savedState.getStateFlow(
                "returnFocusEpisode", detailArgs?.getString("returnFocusEpisode")?.toIntOrNull()
            ).collectAsState()
            val heroRestoreToken by savedState.getStateFlow(
                "heroRestoreToken", 0
            ).collectAsState()
            // An episode opened from the library: the page opens on that very episode (not on the
            // next one to watch); only the first time, not when coming back from playing.
            val returnFocusExact by savedState.getStateFlow(
                "exactEpisode", detailArgs?.getString("exactEpisode")?.toBooleanStrictOrNull() == true
            ).collectAsState()
            val heroBackdropUrl = detailArgs?.getString("heroBackdropUrl")?.takeIf { it.isNotBlank() }
            val playOnLoad = detailArgs?.getString("playOnLoad")?.toBooleanStrictOrNull() == true
            val manualSelection = detailArgs?.getString("manualSelection")?.toBooleanStrictOrNull() == true
            val liveAirings = detailArgs?.getString("liveAirings")?.toBooleanStrictOrNull() == true
            // A sports talk show's page: its showings in the guide play their channel (on now) or
            // open it (later).
            val showAiringsActions = androidx.compose.runtime.remember(liveAirings) {
                if (!liveAirings) {
                    null
                } else {
                    com.nuvio.tv.ui.screens.detail.ShowAiringsActions(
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
                        onOpenChannel = { channel ->
                            navController.navigate(Screen.ChannelProfile.createRoute(channel.id))
                        }
                    )
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.nuvio.tv.ui.screens.detail.LocalShowAiringsActions provides showAiringsActions
            ) {
                MetaDetailsScreen(
                    returnFocusSeason = returnFocusSeason,
                    returnFocusEpisode = returnFocusEpisode,
                    heroRestoreToken = heroRestoreToken,
                    returnFocusExact = returnFocusExact,
                    heroBackdropUrl = heroBackdropUrl,
                    playOnLoad = playOnLoad,
                    playOnLoadManually = manualSelection,
                    onReturnFocusConsumed = {
                        savedState["returnFocusSeason"] = null
                        savedState["returnFocusEpisode"] = null
                        savedState["exactEpisode"] = false
                    },
                    onBackPress = {
                        if (returnToHomeOnBack) {
                            val popped = navController.popBackStack(Screen.Home.route, inclusive = false)
                            if (!popped) {
                                navController.navigate(Screen.Home.route) {
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                    onNavigateToCastDetail = { personId, personName, preferCrew ->
                        navController.navigate(Screen.CastDetail.createRoute(personId, personName, preferCrew))
                    },
                    onNavigateToTmdbEntityBrowse = { entityKind, entityId, entityName, sourceType ->
                        navController.navigate(
                            Screen.TmdbEntityBrowse.createRoute(
                                entityKind = entityKind,
                                entityId = entityId,
                                entityName = entityName,
                                sourceType = sourceType
                            )
                        )
                    },
                    onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                        navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl))
                    },
                    onPlayClick = { videoId, contentType, contentId, title, poster, backdrop, logo, season, episode, episodeName, genres, year, runtime, contentLanguage ->
                        navController.navigate(
                            Screen.Stream.createRoute(
                                videoId = videoId,
                                contentType = contentType,
                                title = title,
                                poster = poster,
                                backdrop = backdrop,
                                logo = logo,
                                season = season,
                                episode = episode,
                                episodeName = episodeName,
                                genres = genres,
                                year = year,
                                contentId = contentId,
                                contentName = title,
                                runtime = runtime,
                                returnToDetailOnBack = contentType.equals("series", ignoreCase = true),
                                contentLanguage = contentLanguage
                            )
                        )
                    },
                    onPlayManuallyClick = { videoId, contentType, contentId, title, poster, backdrop, logo, season, episode, episodeName, genres, year, runtime, contentLanguage ->
                        navController.navigate(
                            Screen.Stream.createRoute(
                                videoId = videoId,
                                contentType = contentType,
                                title = title,
                                poster = poster,
                                backdrop = backdrop,
                                logo = logo,
                                season = season,
                                episode = episode,
                                episodeName = episodeName,
                                genres = genres,
                                year = year,
                                contentId = contentId,
                                contentName = title,
                                runtime = runtime,
                                manualSelection = true,
                                returnToDetailOnBack = contentType.equals("series", ignoreCase = true),
                                contentLanguage = contentLanguage
                            )
                        )
                    },
                    onPlayStartFromBeginningClick = { videoId, contentType, contentId, title, poster, backdrop, logo, season, episode, episodeName, genres, year, runtime, contentLanguage ->
                        navController.navigate(
                            Screen.Stream.createRoute(
                                videoId = videoId,
                                contentType = contentType,
                                title = title,
                                poster = poster,
                                backdrop = backdrop,
                                logo = logo,
                                season = season,
                                episode = episode,
                                episodeName = episodeName,
                                genres = genres,
                                year = year,
                                contentId = contentId,
                                contentName = title,
                                runtime = runtime,
                                startFromBeginning = true,
                                returnToDetailOnBack = contentType.equals("series", ignoreCase = true),
                                contentLanguage = contentLanguage
                            )
                        )
                    },
                    // RCTV: a movie's Extended or Director's Cut, from its Extras, through Auto Stream.
                    onPlayEditionClick = { videoId, contentType, contentId, title, poster, backdrop, logo, genres, year, contentLanguage, edition ->
                        navController.navigate(
                            Screen.Stream.createRoute(
                                videoId = videoId,
                                contentType = contentType,
                                title = title,
                                poster = poster,
                                backdrop = backdrop,
                                logo = logo,
                                genres = genres,
                                year = year,
                                contentId = contentId,
                                contentName = title,
                                contentLanguage = contentLanguage,
                                edition = edition
                            )
                        )
                    }
                )
            }
        }

        composable(
            route = Screen.Stream.route,
            arguments = listOf(
                navArgument("videoId") { type = NavType.StringType },
                navArgument("contentType") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType },
                navArgument("poster") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("backdrop") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("logo") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("season") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("episode") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("episodeName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("genres") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("year") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("runtime") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("manualSelection") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("returnToDetailOnBack") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("returnToHomeOnBack") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("startFromBeginning") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("contentLanguage") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("profileId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("edition") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val streamArgs = backStackEntry.arguments
            val streamSavedState = backStackEntry.savedStateHandle
            val restoreSourceSelection by streamSavedState.getStateFlow(
                SOURCE_SELECTION_RESTORE_STATE_KEY, false
            ).collectAsState()
            val returnToDetailOnBack = streamArgs
                ?.getString("returnToDetailOnBack")
                ?.toBooleanStrictOrNull() == true
            val returnToHomeOnBack = streamArgs
                ?.getString("returnToHomeOnBack")
                ?.toBooleanStrictOrNull() == true
            val startFromBeginning = streamArgs
                ?.getString("startFromBeginning")
                ?.toBooleanStrictOrNull() == true
            StreamScreen(
                startFromBeginning = startFromBeginning,
                restoreSourceSelection = restoreSourceSelection,
                onSourceSelectionRestoreHandled = {
                    streamSavedState[SOURCE_SELECTION_RESTORE_STATE_KEY] = false
                },
                onBackPress = {
                    val streamContentType = streamArgs?.getString("contentType").orEmpty()
                    val streamContentId = streamArgs?.getString("contentId").orEmpty()
                    val season = streamArgs?.getString("season")?.toIntOrNull()
                    val episode = streamArgs?.getString("episode")?.toIntOrNull()
                    if (streamContentType.equals("series", ignoreCase = true) && streamContentId.isNotBlank()) {
                        val detailEntry = runCatching { navController.getBackStackEntry(Screen.Detail.route) }.getOrNull()
                        if (detailEntry != null) {
                            detailEntry.savedStateHandle["returnFocusSeason"] = season
                            detailEntry.savedStateHandle["returnFocusEpisode"] = episode
                            navController.popBackStack(Screen.Detail.route, inclusive = false)
                        } else {
                            navController.navigate(
                                Screen.Detail.createRoute(
                                    itemId = streamContentId,
                                    itemType = streamContentType,
                                    addonBaseUrl = null,
                                    returnFocusSeason = season,
                                    returnFocusEpisode = episode,
                                    returnToHomeOnBack = returnToHomeOnBack,
                                    heroBackdropUrl = streamArgs?.getString("backdrop")
                                )
                            ) {
                                popUpTo(Screen.Stream.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    } else {
                        navController.popBackStack()
                    }
                },
                onStreamSelected = { playbackInfo ->
                    val streamUrl = playbackInfo.url
                        ?: if (playbackInfo.isTorrent) "torrent://${playbackInfo.infoHash}" else null
                    streamUrl?.let { url ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                streamUrl = url,
                                title = playbackInfo.title,
                                streamName = playbackInfo.streamName,
                                year = playbackInfo.year,
                                headers = playbackInfo.headers,
                                contentId = playbackInfo.contentId,
                                contentType = playbackInfo.contentType,
                                contentName = playbackInfo.contentName,
                                poster = playbackInfo.poster,
                                backdrop = playbackInfo.backdrop,
                                logo = playbackInfo.logo,
                                videoId = playbackInfo.videoId,
                                season = playbackInfo.season,
                                episode = playbackInfo.episode,
                                episodeTitle = playbackInfo.episodeTitle,
                                bingeGroup = playbackInfo.bingeGroup,
                                autoPlayNav = false,
                                returnToDetailOnBack = returnToDetailOnBack,
                                returnToHomeOnBack = returnToHomeOnBack,
                                filename = playbackInfo.filename,
                                videoHash = playbackInfo.videoHash,
                                videoSize = playbackInfo.videoSize,
                                startFromBeginning = startFromBeginning,
                                addonName = playbackInfo.addonName,
                                addonLogo = playbackInfo.addonLogo,
                                streamDescription = playbackInfo.streamDescription,
                                infoHash = playbackInfo.infoHash,
                                fileIdx = playbackInfo.fileIdx,
                                sources = playbackInfo.sources,
                                contentLanguage = playbackInfo.contentLanguage,
                                profileId = playbackInfo.profileId
                            )
                        )
                    }
                },
                onAutoPlayResolved = { playbackInfo ->
                    val autoPlayUrl = playbackInfo.url
                        ?: if (playbackInfo.isTorrent) "torrent://${playbackInfo.infoHash}" else null
                    autoPlayUrl?.let { url ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                streamUrl = url,
                                title = playbackInfo.title,
                                streamName = playbackInfo.streamName,
                                year = playbackInfo.year,
                                headers = playbackInfo.headers,
                                contentId = playbackInfo.contentId,
                                contentType = playbackInfo.contentType,
                                contentName = playbackInfo.contentName,
                                poster = playbackInfo.poster,
                                backdrop = playbackInfo.backdrop,
                                logo = playbackInfo.logo,
                                videoId = playbackInfo.videoId,
                                season = playbackInfo.season,
                                episode = playbackInfo.episode,
                                episodeTitle = playbackInfo.episodeTitle,
                                bingeGroup = playbackInfo.bingeGroup,
                                autoPlayNav = true,
                                returnToDetailOnBack = returnToDetailOnBack,
                                returnToHomeOnBack = returnToHomeOnBack,
                                filename = playbackInfo.filename,
                                videoHash = playbackInfo.videoHash,
                                videoSize = playbackInfo.videoSize,
                                startFromBeginning = startFromBeginning,
                                addonName = playbackInfo.addonName,
                                addonLogo = playbackInfo.addonLogo,
                                streamDescription = playbackInfo.streamDescription,
                                infoHash = playbackInfo.infoHash,
                                fileIdx = playbackInfo.fileIdx,
                                sources = playbackInfo.sources,
                                contentLanguage = playbackInfo.contentLanguage,
                                profileId = playbackInfo.profileId
                            )
                        ) {
                            popUpTo(Screen.Stream.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument("streamUrl") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType },
                navArgument("streamName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("year") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("headers") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentType") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("poster") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("backdrop") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("logo") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("videoId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("season") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("episode") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("episodeTitle") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("bingeGroup") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("autoPlayNav") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("returnToDetailOnBack") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("returnToHomeOnBack") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("filename") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("videoHash") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("videoSize") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("startFromBeginning") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "false"
                },
                navArgument("addonName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("addonLogo") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("streamDescription") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("contentLanguage") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("cloudSessionToken") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("launchStartedAtMs") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("profileId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            fun popBackToStream(): Boolean {
                val autoPlayNavigation = backStackEntry.arguments
                    ?.getString("autoPlayNav")
                    ?.toBooleanStrictOrNull() == true
                val restoreEntry = navController.previousBackStackEntry?.takeIf { previousEntry ->
                    shouldArmSourceSelectionRestore(
                        autoPlayNavigation = autoPlayNavigation,
                        previousRoute = previousEntry.destination.route
                    )
                }
                val returnedToStream = navController.popBackStack(Screen.Stream.route, inclusive = false)
                if (returnedToStream && restoreEntry != null) {
                    restoreEntry.savedStateHandle[SOURCE_SELECTION_RESTORE_STATE_KEY] = true
                }
                return returnedToStream
            }

            fun navigateFromPostPlay(
                recommendation: PostPlayRecommendation,
                playOnLoad: Boolean,
                manualSelection: Boolean = false
            ) {
                val returnToHomeOnBack = backStackEntry.arguments
                    ?.getString("returnToHomeOnBack")
                    ?.toBooleanStrictOrNull() == true
                val playbackRootRoute = postPlayRecommendationPopUpRoute(
                    navController.previousBackStackEntry?.destination?.route
                )
                navController.navigate(
                    Screen.Detail.createRoute(
                        itemId = recommendation.id,
                        itemType = recommendation.contentType,
                        addonBaseUrl = recommendation.sourceAddonBaseUrl,
                        returnToHomeOnBack = returnToHomeOnBack,
                        heroBackdropUrl = recommendation.backdrop,
                        playOnLoad = playOnLoad,
                        manualSelection = manualSelection
                    )
                ) {
                    popUpTo(playbackRootRoute) { inclusive = true }
                }
            }

            // RCTV Control: the account's limits (live TV on 2 TVs at once; movies and series as the
            // owner set). No room: the player closes with the message.
            val guardContext = androidx.compose.ui.platform.LocalContext.current
            val guardArgs = backStackEntry.arguments
            com.nuvio.tv.ui.components.RctvPlaybackGuard(
                // A Catch Up recording comes from the IPTV too, and so does a movie or an episode
                // from the IPTV's own catalog (the last option): it takes one of its connections.
                kind = guardArgs?.getString("contentType").let { type ->
                    if (type.equals("live", ignoreCase = true) || type.equals(CATCH_UP_CONTENT_TYPE, ignoreCase = true) ||
                        com.nuvio.tv.ui.screens.player.SeekPreviewSources.isIptvAddress(guardArgs?.getString("streamUrl"))
                    ) "iptv" else "vod"
                },
                title = guardArgs?.getString("contentName")?.takeIf { it.isNotBlank() }
                    ?: guardArgs?.getString("title").orEmpty(),
                onStop = { messageRes ->
                    com.nuvio.tv.core.diagnostics.RctvToast.makeText(guardContext, messageRes, android.widget.Toast.LENGTH_LONG).show()
                    navController.popBackStack()
                }
            )

            PlayerScreen(
                // RCTV (owner, as YouTube TV): the player lives in the playback session, so Back can
                // leave it playing while the app is browsed (the Now Playing banner brings it back).
                viewModel = com.nuvio.tv.ui.screens.player.sessionPlayerViewModel(backStackEntry),
                onBackPress = { currentVideoId, currentSeason, currentEpisode, autoPlayEnabled, playbackCompleted ->
                    val args = backStackEntry.arguments
                    val initialSeason = args?.getString("season")?.toIntOrNull()
                    val initialEpisode = args?.getString("episode")?.toIntOrNull()
                    val episodeChangedInPlace = (currentSeason != null || currentEpisode != null) &&
                        (currentSeason != initialSeason || currentEpisode != initialEpisode)
                    val returnToDetailOnBack = args?.getString("returnToDetailOnBack")
                        ?.toBooleanStrictOrNull() == true
                    val returnToHomeOnBack = args?.getString("returnToHomeOnBack")
                        ?.toBooleanStrictOrNull() == true
                    val contentType = args?.getString("contentType").orEmpty()
                    val contentId = args?.getString("contentId").orEmpty()
                    val focusSeason = currentSeason ?: initialSeason
                    val focusEpisode = currentEpisode ?: initialEpisode
                    fun returnToDetail() {
                        val detailEntry = navController.currentBackStack.value
                            .lastOrNull {
                                val itemId = it.arguments?.getString("itemId").orEmpty()
                                val itemType = it.arguments?.getString("itemType").orEmpty()
                                it.destination.route?.startsWith("detail/") == true &&
                                    itemId == contentId &&
                                    (itemType.isBlank() || contentType.isBlank() || itemType.equals(contentType, ignoreCase = true))
                            }
                        if (detailEntry != null) {
                            detailEntry.savedStateHandle["returnFocusSeason"] = focusSeason
                            detailEntry.savedStateHandle["returnFocusEpisode"] = focusEpisode
                            navController.popBackStack(Screen.Detail.route, inclusive = false)
                        } else {
                            navController.navigate(
                                Screen.Detail.createRoute(
                                    itemId = contentId,
                                    itemType = contentType,
                                    addonBaseUrl = null,
                                    returnFocusSeason = focusSeason,
                                    returnFocusEpisode = focusEpisode,
                                    returnToHomeOnBack = returnToHomeOnBack,
                                    heroBackdropUrl = args?.getString("backdrop")
                                )
                            ) {
                                popUpTo(Screen.Player.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }

                    when {
                        episodeChangedInPlace && autoPlayEnabled -> {
                            // autoplay moved to next episode — skip Stream, go to detail
                            if (returnToDetailOnBack && contentType.equals("series", ignoreCase = true) && contentId.isNotBlank()) {
                                returnToDetail()
                            } else {
                                navController.popBackStack()
                            }
                        }
                        episodeChangedInPlace && !autoPlayEnabled -> {
                            // manual stream switch to next episode — go to Stream of current episode
                            val videoId = currentVideoId ?: args?.getString("videoId").orEmpty()
                            if (videoId.isNotBlank() && contentType.isNotBlank()) {
                                navController.navigate(
                                    Screen.Stream.createRoute(
                                        videoId = videoId,
                                        contentType = contentType,
                                        title = args?.getString("title").orEmpty(),
                                        poster = args?.getString("poster"),
                                        backdrop = args?.getString("backdrop"),
                                        logo = args?.getString("logo"),
                                        season = focusSeason,
                                        episode = focusEpisode,
                                        year = args?.getString("year"),
                                        contentId = contentId.takeIf { it.isNotBlank() },
                                        contentName = args?.getString("contentName"),
                                        manualSelection = true,
                                        returnToDetailOnBack = returnToDetailOnBack,
                                        returnToHomeOnBack = returnToHomeOnBack,
                                        profileId = args?.getString("profileId")?.toIntOrNull()
                                    )
                                ) {
                                    popUpTo(Screen.Stream.route) { inclusive = true }
                                    launchSingleTop = true
                                }
                            } else {
                                navController.popBackStack()
                            }
                        }
                        else -> {
                            // normal back — skip Stream screen if episode/movie was completed
                            val skipStreamScreen = playbackCompleted && contentId.isNotBlank()
                            if (skipStreamScreen) {
                                returnToDetail()
                            } else {
                                val returnedToStream = popBackToStream()
                                if (!returnedToStream) {
                                    if (returnToDetailOnBack && contentType.equals("series", ignoreCase = true) && contentId.isNotBlank()) {
                                        returnToDetail()
                                    } else {
                                        navController.popBackStack()
                                    }
                                }
                            }
                        }
                    }
                },
                onPlaybackEnded = { nextVideoId, nextSeason, nextEpisode, exitReason ->
                    val args = backStackEntry.arguments
                    val contentType = args?.getString("contentType").orEmpty()
                    val contentId = args?.getString("contentId").orEmpty()
                    val returnToDetailOnBack = args?.getString("returnToDetailOnBack")
                        ?.toBooleanStrictOrNull() == true
                    val returnToHomeOnBack = args?.getString("returnToHomeOnBack")
                        ?.toBooleanStrictOrNull() == true
                    if (nextVideoId != null && nextSeason != null && nextEpisode != null) {
                        val route = Screen.Stream.createRoute(
                            videoId = nextVideoId,
                            contentType = contentType,
                            title = args?.getString("title").orEmpty(),
                            poster = args?.getString("poster"),
                            backdrop = args?.getString("backdrop"),
                            logo = args?.getString("logo"),
                            season = nextSeason,
                            episode = nextEpisode,
                            episodeName = null,
                            genres = null,
                            year = args?.getString("year"),
                            contentId = contentId.takeIf { it.isNotBlank() },
                            contentName = args?.getString("contentName"),
                            runtime = null,
                            returnToDetailOnBack = returnToDetailOnBack,
                            returnToHomeOnBack = returnToHomeOnBack,
                            profileId = args?.getString("profileId")?.toIntOrNull()
                        )
                        navController.navigate(route) {
                            popUpTo(Screen.Player.route) { inclusive = true }
                        }
                    } else {
                        if (exitReason == PlayerExitReason.StillWatchingPrompt) {
                            val detailEntry = navController.currentBackStack.value
                                .lastOrNull { it.destination.route?.startsWith("detail/") == true }
                            if (detailEntry != null) {
                                detailEntry.savedStateHandle["returnFocusSeason"] = null
                                detailEntry.savedStateHandle["returnFocusEpisode"] = null
                                val token = (detailEntry.savedStateHandle.get<Int>("heroRestoreToken") ?: 0) + 1
                                detailEntry.savedStateHandle["heroRestoreToken"] = token
                                navController.popBackStack(Screen.Detail.route, inclusive = false)
                            } else {
                                val contentId = args?.getString("contentId").orEmpty()
                                val contentType = args?.getString("contentType").orEmpty()
                                val returnToHomeOnBack = args?.getString("returnToHomeOnBack")
                                    ?.toBooleanStrictOrNull() == true
                                if (contentId.isNotBlank()) {
                                    navController.navigate(
                                        Screen.Detail.createRoute(
                                            itemId = contentId,
                                            itemType = contentType,
                                            addonBaseUrl = null,
                                            returnToHomeOnBack = returnToHomeOnBack,
                                            heroBackdropUrl = args?.getString("backdrop")
                                        )
                                    ) {
                                        popUpTo(Screen.Player.route) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                } else {
                                    val poppedToStream = navController.popBackStack(Screen.Stream.route, inclusive = true)
                                    if (!poppedToStream) {
                                        navController.popBackStack()
                                    }
                                }
                            }
                        } else {
                            val contentId = args?.getString("contentId").orEmpty()
                            val contentType = args?.getString("contentType").orEmpty()
                            val returnToHomeOnBack = args?.getString("returnToHomeOnBack")
                                ?.toBooleanStrictOrNull() == true
                            val focusSeason = args?.getString("season")?.toIntOrNull()
                            val focusEpisode = args?.getString("episode")?.toIntOrNull()
                            if (contentId.isNotBlank()) {
                                val detailEntry = navController.currentBackStack.value
                                    .lastOrNull {
                                        val itemId = it.arguments?.getString("itemId").orEmpty()
                                        val itemType = it.arguments?.getString("itemType").orEmpty()
                                        it.destination.route?.startsWith("detail/") == true &&
                                            itemId == contentId &&
                                            (itemType.isBlank() || contentType.isBlank() || itemType.equals(contentType, ignoreCase = true))
                                    }
                                if (detailEntry != null) {
                                    detailEntry.savedStateHandle["returnFocusSeason"] = focusSeason
                                    detailEntry.savedStateHandle["returnFocusEpisode"] = focusEpisode
                                    navController.popBackStack(Screen.Detail.route, inclusive = false)
                                } else {
                                    navController.navigate(
                                        Screen.Detail.createRoute(
                                            itemId = contentId,
                                            itemType = contentType,
                                            addonBaseUrl = null,
                                            returnFocusSeason = focusSeason,
                                            returnFocusEpisode = focusEpisode,
                                            returnToHomeOnBack = returnToHomeOnBack,
                                            heroBackdropUrl = args?.getString("backdrop")
                                        )
                                    ) {
                                        popUpTo(Screen.Player.route) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                val poppedToStream = navController.popBackStack(Screen.Stream.route, inclusive = true)
                                if (!poppedToStream) {
                                    navController.popBackStack()
                                }
                            }
                        }
                    }
                },
                onPlayRecommendation = { recommendation, manualSelection ->
                    navigateFromPostPlay(
                        recommendation = recommendation,
                        playOnLoad = true,
                        manualSelection = manualSelection
                    )
                },
                onOpenRecommendationDetails = { recommendation ->
                    navigateFromPostPlay(
                        recommendation = recommendation,
                        playOnLoad = false
                    )
                },
                // Live TV: another channel from the Networks row replaces this one (Back still
                // returns to the Guide).
                onPlayLiveChannel = { channel ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            streamUrl = channel.streamUrl,
                            title = channel.name,
                            contentType = "live",
                            contentName = channel.name,
                            logo = channel.logoUrl
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                // RCTV Live TV: "Watch From Beginning" plays what's on from its sources instead
                // (Back returns to the Guide).
                onWatchLiveVod = { target ->
                    navController.navigate(liveVodRoute(target, fromBeginning = true)) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                // RCTV: a movie chosen in the live player's More to Watch plays as any movie (where it
                // was left, if it was started before; Back returns to the Guide).
                onPlayMoreToWatch = { target ->
                    navController.navigate(liveVodRoute(target, fromBeginning = false)) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                // RCTV (owner): a recorded program from the live player's Catch Up plays from the IPTV
                // provider's recording, as a show (pause, back and forward; Back returns to the Guide).
                onPlayCatchUp = { url, programTitle, channel ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            streamUrl = url,
                            title = programTitle,
                            contentType = CATCH_UP_CONTENT_TYPE,
                            contentName = channel.name,
                            logo = channel.logoUrl
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                // Live TV: "More info" (or an episode from Episodes) opens what's on as any title,
                // on that episode (Back returns to the Guide).
                onOpenLiveTitle = { itemId, itemType, season, episode ->
                    navController.navigate(
                        Screen.Detail.createRoute(
                            itemId = itemId,
                            itemType = itemType,
                            returnFocusSeason = season,
                            returnFocusEpisode = episode,
                            // RCTV: on that very episode (not the next one to watch).
                            exactEpisode = season != null && episode != null
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                },
                onPlaybackErrorBack = {
                    val returnedToStream = popBackToStream()
                    if (!returnedToStream) {
                        val args = backStackEntry.arguments
                        val videoId = args?.getString("videoId").orEmpty()
                        val contentType = args?.getString("contentType").orEmpty()
                        val title = args?.getString("title").orEmpty()

                        if (videoId.isBlank() || contentType.isBlank() || title.isBlank()) {
                            navController.popBackStack()
                        } else {
                            val route = Screen.Stream.createRoute(
                                videoId = videoId,
                                contentType = contentType,
                                title = title,
                                poster = args?.getString("poster"),
                                backdrop = args?.getString("backdrop"),
                                logo = args?.getString("logo"),
                                season = args?.getString("season")?.toIntOrNull(),
                                episode = args?.getString("episode")?.toIntOrNull(),
                                episodeName = args?.getString("episodeTitle"),
                                genres = null,
                                year = args?.getString("year"),
                                contentId = args?.getString("contentId"),
                                contentName = args?.getString("contentName"),
                                runtime = null,
                                manualSelection = true,
                                returnToDetailOnBack = args?.getString("returnToDetailOnBack")
                                    ?.toBooleanStrictOrNull() == true,
                                returnToHomeOnBack = args?.getString("returnToHomeOnBack")
                                    ?.toBooleanStrictOrNull() == true,
                                profileId = args?.getString("profileId")?.toIntOrNull()
                            )

                            navController.navigate(route) {
                                popUpTo(Screen.Player.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                }
            )
        }

        composable(Screen.Search.route) { backStackEntry ->
            val searchViewModel: com.nuvio.tv.ui.screens.search.SearchViewModel =
                androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
            SearchScreen(
                viewModel = searchViewModel,
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    val heroBackdrop = HeroBackdropState.consumeAndClear()
                    navController.navigate(
                        Screen.Detail.createRoute(
                            itemId = itemId,
                            itemType = itemType,
                            addonBaseUrl = addonBaseUrl,
                            heroBackdropUrl = heroBackdrop
                        )
                    )
                },
                onNavigateToSeeAll = { catalogId, addonId, type ->
                    navController.navigate(
                        Screen.CatalogSeeAll.createRoute(catalogId, addonId, type, fromSearch = true)
                    )
                },
                onOpenDiscover = { navController.navigate(Screen.Discover.route) },
                // RCTV: Search finds channels, the guide's programs and sports too.
                onOpenChannel = { channel ->
                    navController.navigate(Screen.ChannelProfile.createRoute(channel.id))
                },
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
                onOpenTeam = { team -> teamDetailRoute(team)?.let { navController.navigate(it) } },
                onOpenLeague = { league ->
                    navController.navigate(
                        Screen.SportsLeagueDetail.createRoute(
                            leagueId = league.id,
                            leagueName = league.name,
                            sportName = league.sportName,
                            badgeUrl = league.badgeUrl
                        )
                    )
                },
                onOpenGame = rememberGameOpener(navController)
            )
        }

        // Discover on one genre (Home's genre cards): the same page, with Type and Genre already picked.
        composable(
            route = Screen.DiscoverGenre.route,
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
                navArgument("genreId") { type = NavType.IntType }
            )
        ) {
            DiscoverScreen(
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = addonBaseUrl)
                    )
                }
            )
        }

        composable(Screen.Discover.route) {
            DiscoverScreen(
                showBuiltInHeader = !hideBuiltInHeaders,
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    val heroBackdrop = HeroBackdropState.consumeAndClear()
                    navController.navigate(
                        Screen.Detail.createRoute(
                            itemId = itemId,
                            itemType = itemType,
                            addonBaseUrl = addonBaseUrl,
                            heroBackdropUrl = heroBackdrop
                        )
                    )
                }
            )
        }

        // RCTV (owner): "What to Watch?": Play Now opens the pick's page, playing.
        composable(Screen.WhatToWatch.route) {
            com.nuvio.tv.ui.screens.whattowatch.WhatToWatchScreen(
                onPlay = { itemId, itemType ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = "", playOnLoad = true)
                    )
                },
                onOpenDetails = { itemId, itemType ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = "")
                    )
                }
            )
        }

        composable(Screen.Library.route) {
            val openGame = rememberGameOpener(navController)
            LibraryScreen(
                onPlayLiveGame = openGame,
                showBuiltInHeader = !hideBuiltInHeaders,
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl))
                },
                // Sports teams, leagues, games and custom channels open their own pages.
                onOpenRoute = { route -> navController.navigate(route) },
                onCloudPlaybackResolved = { info ->
                    val filename = info.filename ?: info.file.name
                    // RCTV: the movie's or show's name, not the file's or the service's.
                    val cleanName = com.nuvio.tv.ui.util.SourcePrivacy.cleanReleaseName(filename)
                    navController.navigate(
                        Screen.Player.createRoute(
                            streamUrl = info.url,
                            title = cleanName,
                            streamName = filename,
                            contentType = "cloud",
                            contentName = com.nuvio.tv.ui.util.SourcePrivacy.cleanReleaseName(info.item.name),
                            videoId = "${info.item.stableKey}:${info.file.stableKey}",
                            season = 1,
                            episode = info.sequenceIndex + 1,
                            episodeTitle = cleanName,
                            filename = filename,
                            videoSize = info.videoSizeBytes,
                            addonName = null,
                            streamDescription = null,
                            cloudSessionToken = info.sessionToken
                        )
                    )
                }
            )
        }

        composable(Screen.LiveTv.route) {
            LiveTvScreen(
                showBuiltInHeader = !hideBuiltInHeaders,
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
                onManageSources = { navController.navigate(Screen.IptvSources.route) },
                onOpenChannelProfile = { channel ->
                    navController.navigate(Screen.ChannelProfile.createRoute(channel.id))
                },
                // A later show's "View movie" / "Browse episodes": its page, like any title (RCTV:
                // on the episode airing, when it could be told).
                onOpenTitle = { itemId, itemType, season, episode ->
                    navController.navigate(
                        Screen.Detail.createRoute(
                            itemId = itemId,
                            itemType = itemType,
                            returnFocusSeason = season,
                            returnFocusEpisode = episode,
                            exactEpisode = season != null && episode != null
                        )
                    )
                },
                // RCTV: "Watch From Beginning" / "Watch VOD": from its sources (Back returns to the Guide).
                onWatchVod = { target, fromBeginning ->
                    navController.navigate(liveVodRoute(target, fromBeginning))
                },
                // RCTV Cloud DVR: "Start from beginning": the program's recording (Back returns to the Guide).
                onOpenRoute = { route -> navController.navigate(route) }
            )
        }

        // RCTV Control: a website collection (from a Home banner).
        composable(
            route = Screen.RctvCollection.route,
            arguments = listOf(navArgument("collectionId") { type = NavType.StringType })
        ) {
            com.nuvio.tv.ui.screens.rctvcollection.RctvCollectionScreen(
                onItemClick = { item ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = item.id, itemType = item.apiType, addonBaseUrl = "")
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        // RCTV Control: a banner's Live TV channel: found in the guide by its name and played.
        composable(
            route = Screen.RctvLiveChannel.route,
            arguments = listOf(navArgument("name") { type = NavType.StringType })
        ) { backStackEntry ->
            val wanted = backStackEntry.arguments?.getString("name")
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                .orEmpty()
            val liveTvEntry = androidx.compose.runtime.remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(Screen.LiveTv.route) }.getOrNull()
            }
            val liveTvViewModel: LiveTvViewModel = if (liveTvEntry != null) {
                androidx.hilt.navigation.compose.hiltViewModel(liveTvEntry)
            } else {
                androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
            }
            com.nuvio.tv.ui.screens.rctvcollection.RctvLiveChannelLink(
                wanted = wanted,
                liveTvViewModel = liveTvViewModel,
                onPlay = { channel ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            streamUrl = channel.streamUrl,
                            title = channel.name,
                            contentType = "live",
                            contentName = channel.name,
                            logo = channel.logoUrl
                        )
                    ) {
                        popUpTo(Screen.RctvLiveChannel.route) { inclusive = true }
                    }
                },
                onNotFound = {
                    com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.rctv_banner_channel_not_found, Toast.LENGTH_LONG).show()
                    navController.navigate(Screen.LiveTv.route) {
                        popUpTo(Screen.RctvLiveChannel.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.ChannelProfile.route,
            arguments = listOf(navArgument("channelId") { type = NavType.StringType })
        ) { backStackEntry ->
            val channelId = backStackEntry.arguments?.getString("channelId").orEmpty()
            // The page shows the Guide's own channels and programs: share its view model.
            val liveTvEntry = androidx.compose.runtime.remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(Screen.LiveTv.route) }.getOrNull()
            }
            val liveTvViewModel: LiveTvViewModel = if (liveTvEntry != null) {
                androidx.hilt.navigation.compose.hiltViewModel(liveTvEntry)
            } else {
                androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
            }
            ChannelProfileScreen(
                channelId = channelId,
                liveTvViewModel = liveTvViewModel,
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
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = addonBaseUrl)
                    )
                },
                onPlayTitle = { item ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = item.id, itemType = item.apiType, addonBaseUrl = "", playOnLoad = true)
                    )
                },
                onContinueWatchingClick = onContinueWatchingClick@{ item ->
                    if (!playbackAvailability.canStream(item)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@onContinueWatchingClick
                    }
                    navController.navigate(disneyContinueWatchingRoute(item))
                },
                // RCTV (owner: "Resume from last watch"): or from its beginning.
                onContinueWatchingFromBeginning = { item ->
                    navController.navigate(disneyContinueWatchingRoute(item, startFromBeginning = true))
                },
                // RCTV: a live program's page, on the episode airing when it could be told.
                onOpenLiveTitle = { itemId, itemType, season, episode ->
                    navController.navigate(
                        Screen.Detail.createRoute(
                            itemId = itemId,
                            itemType = itemType,
                            returnFocusSeason = season,
                            returnFocusEpisode = episode,
                            exactEpisode = season != null && episode != null
                        )
                    )
                },
                // RCTV Cloud DVR: "Start from beginning": the program's recording.
                onOpenRoute = { route -> navController.navigate(route) }
            )
        }

        composable(Screen.IptvSources.route) {
            IptvSourcesScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.DisneyPlus.route) {
            DisneyPlusScreen(
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = addonBaseUrl)
                    )
                },
                onOpenHub = { hub -> navController.navigate(Screen.DisneyPlusBrand.createRoute(hub.key)) },
                onContinueWatchingClick = onContinueWatchingClick@{ item ->
                    if (!playbackAvailability.canStream(item)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@onContinueWatchingClick
                    }
                    navController.navigate(disneyContinueWatchingRoute(item))
                },
                // RCTV (owner: "Resume from last watch"): or from its beginning.
                onContinueWatchingFromBeginning = { item ->
                    navController.navigate(disneyContinueWatchingRoute(item, startFromBeginning = true))
                }
            )
        }

        composable(
            route = Screen.DisneyPlusBrand.route,
            arguments = listOf(
                navArgument("hub") { type = NavType.StringType },
                navArgument("seeAll") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            DisneyPlusScreen(
                onBack = { navController.popBackStack() },
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = addonBaseUrl)
                    )
                },
                onOpenHub = { hub -> navController.navigate(Screen.DisneyPlusBrand.createRoute(hub.key)) },
                onContinueWatchingClick = onContinueWatchingClick@{ item ->
                    if (!playbackAvailability.canStream(item)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@onContinueWatchingClick
                    }
                    navController.navigate(disneyContinueWatchingRoute(item))
                },
                // RCTV (owner: "Resume from last watch"): or from its beginning.
                onContinueWatchingFromBeginning = { item ->
                    navController.navigate(disneyContinueWatchingRoute(item, startFromBeginning = true))
                }
            )
        }

        composable(
            route = Screen.StudioGroup.route,
            arguments = listOf(navArgument("group") { type = NavType.StringType })
        ) {
            StudioGroupScreen(
                onOpenStudio = { studio, target ->
                    navController.navigate(
                        Screen.TmdbEntityBrowse.createRoute(
                            entityKind = target.entityKind,
                            entityId = target.entityId,
                            entityName = studio.name,
                            sourceType = "movie",
                            // Shown as a hub: the studio's logo above a big hero banner.
                            hub = studio.key
                        )
                    )
                }
            )
        }

        // RCTV (owner): Home's News page.
        composable(Screen.News.route) {
            com.nuvio.tv.ui.screens.news.NewsScreen(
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
                // A show's page, with its showings in the guide.
                onOpenTitle = { itemId, itemType ->
                    navController.navigate(Screen.Detail.createRoute(itemId = itemId, itemType = itemType, liveAirings = true))
                },
                onOpenChannelProfile = { channel -> navController.navigate(Screen.ChannelProfile.createRoute(channel.id)) }
            )
        }

        composable(Screen.Sports.route) {
            // A live game plays on its channel; any other game opens its page.
            val openGame = rememberGameOpener(navController)
            SportsScreen(
                onPlayEvent = openGame,
                onPlayStream = { stream ->
                    val url = stream.getStreamUrl()
                    if (!url.isNullOrBlank()) {
                        navController.navigate(
                            Screen.Player.createRoute(
                                streamUrl = url,
                                title = stream.getDisplayName(),
                                streamName = stream.getDisplayName(),
                                contentType = "live"
                            )
                        )
                    }
                },
                onOpenTeamsSeeAll = { navController.navigate(Screen.SportsTeams.route) },
                onOpenFavoritesPicker = { navController.navigate(Screen.SportsFavorites.route) },
                onOpenLeagueDetail = { league ->
                    navController.navigate(
                        Screen.SportsLeagueDetail.createRoute(
                            leagueId = league.id,
                            leagueName = league.name,
                            sportName = league.sportName,
                            badgeUrl = league.badgeUrl
                        )
                    )
                },
                // A sports talk show: its page, with where it's on now and next in the guide.
                onOpenDetail = { itemId, itemType ->
                    navController.navigate(
                        Screen.Detail.createRoute(itemId = itemId, itemType = itemType, addonBaseUrl = "", liveAirings = true)
                    )
                },
                onOpenTeam = { team -> teamDetailRoute(team)?.let { navController.navigate(it) } }
            )
        }

        composable(Screen.SportsFavorites.route) {
            SportsFavoritesScreen()
        }

        composable(Screen.SportsTeams.route) {
            TeamsBrowseScreen(
                onTeamClick = { team -> teamDetailRoute(team)?.let { navController.navigate(it) } }
            )
        }

        composable(
            route = Screen.SportsLeagueDetail.route,
            arguments = listOf(
                navArgument("leagueId") { type = NavType.StringType },
                navArgument("leagueName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("sportName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("badgeUrl") { type = NavType.StringType; nullable = true; defaultValue = "" }
            )
        ) {
            val openGame = rememberGameOpener(navController)
            LeagueDetailScreen(
                onPlayEvent = openGame,
                onOpenTeam = { team -> teamDetailRoute(team)?.let { navController.navigate(it) } },
                // RCTV (owner's rows): a league channel or replay channel plays on the Live TV player.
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
                // RCTV: the league's highlights play inside RCTV (YouTube's official player).
                onPlayVideo = { videoId, title -> navController.navigate(Screen.YouTubeWatch.createRoute(videoId, title)) }
            )
        }

        composable(
            route = Screen.SportsTeamDetail.route,
            arguments = listOf(
                navArgument("leagueId") { type = NavType.StringType },
                navArgument("teamId") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("badgeUrl") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("color") { type = NavType.StringType; nullable = true; defaultValue = "" }
            )
        ) {
            val openGame = rememberGameOpener(navController)
            TeamDetailScreen(
                onOpenGame = openGame,
                // RCTV redesign (owner, My Recordings): a recorded game plays.
                onOpenRoute = { route -> navController.navigate(route) },
                // Another team of the league: in place of this one (Back goes where this one came from).
                onOpenTeam = { team ->
                    teamDetailRoute(team)?.let { route ->
                        navController.navigate(route) {
                            popUpTo(Screen.SportsTeamDetail.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(
            route = Screen.YouTubeWatch.route,
            arguments = listOf(
                navArgument("videoId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; nullable = true; defaultValue = "" }
            )
        ) { entry ->
            val videoId = com.nuvio.tv.data.trailer.YouTubeVideo.idOf(entry.arguments?.getString("videoId"))
            com.nuvio.tv.ui.screens.sports.SportsRecapPlayer(
                title = entry.arguments?.getString("title").orEmpty(),
                videoUrl = videoId?.let { com.nuvio.tv.data.trailer.YouTubeVideo.watchUrl(it) },
                audioUrl = null,
                isLoading = false,
                errorMessage = if (videoId == null) androidx.compose.ui.res.stringResource(R.string.detail_trailer_error) else null,
                onDismiss = { navController.popBackStack() },
                onRetry = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.SportsGameDetail.route,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("sportName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("leagueId") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("leagueName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("homeTeamId") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("homeTeamName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("homeTeamBadgeUrl") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("homeScore") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("awayTeamId") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("awayTeamName") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("awayTeamBadgeUrl") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("awayScore") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("startTimeMs") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("venue") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("status") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("statusDetail") { type = NavType.StringType; nullable = true; defaultValue = "" }
            )
        ) {
            // RCTV Cloud DVR: Watch DVR opens the player on the game's recording.
            GameDetailScreen(onOpenRoute = { route -> navController.navigate(route) })
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                showBuiltInHeader = !hideBuiltInHeaders,
                onNavigateToTracking = { navController.navigate(Screen.Tracking.route) },
                onNavigateToAddons = { navController.navigate(Screen.AddonManager.route) },
                onNavigateToPlugins = { navController.navigate(Screen.Plugins.route) },
                onNavigateToAuthQrSignIn = { navController.navigate(Screen.AuthQrSignIn.route) },
                onNavigateToManageProfiles = { navController.navigate(Screen.ManageProfiles.route) },
                onNavigateToSupportersContributors = {
                    navController.navigate(Screen.SupportersContributors.route)
                },
                onNavigateToLicensesAttributions = {
                    navController.navigate(Screen.LicensesAttributions.route)
                }
            )
        }

        composable(Screen.ManageProfiles.route) {
            ProfileSelectionScreen(
                onProfileSelected = {},
                screenMode = ProfileSelectionMode.Management,
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.Tracking.route) {
            TrackingSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.TmdbSettings.route) {
            TmdbSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.ThemeSettings.route) {
            ThemeSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.PlaybackSettings.route) {
            PlaybackSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.About.route) {
            AboutScreen(
                onBackPress = { navController.popBackStack() },
                onNavigateToSupportersContributors = {
                    navController.navigate(Screen.SupportersContributors.route)
                },
                onNavigateToLicensesAttributions = {
                    navController.navigate(Screen.LicensesAttributions.route)
                }
            )
        }

        if (AppFeaturePolicy.supportNuvioEnabled) {
            composable(Screen.SupportersContributors.route) {
                SupportersContributorsScreen(
                    onBackPress = { navController.popBackStack() }
                )
            }
        }

        composable(Screen.LicensesAttributions.route) {
            LicensesAttributionsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.AddonManager.route) {
            AddonManagerScreen(
                showBuiltInHeader = !hideBuiltInHeaders,
                onBackPress = { navController.popBackStack() },
                onNavigateToCatalogOrder = { navController.navigate(Screen.CatalogOrder.route) },
                onNavigateToCollections = { navController.navigate(Screen.Collections.route) }
            )
        }

        composable(Screen.CatalogOrder.route) {
            CatalogOrderScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.Collections.route) {
            com.nuvio.tv.ui.screens.collection.CollectionManagementScreen(
                onNavigateToEditor = { collectionId ->
                    navController.navigate(Screen.CollectionEditor.createRoute(collectionId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.CollectionEditor.route,
            arguments = listOf(
                navArgument("collectionId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            com.nuvio.tv.ui.screens.collection.CollectionEditorScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.FolderDetail.route,
            arguments = listOf(
                navArgument("collectionId") { type = NavType.StringType },
                navArgument("folderId") { type = NavType.StringType }
            )
        ) {
            com.nuvio.tv.ui.screens.collection.FolderDetailScreen(
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    val heroBackdrop = HeroBackdropState.consumeAndClear()
                    navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl, heroBackdropUrl = heroBackdrop))
                },
                onBack = { navController.popBackStack() }
            )
        }

        if (AppFeaturePolicy.pluginsEnabled) {
            composable(Screen.Plugins.route) {
                PluginScreen(
                    onBackPress = { navController.popBackStack() }
                )
            }
        }

        composable(Screen.Account.route) {
            AuthQrSignInScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.AuthSignIn.route) {
            AuthQrSignInScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.AuthQrSignIn.route) {
            AuthQrSignInScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(Screen.LayoutSettings.route) {
            LayoutSettingsScreen(
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.CatalogSeeAll.route,
            arguments = listOf(
                navArgument("catalogId") { type = NavType.StringType },
                navArgument("addonId") { type = NavType.StringType },
                navArgument("type") { type = NavType.StringType },
                navArgument("fromSearch") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val catalogId = backStackEntry.arguments?.getString("catalogId") ?: ""
            val addonId = backStackEntry.arguments?.getString("addonId") ?: ""
            val type = backStackEntry.arguments?.getString("type") ?: ""
            val fromSearch = backStackEntry.arguments?.getBoolean("fromSearch") ?: false

            // When coming from search, get the SearchViewModel from the Search back stack entry
            // so we share the same data (existing results + pagination)
            val searchBackStackEntry = androidx.compose.runtime.remember(fromSearch) {
                if (fromSearch) {
                    try { navController.getBackStackEntry(Screen.Search.route) } catch (_: Exception) { null }
                } else null
            }
            val searchViewModel: com.nuvio.tv.ui.screens.search.SearchViewModel? =
                if (searchBackStackEntry != null) {
                    androidx.hilt.navigation.compose.hiltViewModel<com.nuvio.tv.ui.screens.search.SearchViewModel>(searchBackStackEntry)
                } else null
            val homeBackStackEntry = androidx.compose.runtime.remember {
                try { navController.getBackStackEntry(Screen.Home.route) } catch (_: Exception) { null }
            }
            val homeViewModel: com.nuvio.tv.ui.screens.home.HomeViewModel =
                if (homeBackStackEntry != null) {
                    androidx.hilt.navigation.compose.hiltViewModel(homeBackStackEntry)
                } else {
                    androidx.hilt.navigation.compose.hiltViewModel(backStackEntry)
                }

            CatalogSeeAllScreen(
                catalogId = catalogId,
                addonId = addonId,
                type = type,
                searchViewModel = searchViewModel,
                viewModel = homeViewModel,
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl))
                },
                onBackPress = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.CastDetail.route,
            arguments = listOf(
                navArgument("personId") { type = NavType.StringType },
                navArgument("personName") { type = NavType.StringType },
                navArgument("preferCrew") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            CastDetailScreen(
                onBackPress = { navController.popBackStack() },
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl))
                }
            )
        }

        composable(
            route = Screen.TmdbEntityBrowse.route,
            arguments = listOf(
                navArgument("entityKind") { type = NavType.StringType },
                navArgument("entityId") { type = NavType.IntType },
                navArgument("entityName") { type = NavType.StringType },
                navArgument("sourceType") {
                    type = NavType.StringType
                    defaultValue = "tv"
                },
                navArgument("hub") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            TmdbEntityBrowseScreen(
                onBackPress = { navController.popBackStack() },
                onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
                    navController.navigate(Screen.Detail.createRoute(itemId, itemType, addonBaseUrl))
                },
                // RCTV: the studio page's Continue Watching plays where it was left, as Disney+'s does.
                onContinueWatchingClick = onContinueWatchingClick@{ item ->
                    if (!playbackAvailability.canStream(item)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@onContinueWatchingClick
                    }
                    navController.navigate(disneyContinueWatchingRoute(item))
                },
                // RCTV (owner: "Resume from last watch"): or from its beginning.
                onContinueWatchingFromBeginning = { item ->
                    navController.navigate(disneyContinueWatchingRoute(item, startFromBeginning = true))
                }
            )
        }
    }
}

/**
 * The Home page (Apple TV layout and its navigation). Shown by the "Home" menu item and, with the
 * very same content, by "Movies & TV".
 */
/** RCTV (owner): the new Home and where each of its cards goes. */
@Composable
private fun MainHomeRouteContent(navController: NavHostController, homeViewModel: HomeViewModel) {
    val playbackAvailability = LocalPlaybackAvailability.current
    val context = LocalContext.current
    val homeState by homeViewModel.uiState.collectAsState()
    val openGame = rememberGameOpener(navController)
    val openBanner = rememberBannerOpener(navController)
    // Continue Watching's card, played (from where it was left, or from the beginning).
    fun continueWatchingRoute(item: ContinueWatchingItem, startFromBeginning: Boolean = false): String = when (item) {
        is ContinueWatchingItem.InProgress -> Screen.Stream.createRoute(
            videoId = item.progress.videoId,
            contentType = item.progress.contentType,
            title = item.progress.name,
            poster = item.progress.poster,
            backdrop = item.progress.backdrop,
            logo = item.progress.logo,
            season = item.progress.season,
            episode = item.progress.episode,
            episodeName = item.progress.episodeTitle,
            genres = null,
            year = null,
            contentId = item.progress.contentId,
            contentName = item.progress.name,
            runtime = null,
            returnToDetailOnBack = item.progress.contentType.equals("series", ignoreCase = true),
            returnToHomeOnBack = true,
            startFromBeginning = startFromBeginning,
            contentLanguage = item.contentLanguage
        )
        is ContinueWatchingItem.NextUp -> Screen.Stream.createRoute(
            videoId = item.info.videoId,
            contentType = item.info.contentType,
            title = item.info.name,
            poster = item.info.poster,
            backdrop = item.info.backdrop,
            logo = item.info.logo,
            season = item.info.season,
            episode = item.info.episode,
            episodeName = item.info.episodeTitle,
            genres = null,
            year = null,
            contentId = item.info.contentId,
            contentName = item.info.name,
            runtime = null,
            returnToDetailOnBack = item.info.contentType.equals("series", ignoreCase = true),
            returnToHomeOnBack = true,
            startFromBeginning = startFromBeginning,
            contentLanguage = item.info.contentLanguage
        )
    }
    com.nuvio.tv.ui.screens.mainhome.MainHomeScreen(
        homeState = homeState,
        // RCTV Cloud DVR: "Start from beginning" on a channel whose show is being recorded.
        onOpenRoute = { route -> navController.navigate(route) },
        onOpenTitle = { meta ->
            navController.navigate(Screen.Detail.createRoute(itemId = meta.id, itemType = meta.apiType))
        },
        // The banner's Play, as on Movies & TV: the title's page, playing.
        onPlayTitle = { meta ->
            navController.navigate(Screen.Detail.createRoute(itemId = meta.id, itemType = meta.apiType, playOnLoad = true))
        },
        onToggleLibrary = { meta ->
            if (homeState.librarySourceMode == com.nuvio.tv.domain.model.LibrarySourceMode.LOCAL) {
                homeViewModel.togglePosterLibrary(meta, null)
            } else {
                // Lists are picked on the title's page.
                navController.navigate(Screen.Detail.createRoute(itemId = meta.id, itemType = meta.apiType))
            }
        },
        onTitleShown = { meta -> homeViewModel.refreshPosterLibraryStatus(meta) },
        onContinueWatching = onContinue@{ item ->
            if (!playbackAvailability.canStream(item)) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                return@onContinue
            }
            navController.navigate(continueWatchingRoute(item))
        },
        onContinueWatchingDetails = { item ->
            val (id, type) = when (item) {
                is ContinueWatchingItem.InProgress -> item.progress.contentId to item.progress.contentType
                is ContinueWatchingItem.NextUp -> item.info.contentId to item.info.contentType
            }
            navController.navigate(Screen.Detail.createRoute(itemId = id, itemType = type))
        },
        onContinueWatchingFromBeginning = onBeginning@{ item ->
            if (!playbackAvailability.canStream(item)) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                return@onBeginning
            }
            navController.navigate(continueWatchingRoute(item, startFromBeginning = true))
        },
        onRemoveContinueWatching = { item ->
            when (item) {
                is ContinueWatchingItem.InProgress -> homeViewModel.onEvent(
                    com.nuvio.tv.ui.screens.home.HomeEvent.OnRemoveContinueWatching(
                        item.progress.contentId, item.progress.season, item.progress.episode, false
                    )
                )
                is ContinueWatchingItem.NextUp -> homeViewModel.onEvent(
                    com.nuvio.tv.ui.screens.home.HomeEvent.OnRemoveContinueWatching(
                        item.info.contentId, item.info.seedSeason, item.info.seedEpisode, true
                    )
                )
            }
        },
        onOpenGame = openGame,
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
        onOpenChannelProfile = { channel -> navController.navigate(Screen.ChannelProfile.createRoute(channel.id)) },
        onBannerAction = openBanner,
        onOpenCollection = { id -> navController.navigate(Screen.RctvCollection.createRoute(id)) },
        onCategory = { category ->
            // RCTV (owner): Live TV the Guide, Shows and Movies Discover on TV Shows or Movies, News
            // its own page, Sports the Sports page, Documentaries and Kids Discover on that genre.
            val route = when (category) {
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.LIVE_TV -> Screen.LiveTv.route
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.NEWS -> Screen.News.route
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.SPORTS -> Screen.Sports.route
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.SHOWS -> Screen.DiscoverGenre.createRoute("shows", 0)
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.MOVIES -> Screen.DiscoverGenre.createRoute("movies", 0)
                // TMDB's Documentary and Family genres.
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.DOCUMENTARIES -> Screen.DiscoverGenre.createRoute("all", 99)
                com.nuvio.tv.ui.screens.mainhome.MainHomeCategory.KIDS -> Screen.DiscoverGenre.createRoute("all", 10751)
            }
            navController.navigate(route) { launchSingleTop = true }
        }
    )
}

@Composable
private fun HomeRouteContent(
    navController: NavHostController,
    viewModel: HomeViewModel
) {
    val openBanner = rememberBannerOpener(navController)
    val playbackAvailability = LocalPlaybackAvailability.current
    val context = LocalContext.current
    fun createContinueWatchingRoute(
        item: ContinueWatchingItem,
        manualSelection: Boolean = false,
        startFromBeginning: Boolean = false
    ): String {
        return when (item) {
            is ContinueWatchingItem.InProgress -> Screen.Stream.createRoute(
                videoId = item.progress.videoId,
                contentType = item.progress.contentType,
                title = item.progress.name,
                poster = item.progress.poster,
                backdrop = item.progress.backdrop,
                logo = item.progress.logo,
                season = item.progress.season,
                episode = item.progress.episode,
                episodeName = item.progress.episodeTitle,
                genres = null,
                year = null,
                contentId = item.progress.contentId,
                contentName = item.progress.name,
                runtime = null,
                manualSelection = manualSelection,
                returnToDetailOnBack = item.progress.contentType.equals("series", ignoreCase = true),
                returnToHomeOnBack = true,
                startFromBeginning = startFromBeginning,
                contentLanguage = item.contentLanguage
            )
            is ContinueWatchingItem.NextUp -> Screen.Stream.createRoute(
                videoId = item.info.videoId,
                contentType = item.info.contentType,
                title = item.info.name,
                poster = item.info.poster,
                backdrop = item.info.backdrop,
                logo = item.info.logo,
                season = item.info.season,
                episode = item.info.episode,
                episodeName = item.info.episodeTitle,
                genres = null,
                year = null,
                contentId = item.info.contentId,
                contentName = item.info.name,
                runtime = null,
                manualSelection = manualSelection,
                returnToDetailOnBack = item.info.contentType.equals("series", ignoreCase = true),
                returnToHomeOnBack = true,
                startFromBeginning = startFromBeginning,
                contentLanguage = item.info.contentLanguage
            )
        }
    }

    HomeScreen(
        viewModel = viewModel,
        onNavigateToDetail = { itemId, itemType, addonBaseUrl ->
            val heroBackdrop = HeroBackdropState.consumeAndClear()
            navController.navigate(
                Screen.Detail.createRoute(
                    itemId = itemId,
                    itemType = itemType,
                    addonBaseUrl = addonBaseUrl,
                    heroBackdropUrl = heroBackdrop
                )
            )
        },
        onContinueWatchingClick = onContinueWatchingClick@{ item ->
            if (!playbackAvailability.canStream(item)) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                return@onContinueWatchingClick
            }
            navController.navigate(createContinueWatchingRoute(item))
        },
        onContinueWatchingStartFromBeginning = onContinueWatchingStartFromBeginning@{ item ->
            if (!playbackAvailability.canStream(item)) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                return@onContinueWatchingStartFromBeginning
            }
            navController.navigate(
                createContinueWatchingRoute(item, startFromBeginning = true)
            )
        },
        onContinueWatchingPlayManually = onContinueWatchingPlayManually@{ item ->
            if (!playbackAvailability.canStream(item)) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                return@onContinueWatchingPlayManually
            }
            navController.navigate(
                createContinueWatchingRoute(item, manualSelection = true)
            )
        },
        onNavigateToCatalogSeeAll = { catalogId, addonId, type ->
            navController.navigate(Screen.CatalogSeeAll.createRoute(catalogId, addonId, type))
        },
        onNavigateToFolderDetail = { collectionId, folderId ->
            navController.navigate(Screen.FolderDetail.createRoute(collectionId, folderId))
        },
        onPlayFromHero = { itemId, itemType ->
            navController.navigate(
                Screen.Detail.createRoute(
                    itemId = itemId,
                    itemType = itemType,
                    playOnLoad = true
                )
            )
        },
        onOpenHomeLink = { link ->
            when (link) {
                // A row's whole list (or a franchise's movies), on the hub See All page; Back returns to Home.
                is com.nuvio.tv.ui.screens.home.HomeLink.SeeAll -> navController.navigate(
                    Screen.DisneyPlusBrand.createRoute(com.nuvio.tv.data.disneyplus.DisneyPlusHub.HOME.key, seeAll = link.rowId)
                )
                // Discover on that genre: movies and series for a movie genre, series for a series genre.
                is com.nuvio.tv.ui.screens.home.HomeLink.Genre -> navController.navigate(
                    Screen.DiscoverGenre.createRoute(
                        type = if (link.tile.mediaType == com.nuvio.tv.domain.model.TmdbCollectionMediaType.TV) "shows" else "all",
                        genreId = link.tile.genreId
                    )
                )
                // Top Channels: the channel's page, as from its logo in the Guide.
                is com.nuvio.tv.ui.screens.home.HomeLink.LiveChannel -> navController.navigate(
                    Screen.ChannelProfile.createRoute(link.channelId)
                )
                // RCTV Control: a website banner's button.
                is com.nuvio.tv.ui.screens.home.HomeLink.Banner -> openBanner(link.action)
            }
        },
        onOpenStreamingService = { service ->
            val appHub = service.appHub
            val group = service.group
            if (group != null) {
                // A page of studio tiles (Independent Film Company: Bleecker Street, IFC Films, NEON...).
                navController.navigate(Screen.StudioGroup.createRoute(group)) {
                    launchSingleTop = true
                }
            } else if (appHub != null) {
                // The app's own Disney+ / Paramount+ / discovery+ / HBO Max section; Back returns to Home.
                val route = if (appHub == "main") Screen.DisneyPlus.route else Screen.DisneyPlusBrand.createRoute(appHub)
                navController.navigate(route) {
                    launchSingleTop = true
                }
            } else {
                val target = service.target
                if (target != null) {
                    navController.navigate(
                        Screen.TmdbEntityBrowse.createRoute(
                            entityKind = target.entityKind,
                            entityId = target.entityId,
                            entityName = service.name,
                            // Studios (A24...) are mostly films; services lead with series.
                            sourceType = if (target.entityKind == "company") "movie" else "tv",
                            // Shown as a streaming hub: the platform's logo above a big hero banner.
                            hub = service.key
                        )
                    )
                }
            }
        }
    )
}

/**
 * RCTV (owner, faster app): how long one page fades into the next. It was 350 ms, both pages drawn
 * the whole time (heavy on a TV box): a page now comes in sooner, the same fade.
 */
private const val PAGE_FADE_MS = 200
