package com.music.musicflame.friends

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import com.music.musicflame.BuildConfig
import com.music.musicflame.api.AppHttp
import com.music.musicflame.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class Friend(
    val uid: String,
    val name: String,
    val phrase: String,
    val title: String,
    val artist: String,
    val playing: Boolean,
    val ts: Long,
    val since: String,
    val accepted: Boolean,
    val incoming: Boolean
)

class FriendsException(val code: String) : IOException(code)

/** Amigos del widget: estado local (SharedPreferences "friends") y llamadas a la Edge Function "friends". */
object FriendsRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var nowJob: Job? = null
    private var lastSent = ""
    private var lastSentAt = 0L

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("friends", Context.MODE_PRIVATE)

    fun isEnrolled(c: Context) = prefs(c).getBoolean("enrolled", false)
    fun code(c: Context) = prefs(c).getString("code", "").orEmpty()
    fun phrase(c: Context) = prefs(c).getString("phrase", "").orEmpty()
    fun sharing(c: Context) = prefs(c).getBoolean("sharing", false)
    fun lockNotification(c: Context) = prefs(c).getBoolean("lock_notification", false)
    fun selectedUid(c: Context) = prefs(c).getString("selected", "").orEmpty()

    fun setLockNotification(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("lock_notification", on).apply()
        FriendWidgetProvider.refresh(c)
    }

    fun select(c: Context, uid: String) {
        prefs(c).edit().putString("selected", uid).apply()
        FriendWidgetProvider.refresh(c)
    }

    fun friends(c: Context): List<Friend> {
        val array = runCatching { JSONArray(prefs(c).getString("friends", "[]")) }.getOrDefault(JSONArray())
        return (0 until array.length()).map { parse(array.getJSONObject(it)) }
    }

    /** El amigo que se ve en el widget: el elegido o, si no hay, el primero aceptado. */
    fun shownFriend(c: Context): Friend? {
        val accepted = friends(c).filter { it.accepted }
        return accepted.firstOrNull { it.uid == selectedUid(c) } ?: accepted.firstOrNull()
    }

    private fun parse(o: JSONObject) = Friend(
        uid = o.optString("uid"),
        name = o.optString("name"),
        phrase = o.optString("phrase"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        playing = o.optBoolean("playing"),
        ts = o.optLong("ts"),
        since = o.optString("since"),
        accepted = o.optBoolean("accepted"),
        incoming = o.optBoolean("incoming")
    )

    private suspend fun user() = FirebaseAuth.getInstance().let { auth ->
        auth.currentUser
            ?: runCatching {
                val token = GoogleSignIn.getLastSignedInAccount(appContext!!)?.idToken ?: return@runCatching null
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await().user
            }.getOrNull()
            ?: auth.signInAnonymously().await().user
            ?: throw FriendsException("auth")
    }

    private var appContext: Context? = null

    private suspend fun call(c: Context, action: String, fields: Map<String, String> = emptyMap()): JSONObject =
        withContext(Dispatchers.IO) {
            appContext = c.applicationContext
            val base = BuildConfig.SUPABASE_URL.trimEnd('/')
            if (base.isBlank()) throw FriendsException("not_configured")
            val body = JSONObject()
                .put("action", action)
                .put("id_token", user().getIdToken(false).await().token)
            fields.forEach { (k, v) -> body.put(k, v) }
            val request = Request.Builder()
                .url("$base/functions/v1/friends")
                .header("apikey", BuildConfig.SUPABASE_KEY)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                if (!response.isSuccessful) throw FriendsException(json.optString("error", response.code.toString()))
                json
            }
        }

    private fun save(c: Context, state: JSONObject) {
        val array = state.optJSONArray("friends") ?: return
        prefs(c).edit()
            .putString("code", state.optString("code"))
            .putString("friends", array.toString())
            .apply()
        FriendWidgetProvider.refresh(c)
    }

    /** Registra/actualiza mi perfil y baja la lista de amigos. */
    suspend fun sync(c: Context, phrase: String = phrase(c), sharing: Boolean = sharing(c)) {
        val name = SettingsStore.get(c).getString("user_display_name", "")?.trim().orEmpty()
            .ifBlank { GoogleSignIn.getLastSignedInAccount(c)?.displayName ?: "MusicFlame" }
        val token = FirebaseMessaging.getInstance().token.await()
        val state = call(
            c, "sync",
            mapOf("name" to name, "phrase" to phrase, "sharing" to sharing.toString(), "fcm_token" to token)
        )
        prefs(c).edit().putBoolean("enrolled", true).putString("phrase", phrase).putBoolean("sharing", sharing).apply()
        lastSent = ""
        save(c, state)
    }

    fun syncInBackground(c: Context) {
        val app = c.applicationContext
        if (isEnrolled(app)) scope.launch { runCatching { sync(app) } }
    }

    suspend fun add(c: Context, code: String) = save(c, call(c, "add", mapOf("code" to code)))
    suspend fun respond(c: Context, uid: String, accept: Boolean) =
        save(c, call(c, "respond", mapOf("friend" to uid, "accept" to accept.toString())))
    suspend fun remove(c: Context, uid: String) = save(c, call(c, "remove", mapOf("friend" to uid)))
    suspend fun setSince(c: Context, uid: String, date: String) =
        save(c, call(c, "since", mapOf("friend" to uid, "since" to date)))

    suspend fun deleteMyData(c: Context) {
        if (!isEnrolled(c)) return
        call(c, "delete")
        prefs(c).edit().clear().apply()
        FriendWidgetProvider.refresh(c)
    }

    /** Aviso push con lo que escucha un amigo ya conocido. */
    fun applyPush(c: Context, data: Map<String, String>) {
        val uid = data["uid"] ?: return
        val array = runCatching { JSONArray(prefs(c).getString("friends", "[]")) }.getOrDefault(JSONArray())
        var found = false
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            if (o.optString("uid") != uid) continue
            if ((data["ts"]?.toLongOrNull() ?: 0L) < o.optLong("ts")) return
            listOf("name", "phrase", "title", "artist", "since").forEach { key -> o.put(key, data[key].orEmpty()) }
            o.put("playing", data["playing"] == "true").put("ts", data["ts"]?.toLongOrNull() ?: 0L).put("accepted", true)
            found = true
        }
        if (!found) {
            syncInBackground(c)
            return
        }
        prefs(c).edit().putString("friends", array.toString()).apply()
        FriendWidgetProvider.refresh(c)
    }

    /**
     * Se llama desde el servicio de reproducción. Espera 1.5 s para no mandar un aviso por cada salto
     * y no hace nada si el usuario no activó "compartir".
     */
    @Synchronized
    fun onPlayback(c: Context, title: String, artist: String, playing: Boolean) {
        val app = c.applicationContext
        nowJob?.cancel()
        if (!isEnrolled(app) || !sharing(app)) return
        nowJob = scope.launch {
            delay(1_500)
            val key = "$title|$artist|$playing"
            val now = System.currentTimeMillis()
            if (key == lastSent && now - lastSentAt < 10 * 60_000) return@launch
            val fields = mapOf("title" to title, "artist" to artist, "playing" to playing.toString())
            runCatching {
                var attempt = 0
                while (true) {
                    try {
                        call(app, "now", fields)
                        break
                    } catch (e: Exception) {
                        // too_fast: el servidor frena avisos seguidos. Red/arranque en frío: reintenta
                        // hasta 3 veces en vez de dejar al amigo con el dato viejo.
                        val retry = (e is FriendsException && e.code == "too_fast") || e is IOException
                        if (!retry || ++attempt > 3) throw e
                        delay(if (e is FriendsException) 1_200L else 2_500L * attempt)
                    }
                }
            }.onSuccess {
                lastSent = key
                lastSentAt = now
            }
        }
    }
}
