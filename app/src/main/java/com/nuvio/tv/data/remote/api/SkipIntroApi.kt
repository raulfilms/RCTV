package com.nuvio.tv.data.remote.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// --- IntroDB API ---

/**
 * RCTV: IntroDB's public address (introdb.app: reads need no key or account), used when the build
 * names none: Skip Intro / Recap / Credits then works on every series and movie IntroDB knows, not
 * only on anime (AniSkip). A build that names its own address keeps it.
 */
const val INTRODB_PUBLIC_URL = "https://api.introdb.app/"

fun introDbBaseUrl(): String = com.nuvio.tv.BuildConfig.INTRODB_API_URL.ifBlank { INTRODB_PUBLIC_URL }

interface IntroDbApi {
    @GET("segments")
    suspend fun getSegments(
        @Query("imdb_id") imdbId: String,
        @Query("season") season: Int? = null,
        @Query("episode") episode: Int? = null,
        @Query("is_movie") isMovie: Boolean? = null
    ): Response<IntroDbSegmentsResponse>
}

@JsonClass(generateAdapter = true)
data class IntroDbSegmentsResponse(
    @Json(name = "imdb_id") val imdbId: String? = null,
    @Json(name = "media_type") val mediaType: String? = null,
    @Json(name = "is_movie") val isMovie: Boolean? = null,
    @Json(name = "season") val season: Int? = null,
    @Json(name = "episode") val episode: Int? = null,
    @Json(name = "intro") val intro: IntroDbSegment? = null,
    @Json(name = "recap") val recap: IntroDbSegment? = null,
    @Json(name = "outro") val outro: IntroDbSegment? = null,
    @Json(name = "post_credits") val postCredits: IntroDbSegment? = null
)

@JsonClass(generateAdapter = true)
data class IntroDbSegment(
    @Json(name = "start_sec") val startSec: Double? = null,
    @Json(name = "end_sec") val endSec: Double? = null,
    @Json(name = "start_ms") val startMs: Long? = null,
    @Json(name = "end_ms") val endMs: Long? = null,
    @Json(name = "confidence") val confidence: Double? = null,
    @Json(name = "submission_count") val submissionCount: Int? = null,
    @Json(name = "updated_at") val updatedAt: String? = null
)

// --- TheIntroDB API ---

/**
 * RCTV (owner: Young Sheldon's Skip Intro came late and cut the episode; "como está en Nuvio"):
 * TheIntroDB (theintrodb.org), the intro times Nuvio uses. Reads need no key. Times in ms; a start
 * of null is the file's beginning, an end of null its end.
 */
const val THE_INTRO_DB_URL = "https://api.theintrodb.org/v4/"

interface TheIntroDbApi {
    @GET("media")
    suspend fun getMedia(
        @Query("imdb_id") imdbId: String,
        @Query("season") season: Int? = null,
        @Query("episode") episode: Int? = null
    ): Response<TheIntroDbMediaResponse>
}

@JsonClass(generateAdapter = true)
data class TheIntroDbMediaResponse(
    @Json(name = "intro") val intro: List<TheIntroDbSegment>? = null,
    @Json(name = "recap") val recap: List<TheIntroDbSegment>? = null,
    @Json(name = "credits") val credits: List<TheIntroDbSegment>? = null
)

@JsonClass(generateAdapter = true)
data class TheIntroDbSegment(
    @Json(name = "start_ms") val startMs: Long? = null,
    @Json(name = "end_ms") val endMs: Long? = null
)

// --- SkipDB API ---

/**
 * RCTV (owner, the same): SkipDB (skipdb.tv), whose times are matched to the file's length (given
 * in seconds): another release's times are moved to this one ("conservative": only earlier, so the
 * button never shows late). Reads need no key (120 a minute). Data under ODbL 1.0 (credited in
 * Licenses & Attributions); read-only use to show skip times is allowed.
 */
const val SKIP_DB_URL = "https://api.skipdb.tv/"

