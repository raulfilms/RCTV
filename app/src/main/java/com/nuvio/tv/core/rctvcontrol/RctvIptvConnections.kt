package com.nuvio.tv.core.rctvcontrol

/**
 * RCTV (owner): the live TV (IPTV) connections this TV's account has, as the website sets it for
 * each account (the TVs that can watch live TV at once); null when it hasn't said. Only shown in
 * the stop notes: a channel that stalls never opens a second connection (the stalled one is closed
 * first, on any account).
 */
object RctvIptvConnections {
    @Volatile
    var allowed: Int? = null
}
