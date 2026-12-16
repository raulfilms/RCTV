package com.nuvio.tv.data.sports

import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus

/**
 * RCTV (owner: "una notificación arriba cuando faltan 10 minutos para un juego, 5 minutos y 2
 * minutos… juegos que está en la librería de la persona… cuando quede 2 minutos te dice watch… y un
 * signo de cerrar"): the moments a game of a team in the profile's Library is reminded of.
 */
enum class ReminderStage(val minutes: Int) {
    TEN(10),
    FIVE(5),

    /** The last one: Watch (selected) and close. */
    TWO(2)
}

/** A reminder showing: the game, how far it is, and whether it offers Watch. */
data class GameReminder(
    val game: SportsEvent,
    val stage: ReminderStage,
    /** Minutes to its start ("begins in 4 minutes"); 0: starting now. */
    val minutesLeft: Int
) {
    val canWatch: Boolean get() = stage == ReminderStage.TWO
    val key: String get() = "${GameReminderRules.gameNumber(game.id)}:${stage.name}"
}

object GameReminderRules {
    private const val MINUTE_MS = 60_000L

    /** Games starting within this are kept (the schedules are read again every hour). */
    const val HORIZON_MS = 26L * 60 * MINUTE_MS

    /** A game this close to its start has its time checked again (it can move). */
    const val VERIFY_BEFORE_MS = 20L * MINUTE_MS

    /** The reminder with Watch stays this long after the start, unless closed. */
    const val WATCH_AFTER_START_MS = MINUTE_MS

    /** The 10 and 5 minutes reminders go away by themselves after this. */
    const val NOTICE_SHOWN_MS = 10_000L

    /**
     * The stage a game is at, [leftMs] before its start: the last one reached (10, 5, 2 minutes);
     * null when it's more than 10 minutes away or the Watch one is over.
     */
    fun stageAt(leftMs: Long): ReminderStage? = when {
        leftMs < -WATCH_AFTER_START_MS -> null
        leftMs <= ReminderStage.TWO.minutes * MINUTE_MS -> ReminderStage.TWO
        leftMs <= ReminderStage.FIVE.minutes * MINUTE_MS -> ReminderStage.FIVE
        leftMs <= ReminderStage.TEN.minutes * MINUTE_MS -> ReminderStage.TEN
        else -> null
    }

    /** The minutes said, rounded up ("begins in 4 minutes" at 3:20); 0 once it's started. */
    fun minutesLeft(leftMs: Long): Int = if (leftMs <= 0L) 0 else ((leftMs + MINUTE_MS - 1) / MINUTE_MS).toInt()

    /**
     * A game to remind of: not started nor over, with its time set (not "TBA"/"TBD"), starting
     * within [HORIZON_MS] (or started a moment ago, for the Watch one).
     */
    fun remindable(game: SportsEvent, now: Long): Boolean {
        if (game.status != SportsEventStatus.UPCOMING) return false
        val detail = game.statusDetail.orEmpty().trim()
        if (detail.equals("TBA", ignoreCase = true) || detail.contains("TBD", ignoreCase = true) ||
            detail.contains("postponed", ignoreCase = true) || detail.contains("canceled", ignoreCase = true) ||
            detail.contains("cancelled", ignoreCase = true)
        ) return false
        val start = game.startTimeMs ?: return false
        return start - now in -WATCH_AFTER_START_MS..HORIZON_MS
    }

    /** The reminder due now for [game], or null; [shown]: the reminders already shown (their keys). */
    fun due(game: SportsEvent, now: Long, shown: Set<String>): GameReminder? {
        val start = game.startTimeMs ?: return null
        val left = start - now
        val stage = stageAt(left) ?: return null
        val reminder = GameReminder(game, stage, minutesLeft(left))
        return reminder.takeUnless { it.key in shown }
    }

    /** ESPN's number for a game, whatever league path its id came with ("espn:soccer:uefa.champions:123" → 123). */
    fun gameNumber(id: String): String = id.substringAfterLast(':')

    /** The same game ([a] from a team's schedule, [b] from anywhere else). */
    fun sameGame(a: String?, b: String?): Boolean =
        a != null && b != null && gameNumber(a) == gameNumber(b)
}
