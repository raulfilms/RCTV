package com.nuvio.tv.ui.screens.sports

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.local.SportsPreferencesDataStore
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * RCTV redesign (owner, 25 Dec 2026, team page "Notify Me": "Sí, avísame en la TV", "15 minutos
 * antes", "Botón Watch now"): the games of the teams this profile is told of show a notice at the
 * bottom of whatever is on, 15 minutes before they start and when they start, with Watch now. Only
 * while RCTV is open (Android TV doesn't let an app show over others).
 */
@Singleton
class TeamGameAlerts @Inject constructor(
    private val client: EspnSportsClient,
    private val preferences: SportsPreferencesDataStore
) {
    /** A notice: the game, and whether it's the one 15 minutes before (else: it's starting). */
    data class Alert(val event: SportsEvent, val beforeStart: Boolean)

    private val _alert = MutableStateFlow<Alert?>(null)
    val alert: StateFlow<Alert?> = _alert.asStateFlow()

    /** The notices already shown ("event id:15", "event id:0"), so each shows once. */
    private val shown = HashSet<String>()
    @Volatile private var games: List<SportsEvent> = emptyList()
    @Volatile private var started = false

    /** Starts watching (once, for the app's life). */
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch {
            var readAt = 0L
            var readFor = emptySet<String>()
            while (isActive) {
                val keys = preferences.notifyTeamKeys.value
                val now = System.currentTimeMillis()
                if (keys.isEmpty()) {
                    games = emptyList()
                    readFor = keys
                } else if (keys != readFor || now - readAt >= READ_EVERY_MS) {
                    games = withContext(Dispatchers.IO) { gamesOf(keys, now) }
                    readAt = now
                    readFor = keys
                }
                check(now)
                delay(TICK_MS)
            }
        }
    }

    private suspend fun gamesOf(keys: Set<String>, now: Long): List<SportsEvent> {
        val out = LinkedHashMap<String, SportsEvent>()
        for (key in keys) {
            val leagueId = key.substringBeforeLast('/', "")
            val teamId = key.substringAfterLast('/')
            val feed = EspnSportsClient.feedForLeagueId(leagueId) ?: continue
            val label = EspnSportsClient.TEAMS_FILTERS.firstOrNull { it.id == leagueId }?.label ?: feed.sportLabel
            val schedule = runCatching { client.fetchTeamSchedule(feed, teamId, label) }.getOrDefault(emptyList())
            schedule.map { it.event }
                .filter { event -> event.startTimeMs?.let { it in (now - START_WINDOW_MS)..(now + AHEAD_MS) } == true }
                .forEach { out.putIfAbsent(it.id, it) }
        }
        return out.values.toList()
    }

    private fun check(now: Long) {
        if (_alert.value != null) return
        for (event in games) {
            val start = event.startTimeMs ?: continue
            val before = "${event.id}:15"
            val atStart = "${event.id}:0"
            if (now >= start && now < start + START_WINDOW_MS && atStart !in shown) {
                shown += atStart
                shown += before
                _alert.value = Alert(event, beforeStart = false)
                return
            }
            if (now >= start - BEFORE_MS && now < start - BEFORE_MS + START_WINDOW_MS && before !in shown) {
                shown += before
                _alert.value = Alert(event, beforeStart = true)
                return
            }
        }
    }

    fun dismiss() {
        _alert.value = null
    }

    /**
     * The remote while a notice shows (from the app's root, before the screen gets it): OK is Watch
     * now, Back closes it; everything else goes on to the screen (nothing loses its focus).
     */
    fun handleKey(event: androidx.compose.ui.input.key.KeyEvent, onWatch: (SportsEvent) -> Unit): Boolean {
        val shown = _alert.value ?: return false
        val key = event.key
        val ok = key == androidx.compose.ui.input.key.Key.DirectionCenter || key == androidx.compose.ui.input.key.Key.Enter ||
            key == androidx.compose.ui.input.key.Key.NumPadEnter
        val back = key == androidx.compose.ui.input.key.Key.Back
        if (!ok && !back) return false
        if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) {
            dismiss()
            if (ok) onWatch(shown.event)
        }
        return true
    }

    companion object {
        /** A team's key for its notices: its league always ("soccer:eng.1/359"). */
        fun keyOf(leagueId: String, teamId: String): String = "$leagueId/$teamId"

        private const val TICK_MS = 20_000L
        private const val READ_EVERY_MS = 60L * 60_000L
        private const val AHEAD_MS = 26L * 60L * 60_000L
        private const val BEFORE_MS = 15L * 60_000L
        private const val START_WINDOW_MS = 5L * 60_000L
        /** How long a notice stays when nobody presses anything. */
        const val SHOWN_MS = 15_000L
    }
}

/**
 * The notice at the bottom: the two teams' logos, "Astros vs. Mets starts in 15 min" (or "is
 * starting"), and Watch now: OK on the remote is Watch now, Back or a few seconds close it
 * ([TeamGameAlerts.handleKey]); the screen behind keeps its focus.
 */
@Composable
fun TeamGameAlertBanner(alerts: TeamGameAlerts) {
    val alert by alerts.alert.collectAsState()
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = alert != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            val shown = alert ?: return@AnimatedVisibility
            LaunchedEffect(shown) {
                delay(TeamGameAlerts.SHOWN_MS)
                alerts.dismiss()
            }
            val event = shown.event
            val matchup = stringResource(R.string.rctv_team_card_matchup, shortTeamName(event.awayTeamName), shortTeamName(event.homeTeamName))
            Row(
                modifier = Modifier
                    .padding(bottom = 34.dp)
                    .widthIn(max = 640.dp)
                    .background(RctvDesign.Midnight.copy(alpha = 0.96f), RoundedCornerShape(12.dp))
                    .border(1.dp, RctvDesign.GlassBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(event.awayTeamBadgeUrl, event.homeTeamBadgeUrl).forEach { logo ->
                    if (!logo.isNullOrBlank()) {
                        AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(36.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(
                            if (shown.beforeStart) R.string.rctv_team_alert_soon else R.string.rctv_team_alert_now,
                            matchup
                        ),
                        color = Color.White,
                        fontFamily = RctvDesign.TitleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    event.leagueName?.takeIf { it.isNotBlank() }?.let { league ->
                        Text(text = league, color = RctvDesign.TextMuted, fontFamily = RctvDesign.BodyFont, fontSize = 12.sp, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                // Watch now, lit as the remote's OK (the screen behind keeps its focus).
                val shape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .rctvGlowBox(shape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp).height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.rctv_team_alert_watch),
                            color = Color.White,
                            fontFamily = RctvDesign.BodyFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.rctvGlowBox(shape: RoundedCornerShape): Modifier = this
    .rctvGlow(true, 8.dp)
    .background(RctvDesign.Royal, shape)
    .border(1.5.dp, RctvDesign.RoyalLight, shape)

/** "Astros" from "Houston Astros" (the last word; "Red Sox", "Blue Jays", "White Sox": the last two). */
internal fun shortTeamName(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size <= 1) return name.trim()
    val lastTwo = words.takeLast(2).joinToString(" ")
    return if (lastTwo in TWO_WORD_NAMES) lastTwo else words.last()
}

private val TWO_WORD_NAMES = setOf(
    "Red Sox", "White Sox", "Blue Jays", "Trail Blazers", "Maple Leafs", "Red Wings", "Blue Jackets",
    "Golden Knights", "Golden State", "Red Bulls"
)
