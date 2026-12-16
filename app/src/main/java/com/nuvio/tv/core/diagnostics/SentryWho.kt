package com.nuvio.tv.core.diagnostics

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.rctvcontrol.RctvAccessManager
import io.sentry.Sentry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * RCTV (owner: "cuáles errores tuvieron hoy en todas las máquinas ... pasó esto en esta"): every
 * report this TV sends to Sentry (errors on screen, channel stops, crashes, bug reports) says whose
 * account it is, this TV's name and the profile watching, as the website names them:
 * tags `account`, `tv` and `profile`.
 */
object SentryWho {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var started = false

    fun start(access: RctvAccessManager, profiles: ProfileManager) {
        if (started) return
        started = true
        scope.launch {
            combine(access.state, profiles.activeProfileId, profiles.profiles) { state, _, _ ->
                val label = state.account?.label
                Triple(
                    label?.accountName?.trim()?.takeIf { it.isNotEmpty() },
                    label?.deviceName?.trim()?.takeIf { it.isNotEmpty() },
                    profiles.activeProfile?.name?.trim()?.takeIf { it.isNotEmpty() }
                )
            }.distinctUntilChanged().collect { (account, tv, profile) ->
                runCatching {
                    Sentry.configureScope { s ->
                        if (account != null) s.setTag("account", account.take(200)) else s.removeTag("account")
                        if (tv != null) s.setTag("tv", tv.take(100)) else s.removeTag("tv")
                        if (profile != null) s.setTag("profile", profile.take(40)) else s.removeTag("profile")
                    }
                }
            }
        }
    }
}
