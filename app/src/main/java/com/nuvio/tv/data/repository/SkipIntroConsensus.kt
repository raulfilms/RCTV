package com.nuvio.tv.data.repository

/**
 * RCTV (owner: "el skip intro me falló en Young Sheldon… me sale skip intro llegando ya al intro, y
 * cuando le doy… me corta"). IntroDB's Young Sheldon times are another release's, about 6 s later
 * than his file (S3E9: IntroDB 111–128 s; TheIntroDB 104.8–121.1 s and SkipDB 105.8–121.2 s): the
 * button showed once the intro was already on and the skip landed 6 s into the episode.
 *
 * The intro's times are now asked of three sources (TheIntroDB, what Nuvio uses; SkipDB, matched to
 * the file's length; IntroDB) and the ones that agree win: the times within [AGREE_SEC] of each
 * other, at the start and at the end, are a group; the largest group's times are used (a tie goes to
 * the group of the source listed first). From it the start is the median (with three) or the
 * earliest; the end is always the earliest, so a skip never lands in the episode. One source alone
 * is used as it is.
 */
internal object SkipIntroConsensus {

    /** Two sources' times for one intro that are this close (start and end) agree. */
    const val AGREE_SEC = 3.0

    /** The intro from [candidates] (in priority order); null when there's none. */
    fun pickIntro(candidates: List<SkipInterval>): SkipInterval? {
        val valid = candidates.filter {
            it.startTime.isFinite() && it.endTime.isFinite() && it.startTime >= 0.0 && it.endTime > it.startTime
        }
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first()
        var best: List<SkipInterval> = emptyList()
        for (anchor in valid) {
            val group = valid.filter { agree(anchor, it) }
            if (group.size > best.size) best = group
        }
        if (best.size <= 1) return valid.first()
        val starts = best.map { it.startTime }.sorted()
        val start = if (best.size >= 3) starts[starts.size / 2] else starts.first()
        val end = best.minOf { it.endTime }
        if (end <= start) return best.first()
        return SkipInterval(
            startTime = start,
            endTime = end,
            type = best.first().type,
            provider = best.joinToString("+") { it.provider }
        )
    }

    private fun agree(a: SkipInterval, b: SkipInterval): Boolean =
        kotlin.math.abs(a.startTime - b.startTime) <= AGREE_SEC &&
            kotlin.math.abs(a.endTime - b.endTime) <= AGREE_SEC
}
