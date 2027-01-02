package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.MetaDto
import com.nuvio.tv.data.remote.dto.MetaResponseDto
import com.nuvio.tv.data.remote.dto.VideoDto
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonResource
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.repository.AddonRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * RCTV (owner, Jan 2 2027): the movie "A Few Good Men" (TMDB movie 881) came with the episodes of a
 * soap (TMDB series 881): a server answered for the series. Such an answer is never used.
 */
class MetaRepositoryTitleKindTest {

    private val movie = "tmdb:881"
    private val wrong = "https://wrong.example"
    private val right = "https://right.example"

    @Test
    fun `a show's answer for a movie is refused and the next server is asked`() = runTest {
        val api = api(wrong to soap(), right to film())
        val repository = repository(api, addon(wrong), addon(right))

        assertEquals("A Few Good Men", name(repository.getMetaFromAllAddons("movie", movie).last()))
        // Not kept either.
        assertEquals("A Few Good Men", name(repository.getMetaFromAllAddons("movie", movie).last()))
    }

    @Test
    fun `with only the wrong answer there is none, and the page goes to TMDB's own movie`() = runTest {
        val repository = repository(api(wrong to soap()), addon(wrong))

        val all = repository.getMetaFromAllAddons("movie", movie).last()
        assertTrue(all is NetworkResult.Error)
        assertEquals(NetworkResult.META_NOT_FOUND_CODE, (all as NetworkResult.Error).code)
        assertTrue(repository.getMeta(wrong, "movie", movie).last() is NetworkResult.Error)
        assertTrue(repository.getMetaFromPrimaryAddon("movie", movie).last() is NetworkResult.Error)
    }

    @Test
    fun `episodes give a show away even when it says it's a movie`() = runTest {
        val repository = repository(api(wrong to soap().copy(type = "movie"), right to film()), addon(wrong), addon(right))

        assertEquals("A Few Good Men", name(repository.getMetaFromAllAddons("movie", movie).last()))
    }

    @Test
    fun `the series with the same number still opens with its episodes`() = runTest {
        val repository = repository(api(wrong to film(), right to soap()), addon(wrong), addon(right))

        val answer = repository.getMetaFromAllAddons("series", movie).last() as NetworkResult.Success<Meta>
        assertEquals("Soap", answer.data.name)
        assertEquals(3, answer.data.videos.size)
    }

    @Test
    fun `by its IMDb id, a show is refused only when TMDB knows that id as a movie`() = runTest {
        val known = mockk<TmdbService> { coEvery { imdbToTmdb("tt0104257", "movie") } returns 881 }
        val refused = repository(api(wrong to soap()), addon(wrong), tmdb = known)
        assertTrue(refused.getMetaFromAllAddons("movie", "tt0104257").last() is NetworkResult.Error)

        // A show some list calls a movie: it opens as before.
        val unknown = mockk<TmdbService> { coEvery { imdbToTmdb(any(), any()) } returns null }
        val kept = repository(api(wrong to soap()), addon(wrong), tmdb = unknown)
        assertEquals("Soap", name(kept.getMetaFromAllAddons("movie", "tt0058796").last()))
    }

    @Test
    fun `a movie's own answer isn't checked with TMDB`() = runTest {
        val tmdb = mockk<TmdbService>()
        val repository = repository(api(right to film()), addon(right), tmdb = tmdb)

        assertEquals("A Few Good Men", name(repository.getMetaFromAllAddons("movie", "tt0104257").last()))
        coVerify(exactly = 0) { tmdb.imdbToTmdb(any(), any()) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun name(result: NetworkResult<Meta>): String = (result as NetworkResult.Success<Meta>).data.name

    private fun film() = MetaDto(id = "tt0104257", type = "movie", name = "A Few Good Men")

    private fun soap() = MetaDto(
        id = movie,
        type = "series",
        name = "Soap",
        videos = (1..3).map { VideoDto(id = "$movie:1:$it", name = "Episode $it", season = 1, episode = it) }
    )

    private fun api(vararg answers: Pair<String, MetaDto>): AddonApi = mockk<AddonApi>().also { api ->
        answers.forEach { (base, meta) ->
            coEvery { api.getMeta(match { it.startsWith(base) }) } returns Response.success(MetaResponseDto(meta = meta))
        }
    }

    private fun addon(base: String) = Addon(
        id = base,
        name = base,
        version = "1.0.0",
        description = null,
        logo = null,
        baseUrl = base,
        catalogs = emptyList(),
        types = listOf(ContentType.MOVIE, ContentType.SERIES),
        rawTypes = listOf("movie", "series"),
        resources = listOf(AddonResource(name = "meta", types = listOf("movie", "series"), idPrefixes = null)),
        idPrefixes = listOf("tt", "tmdb:")
    )

    private fun repository(api: AddonApi, vararg addons: Addon, tmdb: TmdbService? = null): MetaRepositoryImpl {
        val context = mockk<Context>(relaxed = true) {
            every { getString(any()) } returns "Episode"
            every { getString(any(), *anyVararg()) } returns "Not found"
        }
        val addonRepository = mockk<AddonRepository>(relaxed = true) {
            every { getInstalledAddons() } returns flowOf(addons.toList())
        }
        return MetaRepositoryImpl(context = context, api = api, addonRepository = addonRepository, tmdbService = tmdb)
    }
}
