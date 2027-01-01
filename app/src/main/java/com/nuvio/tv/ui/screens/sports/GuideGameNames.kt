package com.nuvio.tv.ui.screens.sports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nuvio.tv.data.sports.GuideMatchup
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.GameTitle
import com.nuvio.tv.domain.model.LiveCatchUpProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.screens.livetv.cleanProgramTitle
import com.nuvio.tv.ui.screens.player.LiveGameFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * RCTV (owner, 1 Jan 2027: "cada juego de cada equipo y deporte… en Recorded y en el Home, en el
 * Guide, en todos lados… no importa dónde se grabe"): what the guide calls "NBA Basketball" (or the
 * channel's own name for it) shown as the game it is, by its two teams: "Los Angeles Lakers at New
 * Orleans Pelicans". Only the name on the screen: the guide's program stays as it came (what's
 * matched, recorded and played by it doesn't change).
 *
 * The games are the ones the app already has (Search's, from yesterday to a week ahead): nothing
 * more is asked to ESPN. Worked out off the main thread, once per program.
 */
object GuideGameNames {

    private class Found(val version: Int, val name: String?)

    @Volatile private var games: List<SportsEvent> = emptyList()
    private val _version = MutableStateFlow(0)
    /** Changes when there are other games to find a program among. */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** The latest programs' names (null: not a game, or not known which). */
    private val found = object : LinkedHashMap<String, Found>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Found>?): Boolean = size > KEPT
    }

    /** The games the app has now. */
    fun learn(all: List<SportsEvent>) {
        val teamGames = all.filter { it.startTimeMs != null && GameTitle.isTeamGame(it) }
        val before = games
        if (teamGames.size == before.size && teamGames.indices.all {
                teamGames[it].id == before[it].id && teamGames[it].startTimeMs == before[it].startTimeMs
            }
        ) return
        games = teamGames
        _version.value += 1
    }

    /** The name already worked out for [program]; null when it's not a game (or not looked at yet). */
    fun known(program: EpgProgram?): String? =
        program?.let { synchronized(found) { found[keyOf(it)]?.name } }

    /** The game [program] is, by its two teams; null when it isn't one, or it can't be told which. */
    suspend fun nameOf(program: EpgProgram, channel: LiveTvChannel?): String? {
        if (!mayBeGame(program)) return null
        val key = keyOf(program)
        val now = _version.value
        synchronized(found) { found[key] }?.takeIf { it.version == now }?.let { return it.name }
        return withContext(Dispatchers.Default) {
            val name = runCatching { work(program, channel, games) }.getOrNull()
            synchronized(found) {
                // A name found before stays (the games being loaded again don't take it away).
                val kept = name ?: found[key]?.name
                found[key] = Found(now, kept)
                kept
            }
        }
    }

    private fun keyOf(program: EpgProgram): String = "${program.channelId}|${program.startMs}|${program.title}|${program.subtitle.orEmpty()}"

    /** A quick look (on the screen's thread): its words or its categories say a sport, or two sides. */
    fun mayBeGame(program: EpgProgram): Boolean {
        fun says(text: String?) = text != null && QUICK_WORDS.any { text.contains(it, ignoreCase = true) }
        return says(program.category) || program.categories.any { says(it) } || says(program.title) || says(program.subtitle)
    }

    internal fun work(program: EpgProgram, channel: LiveTvChannel?, games: List<SportsEvent>): String? {
        // The game ESPN has at that time whose teams the program names (as Sports finds its channels).
        val near = games.filter { game ->
            val start = game.startTimeMs ?: return@filter false
            start < program.endMs && start > program.startMs - AROUND_MS
        }
        near.map { it to SportsGameChannels.scoreFor(program, it) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.let { return GameTitle.of(it.first) }
        val about = (program.categories + listOfNotNull(program.category, channel?.name)).joinToString(" ")
        GuideMatchup.of(program.title, program.subtitle, about)?.let { return it }
        // Only "NBA Basketball": the one game its channel has then, when it's only one.
        if (channel == null) return null
        return near.filter { game ->
            abs(program.startMs - (game.startTimeMs ?: 0L)) <= SAME_SLOT_MS &&
                SportsGameChannels.saysLeagueGame(program, game) &&
                SportsGameChannels.byNetwork(listOf(channel), LiveGameFinder.networksOf(game), false, game) != null
        }.singleOrNull()?.let { GameTitle.of(it) }
    }

    private const val KEPT = 1_024
    /** A program can start this long after its game did (the rest of it, on another program). */
    private const val AROUND_MS = 4L * 60 * 60 * 1000
    private const val SAME_SLOT_MS = 45L * 60 * 1000

    private val QUICK_WORDS = listOf(
        "sport", "deport", "football", "futbol", "fútbol", "soccer", "basket", "baloncesto", "baseball", "beisbol",
        "béisbol", "hockey", "nba", "nfl", "mlb", "nhl", "ncaa", "mls", "liga", "league", "copa", " vs", " @ "
    )
}

/**
 * [program]'s name for the screen: the game it is by its two teams ([GuideGameNames]), else its own
 * (without the guide's marks). "" when there's no program.
 */
@Composable
fun rememberProgramName(program: EpgProgram?, channel: LiveTvChannel?): String {
    if (program == null) return ""
    val game = rememberGameName(program, channel)
    val own = remember(program.title) { cleanProgramTitle(program.title) }
    return game ?: own
}

/** The same, for a show the provider recorded (its catch-up). */
@Composable
fun rememberGameName(program: LiveCatchUpProgram, channel: LiveTvChannel?): String? {
    val asProgram = remember(channel?.id, program.startMs, program.title) {
        EpgProgram(
            channelId = channel?.let { it.epgChannelId ?: it.id }.orEmpty(),
            title = program.title, description = program.description,
            startMs = program.startMs, endMs = program.endMs
        )
    }
    return rememberGameName(asProgram, channel)
}

/** The game [program] is, by its two teams; null while it's looked for, or when it isn't one. */
@Composable
fun rememberGameName(program: EpgProgram?, channel: LiveTvChannel?): String? {
    if (program == null) return null
    val mayBe = remember(program.title, program.subtitle, program.startMs) { GuideGameNames.mayBeGame(program) }
    if (!mayBe) return null
    val version by GuideGameNames.version.collectAsState()
    var name by remember(program.channelId, program.startMs, program.title, program.subtitle) {
        mutableStateOf(GuideGameNames.known(program))
    }
    LaunchedEffect(program.channelId, program.startMs, program.title, program.subtitle, version) {
        name = GuideGameNames.nameOf(program, channel)
    }
    return name
}
