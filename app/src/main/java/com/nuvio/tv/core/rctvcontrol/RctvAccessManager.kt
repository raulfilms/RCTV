package com.nuvio.tv.core.rctvcontrol

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.security.LocalSecrets
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What the app shows: the activation code page, or the app with its plan's menus. */
data class RctvAccessState(
    /** No code entered on this TV yet (or the website disconnected it): the code page shows. */
    val needsActivation: Boolean,
    val plan: RctvPlan,
    val account: RctvAccount? = null,
    /**
     * RCTV (owner, redesign 25 Dec 2026): activated, but "Remember my code on this device" is off and
     * the app opened again: the code page shows until the code is typed (everything else stays).
     */
    val locked: Boolean = false
)

/**
 * RCTV Control: this TV's account on the owner's website. The TV activates once with the account's
 * 8-character code; then, while the app is open, it asks for its plan (on opening and every 5
 * minutes, or when a trial ends). Without a connection the last plan it got stays.
 *
 * The device token is kept sealed with the Android Keystore ([LocalSecrets]), sent only to the
 * website's address over HTTPS (never on a redirect) and never logged.
 */
@Singleton
class RctvAccessManager @Inject constructor(
    @ApplicationContext private val context: Context,
    okHttpClient: OkHttpClient,
    /** The account's services, profiles' links and public files (kept sealed on the TV). */
    private val managed: RctvManagedServices,
    /** RCTV (owner): each account's things are its own; a TV joining an account starts clean. */
    private val dataGuard: RctvAccountDataGuard
) {
    private val baseUrl: String? = BuildConfig.RCTV_CONTROL_URL.trim().trimEnd('/')
        .takeIf { it.startsWith("https://") }

    /** False when this build has no website address: the TV works as before (Full, no code). */
    val isEnabled: Boolean get() = baseUrl != null

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * RCTV (owner, redesign 25 Dec 2026: "Remember my code on this device", unticked: "pide el código
     * siempre"): the code page shows each time the app opens. The same code opens the account as it
     * was (nothing cleared, no new TV on the website): it's compared here with a salted hash of it,
     * sealed with the Android Keystore ([LocalSecrets]); the code itself is never kept nor logged.
     */
    @Volatile
    private var locked: Boolean = prefs.contains(KEY_TOKEN) && !prefs.getBoolean(KEY_REMEMBER_CODE, true)

    // Never follows a redirect: the device token only ever goes to the website's own address.
    // Nothing it answers is cached on disk (device-config also carries the account's services).
    private val client = okHttpClient.newBuilder()
        .cache(null)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private val checking = Mutex()

    /** For what must finish after a screen closes (telling the website playback stopped). */
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(stateNow())
    val state: StateFlow<RctvAccessState> = _state.asStateFlow()

    private val _remoteProfiles = MutableStateFlow<List<RctvRemoteProfile>?>(null)
    /**
     * The account's profiles as the website last sent them (the same on every TV); null until it
     * answers, or from a website without them.
     */
    val remoteProfiles: StateFlow<List<RctvRemoteProfile>?> = _remoteProfiles.asStateFlow()

    private val _cloudSlots = MutableStateFlow(readCloudSlots())

    /** RCTV (owner): just joined an account: "Who's watching?" first, to choose (and name) the profile. */
    val freshAccount: StateFlow<Boolean> get() = dataGuard.freshAccount

    /** The profile was chosen after joining the account. */
    fun freshAccountDone() = dataGuard.freshAccountDone()

    /**
     * RCTV (owner): the profiles (places 1 to 8) he let see the Library's Cloud on the website. Kept on
     * the TV (known at once when the app opens); empty without his yes: nobody sees Cloud then.
     */
    val cloudSlots: StateFlow<Set<Int>> = _cloudSlots.asStateFlow()

    private val _pinSlots = MutableStateFlow(readSlots(KEY_PIN_SLOTS))

    /**
     * RCTV (owner): the account's profiles (places 1 to 8) with a PIN, the same on every TV. Kept on
     * the TV, so a locked profile asks for its PIN from the moment the app opens.
     */
    val pinSlots: StateFlow<Set<Int>> = _pinSlots.asStateFlow()

    /** True while this TV is on an RCTV account: its profiles' PINs are kept there. */
    val keepsProfilePins: Boolean get() = !_state.value.needsActivation

    /**
     * The code page's Next: [rawCode] and whether this TV remembers it ([remember]). The account's own
     * code while the page shows only because "Remember my code" is off opens it again as it was
     * ([RctvActivation.Unlocked]); any other code activates the TV ([activate]).
     */
    suspend fun enter(rawCode: String, remember: Boolean): RctvActivation {
        val code = RctvCodes.normalize(rawCode)
        if (!RctvCodes.isValid(code)) return RctvActivation.WrongCode
        if (prefs.contains(KEY_TOKEN) && codeMatches(code)) {
            prefs.edit().putBoolean(KEY_REMEMBER_CODE, remember).apply()
            locked = false
            publish()
            return RctvActivation.Unlocked
        }
        val result = activate(code)
        if (result is RctvActivation.Activated) {
            prefs.edit()
                .putBoolean(KEY_REMEMBER_CODE, remember)
                .putString(KEY_CODE_CHECK, codeCheckOf(code))
                .apply()
            locked = false
            publish()
        }
        return result
    }

    /**
     * The app left the screen: with "Remember my code" off, the code page shows when it's back
     * (RCTV, owner: "cada vez que se abre la app pide el código otra vez").
     */
    fun lockIfNotRemembered() {
        if (locked || !prefs.contains(KEY_TOKEN) || prefs.getBoolean(KEY_REMEMBER_CODE, true)) return
        locked = true
        publish()
    }

    private fun codeCheckOf(code: String): String {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val plain = android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP) + ":" +
            android.util.Base64.encodeToString(codeDigest(salt, code), android.util.Base64.NO_WRAP)
        return LocalSecrets.seal(plain, CODE_CHECK_AAD)
    }

    private fun codeMatches(code: String): Boolean {
        val plain = LocalSecrets.open(prefs.getString(KEY_CODE_CHECK, null), CODE_CHECK_AAD) ?: return false
        val parts = plain.split(':', limit = 2)
        if (parts.size != 2) return false
        return runCatching {
            val salt = android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)
            val stored = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)
            java.security.MessageDigest.isEqual(stored, codeDigest(salt, code))
        }.getOrDefault(false)
    }

    private fun codeDigest(salt: ByteArray, code: String): ByteArray =
        java.security.MessageDigest.getInstance("SHA-256").run {
            update(salt)
            update(code.toByteArray(Charsets.UTF_8))
            digest()
        }

    /** Enters the account's code. On success the app opens with the account's plan. */
    suspend fun activate(rawCode: String): RctvActivation {
        val url = baseUrl ?: return RctvActivation.NoConnection
        val code = RctvCodes.normalize(rawCode)
        if (!RctvCodes.isValid(code)) return RctvActivation.WrongCode
        val result = withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("code", code)
                .put("device_name", deviceName())
                .put("app_version", BuildConfig.VERSION_NAME.take(40))
                .toString()
            val request = Request.Builder()
                .url("$url/activate")
                .post(body.toRequestBody(JSON))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    RctvControlParser.activation(response.code, response.body?.string())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Activation failed: ${e.javaClass.simpleName}")
                RctvActivation.NoConnection
            }
        }
        if (result is RctvActivation.Activated) {
            // RCTV (owner): this TV joins the account clean, before anything syncs: nothing it had
            // (another account's Library, Continue Watching, IMDb...) goes up to this account or
            // shows in it. The account's own things come down from the website next.
            dataGuard.startClean()
            savePinSlots(emptySet())
            saveToken(result.token)
            saveAccount(result.account)
            publish()
            // The plan's details (a trial, Master), the account's profiles and its services right
            // away. RCTV (owner: a TV just joined showed "Profile 1" and only later its profile):
            // this runs in the code page's work, which stops as the app goes on past that page, so
            // the website's answer was thrown away and the profiles came minutes later, on the
            // next look. Now it's always kept.
            withContext(NonCancellable) { check() }
        }
        return result
    }

    /**
     * Keeps the plan current while the app is open (run it from the screen's lifecycle): asks the
     * website now, then every few minutes, and again the moment a trial ends.
     */
    suspend fun keepCurrent() {
        while (true) {
            val seconds = check()
            delay(seconds * 1000L)
        }
    }

    /** Asks the website once; returns how many seconds to wait before asking again. */
    suspend fun check(): Long = checking.withLock {
        publish()
        val url = baseUrl ?: return@withLock RctvControlParser.DEFAULT_CHECK_SECONDS.toLong()
        val token = readToken() ?: return@withLock RctvControlParser.DEFAULT_CHECK_SECONDS.toLong()
        val outcome = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("$url/device-config")
                .header("Authorization", "Bearer $token")
                .post(JSONObject().put("app_version", BuildConfig.VERSION_NAME.take(40)).toString().toRequestBody(JSON))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 -> Outcome.Disconnected
                        response.isSuccessful -> RctvControlParser.deviceConfig(response.body?.string())
                            ?.let { Outcome.Got(it) } ?: Outcome.Failed
                        else -> Outcome.Failed
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Plan check failed: ${e.javaClass.simpleName}")
                Outcome.Failed
            }
        }
        noteCheck(
            when (outcome) {
                is Outcome.Got -> "ok"
                Outcome.Disconnected -> "disconnected by the website (401)"
                Outcome.Failed -> "failed (no answer or a broken one)"
            }
        )
        when (outcome) {
            is Outcome.Got -> {
                saveAccount(outcome.config.account)
                managed.save(outcome.config.services, outcome.config.publicUrls)
                outcome.config.profiles?.let { _remoteProfiles.value = it }
                saveCloudSlots(outcome.config.cloudSlots.orEmpty())
                outcome.config.pinSlots?.let(::savePinSlots)
                publish()
                nextWaitSeconds(outcome.config.checkEverySeconds.toLong(), outcome.config.account)
            }
            // The website disconnected this TV or turned the account off: the code page again.
            Outcome.Disconnected -> {
                forget()
                RctvControlParser.DEFAULT_CHECK_SECONDS.toLong()
            }
            // No connection: the last plan stays; asked again sooner.
            Outcome.Failed -> nextWaitSeconds(RETRY_SECONDS, readAccount())
        }
    }

    /** Forgets this TV's activation (the code page shows again) and everything of its account. */
    fun forget() {
        prefs.edit().clear().apply()
        locked = false
        RctvIptvConnections.allowed = null
        managed.clear()
        _remoteProfiles.value = null
        _cloudSlots.value = emptySet()
        _pinSlots.value = emptySet()
        publish()
    }

    private fun readCloudSlots(): Set<Int> = readSlots(KEY_CLOUD_SLOTS)

    private fun readSlots(key: String): Set<Int> =
        prefs.getString(key, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { slot -> slot in 1..8 } }
            ?.toSet()
            .orEmpty()

    private fun saveCloudSlots(slots: Set<Int>) {
        prefs.edit().putString(KEY_CLOUD_SLOTS, slots.sorted().joinToString(",")).apply()
        _cloudSlots.value = slots
    }

    private fun savePinSlots(slots: Set<Int>) {
        prefs.edit().putString(KEY_PIN_SLOTS, slots.sorted().joinToString(",")).apply()
        _pinSlots.value = slots
    }

    /**
     * RCTV (owner): opens a profile with a PIN (the account checks it; after 5 wrong tries it waits).
     * Unlocked and the seconds to wait; null when the account can't be asked.
     */
    suspend fun verifyProfilePin(slot: Int, pin: String): Pair<Boolean, Int>? {
        val answer = post("profiles", JSONObject().put("action", "pin_verify").put("slot", slot).put("pin", pin))
        if (answer?.first != 200) return null
        val json = answer.second?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        if (json.optString("status") != "ok") return null
        return json.optBoolean("unlocked", false) to json.optInt("retry_after_seconds", 0).coerceIn(0, 3600)
    }

    /** RCTV (owner): puts or changes a profile's PIN (with the current one, if it has one). */
    suspend fun setProfilePin(slot: Int, pin: String, currentPin: String?): RctvPinChange {
        val body = JSONObject().put("action", "pin_set").put("slot", slot).put("pin", pin)
        if (!currentPin.isNullOrBlank()) body.put("current_pin", currentPin)
        val change = pinChangeOf(post("profiles", body))
        if (change == RctvPinChange.DONE || change == RctvPinChange.CURRENT_REQUIRED) savePinSlots(_pinSlots.value + slot)
        return change
    }

    /** RCTV (owner): removes a profile's PIN (with the current one). */
    suspend fun clearProfilePin(slot: Int, currentPin: String?): RctvPinChange {
        if (currentPin.isNullOrBlank()) return RctvPinChange.CURRENT_REQUIRED
        val change = pinChangeOf(
            post("profiles", JSONObject().put("action", "pin_clear").put("slot", slot).put("current_pin", currentPin))
        )
        if (change == RctvPinChange.DONE) savePinSlots(_pinSlots.value - slot)
        return change
    }

    private fun pinChangeOf(answer: Pair<Int, String?>?): RctvPinChange {
        if (answer?.first != 200) return RctvPinChange.FAILED
        val status = answer.second?.let { runCatching { JSONObject(it).optString("status") }.getOrNull() }
        return when (status) {
            "ok" -> RctvPinChange.DONE
            "current_required" -> RctvPinChange.CURRENT_REQUIRED
            "wrong_current" -> RctvPinChange.WRONG_CURRENT
            "locked" -> RctvPinChange.LOCKED
            else -> RctvPinChange.FAILED
        }
    }

    /** Saves a profile of this TV on its account (made or changed here). */
    suspend fun upsertProfile(profile: RctvRemoteProfile): Boolean {
        val body = JSONObject()
            .put("action", "upsert")
            .put("slot", profile.slot)
            .put("name", profile.name)
            .put("color", profile.color)
            .put("avatar", profile.avatar ?: "default")
            .put("avatar_url", profile.avatarUrl ?: JSONObject.NULL)
            .put("is_kids", profile.isKids)
        return post("profiles", body)?.first == 200
    }

    /** Deletes a profile deleted on this TV from its account (never the main one). */
    suspend fun removeProfile(slot: Int): Boolean {
        if (slot == RctvProfileSyncPlanner.MAIN_SLOT) return false
        return post("profiles", JSONObject().put("action", "remove").put("slot", slot))?.first == 200
    }

    /**
     * Something starts playing: live TV ("iptv") or a movie or episode ("vod"). The website says
     * whether this account has room for it. When it can't be asked (no connection, not activated),
     * it plays.
     */
    /**
     * True while this TV's profiles keep their library, watched titles and progress in its RCTV
     * account (every TV of the account shares them) instead of Nuvio's cloud.
     */
    val watchSyncActive: Boolean
        get() = isEnabled && !_state.value.needsActivation && readToken() != null

    /**
     * A library, watched or progress sync call ([rpc], the same as Nuvio's) for this TV's account:
     * the answer's JSON ("null" when it has none). Throws when the website can't be reached or says no.
     */
    suspend fun watchSync(rpc: String, paramsJson: String): String {
        val body = JSONObject().put("rpc", rpc).put("params", JSONObject(paramsJson))
        val (status, text) = post("watch-sync", body) ?: throw java.io.IOException("RCTV Control unavailable")
        if (status != 200) throw java.io.IOException("RCTV Control watch-sync $status")
        val answer = runCatching { JSONObject(text.orEmpty()) }.getOrNull()
            ?: throw java.io.IOException("RCTV Control watch-sync: unreadable answer")
        return if (!answer.has("data") || answer.isNull("data")) "null" else answer.get("data").toString()
    }

    /**
     * RCTV (owner): profile [slot]'s favorites kept with the account (profile-prefs on the website):
     * the saved copy (null: none yet) and its version; null when the website didn't answer.
     */
    suspend fun profilePrefs(slot: Int): Pair<JSONObject?, Long>? {
        val (status, text) = post("profile-prefs", JSONObject().put("action", "get").put("slot", slot)) ?: return null
        if (status != 200) return null
        val answer = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return null
        return answer.optJSONObject("data") to answer.optLong("version", 0L)
    }

    /** Saves profile [slot]'s favorites with the account: the new version, or null when it couldn't. */
    suspend fun saveProfilePrefs(slot: Int, data: JSONObject): Long? {
        val body = JSONObject().put("action", "put").put("slot", slot).put("data", data)
        val (status, text) = post("profile-prefs", body) ?: return null
        if (status != 200) return null
        return runCatching { JSONObject(text.orEmpty()).getLong("version") }.getOrNull()
    }

    suspend fun startPlayback(kind: String, title: String): RctvPlaybackStart {
        val body = JSONObject().put("action", "start").put("kind", kind).put("title", title.take(200))
        // RCTV (owner: "que todas las TVs aprendan juntas"): what this TV's live channel versions did,
        // and what the account's other TVs saw (with the call it already makes: none of its own).
        val shared = if (kind == "iptv") withVersions(body) else false
        val answer = post("playback", body)
        if (shared) shareAnswered(answer)
        val (status, text) = answer ?: return RctvPlaybackStart.Unchecked
        val start = RctvControlParser.playbackStart(status, text)
        if (start is RctvPlaybackStart.Allowed) openSessions.add(start.sessionId)
        return start
    }

    /**
     * RCTV (owner, 29 Dec 2026): a channel that failed on the Main goes on in the Backup of profile
     * [slot]; the website ends this TV's Main there (never two) and counts the TVs on that Backup user.
     */
    suspend fun startBackupPlayback(slot: Int, title: String): RctvPlaybackStart {
        val body = JSONObject().put("action", "start").put("kind", "iptv_backup").put("slot", slot).put("title", title.take(200))
        val (status, text) = post("playback", body) ?: return RctvPlaybackStart.Unchecked
        val start = RctvControlParser.playbackStart(status, text)
        if (start is RctvPlaybackStart.Allowed) openSessions.add(start.sessionId)
        return start
    }

    /** Puts [com.nuvio.tv.ui.screens.livetv.LiveVersionShare]'s part in [body]; true when there was one. */
    private fun withVersions(body: JSONObject): Boolean {
        val versions = runCatching { com.nuvio.tv.ui.screens.livetv.LiveVersionShare.outgoing() }.getOrNull() ?: return false
        body.put("versions", versions)
        return true
    }

    /** The website's "versions" in [answer] (null: no answer, or it had none: what was sent goes next time). */
    private fun shareAnswered(answer: Pair<Int, String?>?) {
        val versions = answer?.takeIf { it.first == 200 }?.second
            ?.let { text -> runCatching { JSONObject(text).optJSONObject("versions") }.getOrNull() }
        runCatching { com.nuvio.tv.ui.screens.livetv.LiveVersionShare.answered(versions) }
    }

    /**
     * RCTV (owner: "no puede volver a pasar", Julio's TV upstairs counted as watching while it was
     * off): what this TV told the website it's watching, so all of it can be let go at once.
     */
    private val openSessions: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** This TV is counted as watching (live TV or a movie) right now. */
    fun isWatching(): Boolean = openSessions.isNotEmpty()

    /**
     * RCTV (owner): the app left the screen (Home, the TV or the box off, asleep): every playback
     * this TV holds with the account is let go now (live TV and movies), so another TV can watch.
     * Each one this TV knows, then the website ends any other still open for this TV.
     */
    fun releaseAllPlayback() {
        val known = openSessions.toList()
        openSessions.clear()
        backgroundScope.launch {
            known.forEach { id -> runCatching { post("playback", JSONObject().put("action", "stop").put("session_id", id)) } }
            runCatching { post("playback", JSONObject().put("action", "stop_device")) }
        }
    }

    /** Still playing (every 30 s): "OK", "ENDED" (start again) or "PLAN_ENDED" (stop); null without an answer. */
    suspend fun beatPlayback(sessionId: String): String? {
        val body = JSONObject().put("action", "beat").put("session_id", sessionId)
        val shared = withVersions(body)
        val answer = post("playback", body)
        if (shared) shareAnswered(answer)
        val (status, text) = answer ?: return null
        if (status != 200) return null
        return runCatching { JSONObject(text.orEmpty()).optString("status").takeIf { it.isNotBlank() } }.getOrNull()
    }

    /** Stopped playing. */
    suspend fun stopPlayback(sessionId: String) {
        openSessions.remove(sessionId)
        post("playback", JSONObject().put("action", "stop").put("session_id", sessionId))
    }

    /** Stopped playing (the player closed): told to the website in the background. */
    fun releasePlayback(sessionId: String) {
        backgroundScope.launch { stopPlayback(sessionId) }
    }

    /**
     * RCTV Cloud DVR: one request to the website's dvr function (list, add, remove, play) with this
     * TV's token: its status and answer; null when it couldn't be made.
     */
    suspend fun dvr(body: JSONObject): Pair<Int, String?>? = post("dvr", body)

    /**
     * RCTV (owner: "si yo activo VPN, todo sigue igual… que los datos de ESPN no se vayan"): a game's
     * whole ESPN summary (its players included), read by the website from a US server, for when this
     * TV can't read it from ESPN itself (ESPN refuses some VPNs). Blocking: call it off the main
     * thread. Null when it can't be had; never disconnects the TV.
     */
    fun espnGameSummary(sport: String, league: String, event: String): String? {
        val url = baseUrl ?: return null
        val token = readToken() ?: return null
        val body = JSONObject().put("sport", sport).put("league", league).put("event", event)
        val request = Request.Builder()
            .url("$url/espn-game")
            .header("Authorization", "Bearer $token")
            // The website's own region (in the US), wherever the TV's VPN says it is.
            .header("x-region", ESPN_RELAY_REGION)
            .post(body.toString().toRequestBody(JSON))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val source = response.body?.source() ?: return@use null
                if (source.request(ESPN_RELAY_MAX_BYTES + 1)) return@use null
                source.buffer.readUtf8()
            }
        } catch (e: Exception) {
            Log.w(TAG, "ESPN through the website failed: ${e.javaClass.simpleName}")
            null
        }
    }

    /** The website's functions address (a recording's playlist comes only from there). */
    val functionsAddress: String? get() = baseUrl

    /** A request with this TV's token to one of the website's functions; null when it couldn't be made. */
    private suspend fun post(path: String, body: JSONObject): Pair<Int, String?>? {
        val url = baseUrl ?: return null
        val token = readToken() ?: return null
        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("$url/$path")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(JSON))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (response.code == 401) {
                        // Disconnected from its account: the code page again.
                        forget()
                        null
                    } else {
                        response.code to response.body?.string()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "RCTV Control $path failed: ${e.javaClass.simpleName}")
                null
            }
        }
    }

    private fun nextWaitSeconds(every: Long, account: RctvAccount?): Long {
        val trialEnds = account?.trialEndsAtMs ?: return every
        val untilEnd = (trialEnds - System.currentTimeMillis()) / 1000 + 1
        return if (untilEnd in 1 until every) untilEnd else every
    }

    private fun publish() {
        _state.value = stateNow()
    }

    private fun stateNow(): RctvAccessState {
        if (!isEnabled) return RctvAccessState(needsActivation = false, plan = RctvPlan.FULL)
        if (!prefs.contains(KEY_TOKEN)) return RctvAccessState(needsActivation = true, plan = RctvPlan.FULL)
        val account = readAccount()
        // Activated, plan not known yet (a moment after the code): Light until the website answers.
        val plan = account?.planAt(System.currentTimeMillis()) ?: RctvPlan.LIGHT
        return RctvAccessState(needsActivation = false, plan = plan, account = account, locked = locked)
    }

    private fun readToken(): String? {
        val stored = prefs.getString(KEY_TOKEN, null) ?: return null
        val token = LocalSecrets.open(stored, TOKEN_AAD)
        if (token.isNullOrBlank()) {
            // Its key is gone (the app's data was moved): enter the code again.
            forget()
            return null
        }
        return token
    }

    private fun saveToken(token: String) {
        prefs.edit().putString(KEY_TOKEN, LocalSecrets.seal(token, TOKEN_AAD)).apply()
    }

    private fun readAccount(): RctvAccount? {
        val plan = RctvControlParser.planOf(prefs.getString(KEY_PLAN, null)) ?: return null
        val trialEnds = prefs.getLong(KEY_TRIAL_ENDS, 0L).takeIf { it > 0L }
        val label = RctvAccountLabel(
            accountId = prefs.getString(KEY_LABEL_ACCOUNT_ID, null),
            accountName = prefs.getString(KEY_LABEL_ACCOUNT_NAME, null),
            ownerName = prefs.getString(KEY_LABEL_OWNER_NAME, null),
            deviceId = prefs.getString(KEY_LABEL_DEVICE_ID, null),
            deviceName = prefs.getString(KEY_LABEL_DEVICE_NAME, null)
        ).takeIf { it.accountId != null || it.accountName != null }
        return RctvAccount(
            basePlan = plan,
            master = prefs.getBoolean(KEY_MASTER, false),
            trialEndsAtMs = trialEnds,
            label = label,
            iptvConnections = prefs.getInt(KEY_IPTV_CONNECTIONS, 0).takeIf { it > 0 }
        ).also { RctvIptvConnections.allowed = it.iptvConnections }
    }

    private fun saveAccount(account: RctvAccount) {
        val edit = prefs.edit()
            .putString(KEY_PLAN, if (account.basePlan == RctvPlan.FULL) "full" else "light")
            .putBoolean(KEY_MASTER, account.master)
            .putLong(KEY_TRIAL_ENDS, account.trialEndsAtMs ?: 0L)
        // RCTV: a website answer without it (an activation's) keeps the last one.
        account.iptvConnections?.let { connections ->
            edit.putInt(KEY_IPTV_CONNECTIONS, connections)
            RctvIptvConnections.allowed = connections
        }
        // RCTV: a website that doesn't name the account (an activation's answer) keeps the last names.
        account.label?.let { label ->
            edit.putString(KEY_LABEL_ACCOUNT_ID, label.accountId)
                .putString(KEY_LABEL_ACCOUNT_NAME, label.accountName)
                .putString(KEY_LABEL_OWNER_NAME, label.ownerName)
                .putString(KEY_LABEL_DEVICE_ID, label.deviceId)
                .putString(KEY_LABEL_DEVICE_NAME, label.deviceName)
        }
        edit.apply()
    }

    /** RCTV (bug reports): how the last ask to the website went, and when ("ok 14:02:10"). */
    @Volatile var lastCheck: String = "not asked yet"
        private set

    private fun noteCheck(what: String) {
        lastCheck = what + " " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date())
    }

    /** The TV's name as Android has it ("Living Room"), else its model. */
    private fun deviceName(): String {
        val named = runCatching { Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
        return (named?.takeIf { it.isNotBlank() } ?: Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android TV")
            .trim().take(100)
    }

    private sealed interface Outcome {
        data class Got(val config: RctvDeviceConfig) : Outcome
        data object Disconnected : Outcome
        data object Failed : Outcome
    }

    private companion object {
        const val TAG = "RctvAccess"
        const val PREFS = "rctv_control"
        const val KEY_TOKEN = "device_token"
        const val KEY_PLAN = "base_plan"
        const val KEY_MASTER = "master"
        const val KEY_CLOUD_SLOTS = "cloud_slots"
        const val KEY_PIN_SLOTS = "pin_slots"
        const val KEY_TRIAL_ENDS = "trial_ends_at"
        const val KEY_IPTV_CONNECTIONS = "iptv_connections"
        const val KEY_LABEL_ACCOUNT_ID = "report_account_id"
        const val KEY_LABEL_ACCOUNT_NAME = "report_account_name"
        const val KEY_LABEL_OWNER_NAME = "report_owner_name"
        const val KEY_LABEL_DEVICE_ID = "report_device_id"
        const val KEY_LABEL_DEVICE_NAME = "report_device_name"
        const val TOKEN_AAD = "rctv-control:device-token"
        const val KEY_REMEMBER_CODE = "remember_code"
        const val KEY_CODE_CHECK = "code_check"
        const val CODE_CHECK_AAD = "rctv-control:code-check"
        const val RETRY_SECONDS = 60L
        /** RCTV: where the website's functions run (its database's region). */
        const val ESPN_RELAY_REGION = "us-west-2"
        const val ESPN_RELAY_MAX_BYTES = 8_000_000L
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
