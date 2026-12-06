package com.nuvio.tv.ui.navigation

import android.os.SystemClock
import java.net.URLEncoder

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Detail : Screen("detail/{itemId}/{itemType}?addonBaseUrl={addonBaseUrl}&returnFocusSeason={returnFocusSeason}&returnFocusEpisode={returnFocusEpisode}&returnToHomeOnBack={returnToHomeOnBack}&heroBackdropUrl={heroBackdropUrl}&playOnLoad={playOnLoad}&manualSelection={manualSelection}&liveAirings={liveAirings}&exactEpisode={exactEpisode}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        /**
         * [liveAirings]: the page shows "On Now & Upcoming", the title's showings in the Live TV
         * guide (a sports talk show opened from Sports).
         */
        fun createRoute(
            itemId: String,
            itemType: String,
            addonBaseUrl: String? = null,
            returnFocusSeason: Int? = null,
            returnFocusEpisode: Int? = null,
            returnToHomeOnBack: Boolean = false,
            heroBackdropUrl: String? = null,
            playOnLoad: Boolean = false,
            manualSelection: Boolean = false,
            liveAirings: Boolean = false,
            /** Open on [returnFocusSeason]/[returnFocusEpisode] exactly (an episode in the library). */
            exactEpisode: Boolean = false
        ): String {
            // An episode saved from the Live TV guide opens its series, on that episode.
            if (itemType == com.nuvio.tv.data.livetv.LiveProgramLibrary.EPISODE_TYPE) {
                com.nuvio.tv.data.livetv.LiveProgramLibrary.parseEpisodeId(itemId)?.let { (series, season, episode) ->
                    return createRoute(
                        itemId = series,
                        itemType = "series",
                        addonBaseUrl = addonBaseUrl,
                        returnFocusSeason = returnFocusSeason ?: season,
                        returnFocusEpisode = returnFocusEpisode ?: episode,
                        returnToHomeOnBack = returnToHomeOnBack,
                        heroBackdropUrl = heroBackdropUrl,
                        playOnLoad = playOnLoad,
                        manualSelection = manualSelection,
                        liveAirings = liveAirings,
                        exactEpisode = true
                    )
                }
            }
            val encodedItemId = encode(itemId)
            val encodedItemType = encode(itemType)
            val encodedAddon = addonBaseUrl?.let { encode(it) } ?: ""
            val encodedHeroBackdrop = heroBackdropUrl?.let { encode(it) } ?: ""
            return "detail/$encodedItemId/$encodedItemType?addonBaseUrl=$encodedAddon&returnFocusSeason=${returnFocusSeason ?: ""}&returnFocusEpisode=${returnFocusEpisode ?: ""}&returnToHomeOnBack=$returnToHomeOnBack&heroBackdropUrl=$encodedHeroBackdrop&playOnLoad=$playOnLoad&manualSelection=$manualSelection&liveAirings=$liveAirings&exactEpisode=$exactEpisode"
        }
    }
    data object Stream : Screen("stream/{videoId}/{contentType}/{title}?poster={poster}&backdrop={backdrop}&logo={logo}&season={season}&episode={episode}&episodeName={episodeName}&genres={genres}&year={year}&contentId={contentId}&contentName={contentName}&runtime={runtime}&manualSelection={manualSelection}&returnToDetailOnBack={returnToDetailOnBack}&returnToHomeOnBack={returnToHomeOnBack}&startFromBeginning={startFromBeginning}&contentLanguage={contentLanguage}&profileId={profileId}&edition={edition}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(
            videoId: String,
            contentType: String,
            title: String,
            poster: String? = null,
            backdrop: String? = null,
            logo: String? = null,
            season: Int? = null,
            episode: Int? = null,
            episodeName: String? = null,
            genres: String? = null,
            year: String? = null,
            contentId: String? = null,
            contentName: String? = null,
            runtime: Int? = null,
            manualSelection: Boolean = false,
            returnToDetailOnBack: Boolean = false,
            returnToHomeOnBack: Boolean = false,
            startFromBeginning: Boolean = false,
            contentLanguage: String? = null,
            profileId: Int? = null,
            /** RCTV: a movie's version from its Extras (ReleaseEdition.key: "extended", "directors_cut"). */
            edition: String? = null
        ): String {
            val encodedVideoId = encode(videoId)
            val encodedContentTypePath = encode(contentType)
            val encodedTitle = encode(title)
            val encodedPoster = poster?.let { encode(it) } ?: ""
            val encodedBackdrop = backdrop?.let { encode(it) } ?: ""
            val encodedLogo = logo?.let { encode(it) } ?: ""
            val encodedEpisodeName = episodeName?.let { encode(it) } ?: ""
            val encodedGenres = genres?.let { encode(it) } ?: ""
            val encodedYear = year?.let { encode(it) } ?: ""
            val encodedContentId = contentId?.let { encode(it) } ?: ""
            val encodedContentName = contentName?.let { encode(it) } ?: ""
            val encodedContentLanguage = contentLanguage?.let { encode(it) } ?: ""
            return "stream/$encodedVideoId/$encodedContentTypePath/$encodedTitle?poster=$encodedPoster&backdrop=$encodedBackdrop&logo=$encodedLogo&season=${season ?: ""}&episode=${episode ?: ""}&episodeName=$encodedEpisodeName&genres=$encodedGenres&year=$encodedYear&contentId=$encodedContentId&contentName=$encodedContentName&runtime=${runtime ?: ""}&manualSelection=$manualSelection&returnToDetailOnBack=$returnToDetailOnBack&returnToHomeOnBack=$returnToHomeOnBack&startFromBeginning=$startFromBeginning&contentLanguage=$encodedContentLanguage&profileId=${profileId ?: ""}&edition=${edition?.let { encode(it) } ?: ""}"
        }
    }
    data object Player : Screen("player/{streamUrl}/{title}?streamName={streamName}&year={year}&headers={headers}&contentId={contentId}&contentType={contentType}&contentName={contentName}&poster={poster}&backdrop={backdrop}&logo={logo}&videoId={videoId}&season={season}&episode={episode}&episodeTitle={episodeTitle}&bingeGroup={bingeGroup}&autoPlayNav={autoPlayNav}&returnToDetailOnBack={returnToDetailOnBack}&returnToHomeOnBack={returnToHomeOnBack}&filename={filename}&videoHash={videoHash}&videoSize={videoSize}&startFromBeginning={startFromBeginning}&addonName={addonName}&addonLogo={addonLogo}&streamDescription={streamDescription}&infoHash={infoHash}&fileIdx={fileIdx}&sources={sources}&contentLanguage={contentLanguage}&cloudSessionToken={cloudSessionToken}&launchStartedAtMs={launchStartedAtMs}&profileId={profileId}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(
            streamUrl: String,
            title: String,
            streamName: String? = null,
            year: String? = null,
            headers: Map<String, String>? = null,
            contentId: String? = null,
            contentType: String? = null,
            contentName: String? = null,
            poster: String? = null,
            backdrop: String? = null,
            logo: String? = null,
            videoId: String? = null,
            season: Int? = null,
            episode: Int? = null,
            episodeTitle: String? = null,
            bingeGroup: String? = null,
            autoPlayNav: Boolean = false,
            returnToDetailOnBack: Boolean = false,
            returnToHomeOnBack: Boolean = false,
            filename: String? = null,
            videoHash: String? = null,
            videoSize: Long? = null,
            startFromBeginning: Boolean = false,
            addonName: String? = null,
            addonLogo: String? = null,
            streamDescription: String? = null,
            infoHash: String? = null,
            fileIdx: Int? = null,
            sources: List<String>? = null,
            contentLanguage: String? = null,
            cloudSessionToken: String? = null,
            launchStartedAtMs: Long = SystemClock.elapsedRealtime(),
            profileId: Int? = null
        ): String {
            val encodedUrl = encode(streamUrl)
            val encodedTitle = encode(title)
            val encodedStreamName = streamName?.let { encode(it) } ?: ""
            val encodedYear = year?.let { encode(it) } ?: ""
            val encodedHeaders = headers?.let {
                encode(org.json.JSONObject(it).toString())
            } ?: ""
            val encodedContentId = contentId?.let { encode(it) } ?: ""
            val encodedContentType = contentType?.let { encode(it) } ?: ""
            val encodedContentName = contentName?.let { encode(it) } ?: ""
            val encodedPoster = poster?.let { encode(it) } ?: ""
            val encodedBackdrop = backdrop?.let { encode(it) } ?: ""
            val encodedLogo = logo?.let { encode(it) } ?: ""
            val encodedVideoId = videoId?.let { encode(it) } ?: ""
            val encodedEpisodeTitle = episodeTitle?.let { encode(it) } ?: ""
            val encodedBingeGroup = bingeGroup?.let { encode(it) } ?: ""
            val encodedFilename = filename?.let { encode(it) } ?: ""
            val encodedVideoHash = videoHash ?: ""
            val encodedAddonName = addonName?.let { encode(it) } ?: ""
            val encodedAddonLogo = addonLogo?.let { encode(it) } ?: ""
            val encodedStreamDescription = streamDescription?.let { encode(it) } ?: ""
            val encodedInfoHash = infoHash ?: ""
            val encodedSources = sources?.let { encode(org.json.JSONArray(it).toString()) } ?: ""
            val encodedContentLanguage = contentLanguage?.let { encode(it) } ?: ""
            val encodedCloudSessionToken = cloudSessionToken?.let { encode(it) } ?: ""
            return "player/$encodedUrl/$encodedTitle?streamName=$encodedStreamName&year=$encodedYear&headers=$encodedHeaders&contentId=$encodedContentId&contentType=$encodedContentType&contentName=$encodedContentName&poster=$encodedPoster&backdrop=$encodedBackdrop&logo=$encodedLogo&videoId=$encodedVideoId&season=${season ?: ""}&episode=${episode ?: ""}&episodeTitle=$encodedEpisodeTitle&bingeGroup=$encodedBingeGroup&autoPlayNav=$autoPlayNav&returnToDetailOnBack=$returnToDetailOnBack&returnToHomeOnBack=$returnToHomeOnBack&filename=$encodedFilename&videoHash=$encodedVideoHash&videoSize=${videoSize ?: ""}&startFromBeginning=$startFromBeginning&addonName=$encodedAddonName&addonLogo=$encodedAddonLogo&streamDescription=$encodedStreamDescription&infoHash=$encodedInfoHash&fileIdx=${fileIdx ?: ""}&sources=$encodedSources&contentLanguage=$encodedContentLanguage&cloudSessionToken=$encodedCloudSessionToken&launchStartedAtMs=$launchStartedAtMs&profileId=${profileId ?: ""}"
        }
    }
    data object Search : Screen("search")
    data object Discover : Screen("discover")
    /** Menu "Movies & TV": the very same page as Home, on Home's own data. */
    data object MoviesTv : Screen("movies_tv")
    /** RCTV (owner): menu "What to Watch?": the roulette that picks something not seen yet. */
    data object WhatToWatch : Screen("what_to_watch")
    data object Library : Screen("library")
    data object LiveTv : Screen("live_tv")
    data object IptvSources : Screen("iptv_sources")
    /** A channel's profile page, opened from its logo in the Live TV guide. */
    data object ChannelProfile : Screen("channel_profile/{channelId}") {
        fun createRoute(channelId: String): String =
            "channel_profile/" + URLEncoder.encode(channelId, "UTF-8").replace("+", "%20")
    }
    data object DisneyPlus : Screen("disney_plus")
    /** A Disney+ brand page (Disney, Pixar...) or a Paramount+ / discovery+ page (main or a brand). [hub] is a DisneyPlusHub key. */
    data object DisneyPlusBrand : Screen("disney_plus/{hub}?seeAll={seeAll}") {
        /** [seeAll]: open straight on that row's See All page (Home's rows); Back then closes the page. */
        fun createRoute(hub: String, seeAll: String? = null): String =
            "disney_plus/$hub" + (seeAll?.let { "?seeAll=" + URLEncoder.encode(it, "UTF-8") } ?: "")
    }
    /** Discover opened on one genre (from Home's genre cards): [type] "all", "shows" or "movies", TMDB genre id (0: none). */
    data object DiscoverGenre : Screen("discover_genre/{type}/{genreId}") {
        fun createRoute(type: String, genreId: Int): String = "discover_genre/$type/$genreId"
    }
    /** A page of studio tiles opened from a Home tile (e.g. Independent Film Company). */
    data object StudioGroup : Screen("studio_group/{group}") {
        fun createRoute(group: String): String = "studio_group/$group"
    }
    data object Sports : Screen("sports")
    /** RCTV (owner): Home's News: the news channels, their shows and what's on (like YouTube TV's). */
    data object News : Screen("news")
    data object SportsFavorites : Screen("sports_favorites")
    data object SportsTeams : Screen("sports_teams")
    data object SportsLeagueDetail : Screen("sports_league/{leagueId}?leagueName={leagueName}&sportName={sportName}&badgeUrl={badgeUrl}") {
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(leagueId: String, leagueName: String, sportName: String, badgeUrl: String? = null): String {
            val encodedBadge = badgeUrl?.let { encode(it) } ?: ""
            return "sports_league/${encode(leagueId)}?leagueName=${encode(leagueName)}&sportName=${encode(sportName)}&badgeUrl=$encodedBadge"
        }
    }
    /** A team's page (any league): opened from a team's tile, My Teams or the Library. */
    data object SportsTeamDetail : Screen("sports_team/{leagueId}/{teamId}?name={name}&badgeUrl={badgeUrl}&color={color}") {
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(leagueId: String, teamId: String, name: String, badgeUrl: String? = null, color: String? = null): String =
            "sports_team/${encode(leagueId)}/${encode(teamId)}?name=${encode(name)}" +
                "&badgeUrl=${badgeUrl?.let { encode(it) }.orEmpty()}&color=${color?.let { encode(it) }.orEmpty()}"
    }
    /**
     * RCTV Smart Player: a YouTube video full screen in YouTube's official player (a Banana Ball
     * game streaming live on YouTube).
     */
    data object YouTubeWatch : Screen("youtube_watch/{videoId}?title={title}") {
        fun createRoute(videoId: String, title: String): String =
            "youtube_watch/" + URLEncoder.encode(videoId, "UTF-8").replace("+", "%20") +
                "?title=" + URLEncoder.encode(title, "UTF-8").replace("+", "%20")
    }
    data object SportsGameDetail : Screen(
        "sports_game/{eventId}?name={name}&sportName={sportName}&leagueId={leagueId}&leagueName={leagueName}" +
            "&homeTeamId={homeTeamId}&homeTeamName={homeTeamName}&homeTeamBadgeUrl={homeTeamBadgeUrl}&homeScore={homeScore}" +
            "&awayTeamId={awayTeamId}&awayTeamName={awayTeamName}&awayTeamBadgeUrl={awayTeamBadgeUrl}&awayScore={awayScore}" +
            "&startTimeMs={startTimeMs}&venue={venue}&status={status}&statusDetail={statusDetail}"
    ) {
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        private fun encodeOrEmpty(value: String?): String = value?.let { encode(it) } ?: ""

        fun createRoute(
            eventId: String,
            name: String,
            sportName: String?,
            leagueId: String?,
            leagueName: String?,
            homeTeamId: String?,
            homeTeamName: String,
            homeTeamBadgeUrl: String?,
            homeScore: Int?,
            awayTeamId: String?,
            awayTeamName: String,
            awayTeamBadgeUrl: String?,
            awayScore: Int?,
            startTimeMs: Long?,
            venue: String?,
            status: String,
            statusDetail: String?
        ): String {
            return "sports_game/${encode(eventId)}" +
                "?name=${encode(name)}" +
                "&sportName=${encodeOrEmpty(sportName)}" +
                "&leagueId=${encodeOrEmpty(leagueId)}" +
                "&leagueName=${encodeOrEmpty(leagueName)}" +
                "&homeTeamId=${encodeOrEmpty(homeTeamId)}" +
                "&homeTeamName=${encode(homeTeamName)}" +
                "&homeTeamBadgeUrl=${encodeOrEmpty(homeTeamBadgeUrl)}" +
                "&homeScore=${homeScore ?: ""}" +
                "&awayTeamId=${encodeOrEmpty(awayTeamId)}" +
                "&awayTeamName=${encode(awayTeamName)}" +
                "&awayTeamBadgeUrl=${encodeOrEmpty(awayTeamBadgeUrl)}" +
                "&awayScore=${awayScore ?: ""}" +
                "&startTimeMs=${startTimeMs ?: ""}" +
                "&venue=${encodeOrEmpty(venue)}" +
                "&status=${encode(status)}" +
                "&statusDetail=${encodeOrEmpty(statusDetail)}"
        }
    }
    data object Settings : Screen("settings")
    data object Tracking : Screen("trakt")
    data object TmdbSettings : Screen("tmdb_settings")
    data object ThemeSettings : Screen("theme_settings")
    data object PlaybackSettings : Screen("playback_settings")
    data object About : Screen("about")
    data object SupportersContributors : Screen("supporters_contributors")
    data object LicensesAttributions : Screen("licenses_attributions")
    data object AddonManager : Screen("addon_manager")
    data object CatalogOrder : Screen("catalog_order")
    data object Plugins : Screen("plugins")
    data object ExperienceModeSelection : Screen("experience_mode_selection")
    data object LayoutSelection : Screen("layout_selection")
    data object LayoutSettings : Screen("layout_settings")
    data object Account : Screen("account")
    data object ManageProfiles : Screen("manage_profiles")
    data object AuthSignIn : Screen("auth_sign_in")
    data object AuthQrSignIn : Screen("auth_qr_sign_in")
    data object SyncCodeGenerate : Screen("sync_code_generate")
    data object SyncCodeClaim : Screen("sync_code_claim")
    data object CatalogSeeAll : Screen("catalog_see_all/{catalogId}/{addonId}/{type}?fromSearch={fromSearch}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(catalogId: String, addonId: String, type: String, fromSearch: Boolean = false): String {
            return "catalog_see_all/${encode(catalogId)}/${encode(addonId)}/${encode(type)}?fromSearch=$fromSearch"
        }
    }

    data object Collections : Screen("collections")

    /** RCTV Control: a collection the owner published on the website (opened from a Home banner). */
    data object RctvCollection : Screen("rctv_collection/{collectionId}") {
        fun createRoute(collectionId: String): String =
            "rctv_collection/" + URLEncoder.encode(collectionId, "UTF-8").replace("+", "%20")
    }

    /** RCTV Control: a Home banner's Live TV channel, found in the guide by [name] and played. */
    data object RctvLiveChannel : Screen("rctv_live_channel/{name}") {
        fun createRoute(name: String): String =
            "rctv_live_channel/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    }

    data object CollectionEditor : Screen("collection_editor?collectionId={collectionId}") {
        fun createRoute(collectionId: String? = null): String {
            return "collection_editor?collectionId=${collectionId ?: ""}"
        }
    }

    data object FolderDetail : Screen("folder_detail/{collectionId}/{folderId}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(collectionId: String, folderId: String): String {
            return "folder_detail/${encode(collectionId)}/${encode(folderId)}"
        }
    }

    data object ProfileSelection : Screen("profile_selection")

    data object CastDetail : Screen("cast_detail/{personId}/{personName}?preferCrew={preferCrew}") {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(
            personId: Int,
            personName: String,
            preferCrew: Boolean = false
        ): String {
            return "cast_detail/$personId/${encode(personName)}?preferCrew=$preferCrew"
        }
    }

    /**
     * A TMDB provider / company / network page. [hub] is set when it was opened from one of Home's
     * streaming tiles (the tile's key, e.g. "netflix"): the page then shows as a streaming hub, with the
     * platform's logo above a big hero banner.
     */
    data object TmdbEntityBrowse : Screen(
        "tmdb_entity_browse/{entityKind}/{entityId}/{entityName}?sourceType={sourceType}&hub={hub}"
    ) {
        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun createRoute(
            entityKind: String,
            entityId: Int,
            entityName: String,
            sourceType: String,
            hub: String? = null
        ): String {
            val hubArg = hub?.let { "&hub=${encode(it)}" }.orEmpty()
            return "tmdb_entity_browse/${encode(entityKind)}/$entityId/${encode(entityName)}?sourceType=${encode(sourceType)}$hubArg"
        }
    }
}
