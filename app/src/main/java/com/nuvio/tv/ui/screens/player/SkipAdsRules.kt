package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.DvrAdBreak
import com.nuvio.tv.data.repository.SkipInterval

/**
 * RCTV Skip Ads (owner: "cada cosa grabada… una función que se llama Skip Ads… automático o
 * manual… solamente cuando está grabado ya completo"): a finished recording's ad breaks as the
 * player's skip times. They show the player's Skip button ("Skip Ad") while each break plays; in
 * Automatic, a break is skipped by itself as it starts, and "Ad skipped · Go back" shows for
 * [GO_BACK_SEC] from where it landed (in case it took a piece of the show).
 */
internal object SkipAdsRules {
    const val TYPE_AD = "ad"
    const val TYPE_GO_BACK = "ad-back"
    /**
     * RCTV (owner, 22 Dec: "que el botón de Skip Ad siempre se quede prendido ahí… para yo darle Skip
     * Ad cuando sea"): the button between the found breaks too, all through a recording.
     */
    const val TYPE_AD_ANYTIME = "ad-anytime"
    const val PROVIDER = "rctv-dvr"
    const val GO_BACK_SEC = 8.0
    /** Two breaks with less than this of the show between them are one (a promo, a missed spot). */
    const val JOIN_GAP_SEC = 75.0
    /** Skip Ad outside a found break: to the next break's end when it starts this soon... */
    const val NEXT_BREAK_WITHIN_SEC = 90.0
    /** ...else this far ahead (one ad; pressed again, the next one). */
    const val ANYTIME_STEP_SEC = 30.0

    /** The always-on Skip Ad (one object: the button isn't redrawn as the recording plays). */
    val ANYTIME = SkipInterval(startTime = 0.0, endTime = 0.0, type = TYPE_AD_ANYTIME, provider = PROVIDER)

    /** The breaks as skip times, those with less than [JOIN_GAP_SEC] of the show between them joined. */
    fun intervals(breaks: List<DvrAdBreak>): List<SkipInterval> {
        val joined = ArrayList<SkipInterval>()
        for (b in breaks.sortedBy { it.startSec }) {
            val last = joined.lastOrNull()
            if (last != null && b.startSec - last.endTime < JOIN_GAP_SEC) {
                joined[joined.lastIndex] = last.copy(endTime = maxOf(last.endTime, b.endSec))
            } else {
                joined += SkipInterval(startTime = b.startSec, endTime = b.endSec, type = TYPE_AD, provider = PROVIDER)
            }
        }
        return joined
    }

    fun isAnytime(interval: SkipInterval): Boolean = interval.type == TYPE_AD_ANYTIME

    /**
     * Where the always-on Skip Ad lands from [positionSec]: a found break's end when inside one or
     * when one starts within [NEXT_BREAK_WITHIN_SEC]; else [ANYTIME_STEP_SEC] ahead.
     */
    fun anytimeTarget(positionSec: Double, ads: List<SkipInterval>): Double {
        val breaks = ads.filter { isAd(it) }.sortedBy { it.startTime }
        breaks.firstOrNull { positionSec >= it.startTime && positionSec < it.endTime }?.let { return it.endTime }
        breaks.firstOrNull { it.startTime > positionSec && it.startTime - positionSec <= NEXT_BREAK_WITHIN_SEC }
            ?.let { return it.endTime }
        return positionSec + ANYTIME_STEP_SEC
    }

    /** The player's skip times for a recording: its breaks, then the go-back chip (an ad over it comes first). */
    fun withGoBack(breaks: List<DvrAdBreak>, goBack: SkipInterval?): List<SkipInterval> =
        intervals(breaks) + listOfNotNull(goBack)

    /** After [ad] was skipped by itself: the chip, from where it landed. */
    fun goBackAfter(ad: SkipInterval): SkipInterval =
        SkipInterval(startTime = ad.endTime, endTime = ad.endTime + GO_BACK_SEC, type = TYPE_GO_BACK, provider = PROVIDER)

    fun isAd(interval: SkipInterval): Boolean = interval.type == TYPE_AD
    fun isGoBack(interval: SkipInterval): Boolean = interval.type == TYPE_GO_BACK

    /**
     * Whether [active] is skipped by itself now: an ad break in Automatic, once it has started, and
     * not one already skipped (going back to watch it, or rewinding into it, leaves it alone).
     */
    fun skipsByItself(active: SkipInterval, automatic: Boolean, alreadySkipped: Boolean, positionMs: Long): Boolean =
        automatic && isAd(active) && !alreadySkipped && positionMs / 1000.0 >= active.startTime
}
