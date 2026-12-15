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
    const val PROVIDER = "rctv-dvr"
    const val GO_BACK_SEC = 8.0

    fun intervals(breaks: List<DvrAdBreak>): List<SkipInterval> =
        breaks.map { SkipInterval(startTime = it.startSec, endTime = it.endSec, type = TYPE_AD, provider = PROVIDER) }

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