interface SkipDbApi {
    @GET("api/segments")
    suspend fun getSegments(
        @Query("imdb_id") imdbId: String,
        @Query("season") season: Int? = null,
        @Query("episode") episode: Int? = null,
        @Query("duration") durationSec: Long? = null
    ): Response<SkipDbSegmentsResponse>
}

@JsonClass(generateAdapter = true)
data class SkipDbSegmentsResponse(
    @Json(name = "segments") val segments: SkipDbSegments? = null,
    @Json(name = "intro_length_estimate_ms") val introLengthEstimateMs: Long? = null
)

@JsonClass(generateAdapter = true)
data class SkipDbSegments(
    @Json(name = "intro") val intro: SkipDbSegment? = null,
    @Json(name = "recap") val recap: SkipDbSegment? = null,
    @Json(name = "outro") val outro: SkipDbSegment? = null
)

@JsonClass(generateAdapter = true)
data class SkipDbSegment(
    @Json(name = "start_ms") val startMs: Long? = null,
    @Json(name = "end_ms") val endMs: Long? = null,
    @Json(name = "match") val match: String? = null,
    @Json(name = "adjusted") val adjusted: Boolean? = null,
    @Json(name = "offset_ms") val offsetMs: Long? = null,
    @Json(name = "confidence") val confidence: Double? = null
)

// --- AniSkip API ---

interface AniSkipApi {
    @GET("skip-times/{malId}/{episode}")
    suspend fun getSkipTimes(
        @Path("malId") malId: String,
        @Path("episode") episode: Int,
        @Query("types[]") types: List<String>,
        @Query("episodeLength") episodeLength: Int = 0
    ): Response<AniSkipResponse>
}

@JsonClass(generateAdapter = true)
data class AniSkipResponse(
    @Json(name = "found") val found: Boolean = false,
    @Json(name = "results") val results: List<AniSkipResult>? = null
)

@JsonClass(generateAdapter = true)
data class AniSkipResult(
    @Json(name = "interval") val interval: AniSkipInterval,
    @Json(name = "skipType") val skipType: String,
    @Json(name = "skipId") val skipId: String? = null
)

@JsonClass(generateAdapter = true)
data class AniSkipInterval(
    @Json(name = "startTime") val startTime: Double,
    @Json(name = "endTime") val endTime: Double
)

// --- Anime-Skip API (GraphQL) ---

interface AnimeSkipApi {
    @POST("graphql")
    suspend fun query(
        @Header("X-Client-ID") clientId: String,
        @Body body: AnimeSkipRequest
    ): Response<AnimeSkipResponse>
}

@JsonClass(generateAdapter = true)
data class AnimeSkipRequest(
    @Json(name = "query") val query: String,
    @Json(name = "variables") val variables: Map<String, String> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class AnimeSkipResponse(
    @Json(name = "data") val data: AnimeSkipData? = null
)

@JsonClass(generateAdapter = true)
data class AnimeSkipData(
    @Json(name = "findShowsByExternalId") val findShowsByExternalId: List<AnimeSkipShow>? = null,
    @Json(name = "findEpisodesByShowId") val findEpisodesByShowId: List<AnimeSkipEpisode>? = null
)

@JsonClass(generateAdapter = true)
data class AnimeSkipShow(
    @Json(name = "id") val id: String
)

@JsonClass(generateAdapter = true)
data class AnimeSkipEpisode(
    @Json(name = "season") val season: String? = null,
    @Json(name = "number") val number: String? = null,
    @Json(name = "timestamps") val timestamps: List<AnimeSkipTimestamp>? = null
)

@JsonClass(generateAdapter = true)
data class AnimeSkipTimestamp(
    @Json(name = "at") val at: Double,
    @Json(name = "type") val type: AnimeSkipTimestampType
)

@JsonClass(generateAdapter = true)
data class AnimeSkipTimestampType(
    @Json(name = "name") val name: String
)
