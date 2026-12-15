package com.nuvio.tv.data.dvr

/**
 * RCTV Skip Ads (owner): each finished recording's ad breaks, as the account's list last said
 * ([CloudDvr] keeps it current, every few minutes). The recordings' player reads them by the
 * recording's id: a break found while it plays shows up there too.
 */
object DvrAdBreaks {
    @Volatile
    private var byId: Map<String, List<DvrAdBreak>> = emptyMap()

    fun update(recordings: List<DvrRecording>) {
        byId = recordings.filter { it.adBreaks.isNotEmpty() }.associate { it.id to it.adBreaks }
    }

    fun clear() {
        byId = emptyMap()
    }

    fun of(recordingId: String): List<DvrAdBreak> = byId[recordingId].orEmpty()
}
