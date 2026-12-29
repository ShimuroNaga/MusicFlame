package com.music.musicflame.friends

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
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
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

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
    val incoming: Boolean,
    /** google | icon | blobatar: de dónde sale el icono que ese amigo eligió para sí. */
    val avatarKind: String = FriendAvatars.BLOBATAR,
    val avatarUrl: String = "",
    val avatarSeed: String = "",
    val avatarIcon: String = "",
    val avatarRev: Long = 0L,
    /** Posición de la canción (ms) en el instante [ts], para estimar la línea de la letra. */
    val posMs: Long = 0L,
    /** Anillo y nota (texto de ProfileLook). */
    val look: String = "",
    /** Mensaje que ese amigo escribió solo para mí. */
    val note: String = "",
    /** Mensaje que yo escribí solo para ese amigo. */
    val myNote: String = ""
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
    fun sharing(c: Context) = prefs(c).getBoolean("sharing", false)
    fun lockNotification(c: Context) = prefs(c).getBoolean("lock_notification", false)
    fun selectedUid(c: Context) = prefs(c).getString("selected", "").orEmpty()

    // ---------------------------------------------------------------------------------------------------------
    //  Estado En línea / Desactivado
    //
    //  En línea   = mis amigos ven lo que escucho.
    //  Desactivado = no ven nada y la app no envía nada (menos red, menos batería).
    //  Yo veo a un amigo solo si ESE amigo está en línea, esté yo como esté; los días de amistad se cargan siempre.
    //
    //  Es la misma opción "sharing" de siempre, pero ahora el cambio es instantáneo y local: no depende de tener
    //  internet. Si no hay red queda "pendiente" y WorkManager lo manda solo cuando vuelve la conexión.
    // ---------------------------------------------------------------------------------------------------------

    /** Lo último que sonó, solo en memoria (sin red ni disco), para publicarlo al ponerme En línea. */
    private class Playback(val title: String, val artist: String, val playing: Boolean, val posMs: Long, val at: Long)

    @Volatile private var lastPlayback: Playback? = null

    fun online(c: Context) = sharing(c)

    /** true mientras el último cambio de estado no llegó al servidor (por ejemplo, sin internet). */
    fun presencePending(c: Context) = prefs(c).getBoolean("presence_pending", false)

    /** Avisa cuando cambia algo de Amigos para repintar Ajustes. Devuelve la función que deja de escuchar. */
    fun observe(c: Context, onChange: () -> Unit): () -> Unit {
        val p = prefs(c)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        p.registerOnSharedPreferenceChangeListener(listener)
        return { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Cambia mi estado ya mismo (sin esperar red). */
    @Synchronized
    fun setOnline(c: Context, on: Boolean) {
        val app = c.applicationContext
        val p = prefs(app)
        p.edit()
            .putBoolean("sharing", on)
            .putBoolean("presence_pending", true)
            .putLong("presence_rev", p.getLong("presence_rev", 0L) + 1)
            .apply()
        nowJob?.cancel()
        if (on) {
            // Al ponerme En línea se publica también lo que está sonando ahora.
            lastPlayback?.takeIf { it.title.isNotBlank() }?.let {
                storePendingNow(app, it.title, it.artist, it.playing, it.posMs, it.at)
            }
        } else {
            clearPendingNow(app)
        }
        scope.launch { pushPending(app) }
    }

    /** Intenta ya; sin internet o si falla, WorkManager lo envía al volver la conexión (sin gastar batería esperando). */
    private suspend fun pushPending(app: Context) {
        if (!hasNetwork(app)) {
            enqueueFlush(app)
            return
        }
        val error = com.music.musicflame.data.runLogged { flush(app) }.exceptionOrNull() ?: return
        if (error is CancellationException) throw error
        if (PresenceLogic.isRetryable((error as? FriendsException)?.code)) {
            enqueueFlush(app)
        } else {
            com.music.musicflame.data.AppLog.error(com.music.musicflame.data.LogText.of("tag_friends"), com.music.musicflame.data.LogText.of("e_presence_apply"), error)
        }
    }

    /** Lleva al servidor lo pendiente: mi estado y, si estoy En línea, lo que suena. Lanza si falla (lo usa el Worker). */
    suspend fun flush(c: Context) {
        val app = c.applicationContext
        if (presencePending(app)) sync(app, sharing(app))
        sendPendingNow(app)
    }

    private fun storePendingNow(c: Context, title: String, artist: String, playing: Boolean, posMs: Long, at: Long) {
        val json = JSONObject().put("title", title).put("artist", artist).put("playing", playing).put("pos", posMs).put("at", at)
        prefs(c).edit().putString("pending_now", json.toString()).apply()
    }

    private fun clearPendingNow(c: Context) {
        prefs(c).edit().remove("pending_now").apply()
    }

    private suspend fun sendPendingNow(app: Context) {
        val raw = prefs(app).getString("pending_now", null) ?: return
        if (!sharing(app)) {
            clearPendingNow(app)
            return
        }
        val o = com.music.musicflame.data.runLogged { JSONObject(raw) }.getOrNull()
        if (o == null || o.optString("title").isBlank()) {
            clearPendingNow(app)
            return
        }
        val playing = o.optBoolean("playing")
        val pos = PresenceLogic.adjustedPosition(o.optLong("pos"), playing, o.optLong("at"), System.currentTimeMillis())
        val fields = mapOf(
            "title" to o.optString("title"), "artist" to o.optString("artist"),
            "playing" to playing.toString(), "pos" to pos.toString()
        )
        var attempt = 0
        while (true) {
            try {
                call(app, "now", fields)
                break
            } catch (e: FriendsException) {
                com.music.musicflame.data.AppLog.caught(e)
                if (e.code != "too_fast" || ++attempt > 3) throw e
                delay(1_200L)
            }
        }
        // Se borra solo si no llegó un estado más nuevo mientras tanto.
        if (prefs(app).getString("pending_now", null) == raw) clearPendingNow(app)
        lastSent = "${o.optString("title")}|${o.optString("artist")}|$playing"
        lastSentAt = System.currentTimeMillis()
    }

    internal fun hasNetwork(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun enqueueFlush(c: Context) {
        val request = OneTimeWorkRequestBuilder<FriendsFlushWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(c.applicationContext).enqueueUniqueWork("friends_flush", ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * El widget no gasta red en su sincronización periódica si estoy Desactivado y ningún amigo está En línea
     * (los avisos push siguen llegando solos). El botón de refrescar del widget sincroniza siempre.
     */
    fun shouldSkipIdleSync(c: Context): Boolean {
        val accepted = friends(c).filter { it.accepted }
        return PresenceLogic.skipIdleSync(
            online = sharing(c),
            pending = presencePending(c),
            acceptedFriends = accepted.size,
            anyFriendVisible = accepted.any { it.playing || it.title.isNotBlank() },
            lastSyncAt = prefs(c).getLong("last_sync_at", 0L),
            now = System.currentTimeMillis()
        )
    }

    /** Qué icono quiero mostrar de mí: auto | google | icon | blobatar. */
    fun avatarPref(c: Context) = prefs(c).getString("avatar_pref", FriendAvatars.AUTO).orEmpty().ifBlank { FriendAvatars.AUTO }

    fun setAvatarPref(c: Context, kind: String) {
        prefs(c).edit().putString("avatar_pref", kind).apply()
        FriendWidgetProvider.refresh(c)
    }

    fun relation(c: Context, uid: String) = FriendRelation.of(prefs(c).getString("relation_$uid", null))

    fun setRelation(c: Context, uid: String, relation: FriendRelation) {
        prefs(c).edit().putString("relation_$uid", relation.key).apply()
        FriendWidgetProvider.refresh(c)
    }

    fun setLockNotification(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("lock_notification", on).apply()
        FriendWidgetProvider.refresh(c)
    }

    fun select(c: Context, uid: String) {
        prefs(c).edit().putString("selected", uid).apply()
        FriendWidgetProvider.refresh(c)
        // La letra solo se baja del amigo que se ve en el widget: al cambiar de amigo hay que traer la suya.
        scope.launch { if (com.music.musicflame.data.runLogged { warmCaches(c) }.getOrDefault(false)) FriendWidgetProvider.refresh(c) }
    }

    fun friends(c: Context): List<Friend> {
        val array = com.music.musicflame.data.runLogged { JSONArray(prefs(c).getString("friends", "[]")) }.getOrDefault(JSONArray())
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
        incoming = o.optBoolean("incoming"),
        avatarKind = o.optString("avatar_kind").ifBlank { FriendAvatars.BLOBATAR },
        avatarUrl = o.optString("avatar_url"),
        avatarSeed = o.optString("avatar_seed"),
        avatarIcon = o.optString("avatar_icon"),
        avatarRev = o.optLong("avatar_rev"),
        posMs = o.optLong("pos"),
        look = o.optString("look"),
        note = o.optString("note"),
        myNote = o.optString("my_note")
    )

    private suspend fun user(): com.google.firebase.auth.FirebaseUser {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it }
        val context = requireNotNull(appContext) { "appContext es null" }
        if (GoogleSignIn.getLastSignedInAccount(context) != null) {
            try {
                val token = com.music.musicflame.data.freshGoogleIdToken(context)
                if (token != null) auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await().user?.let { return it }
            } catch (e: com.google.android.gms.common.api.ApiException) {
                if (e.statusCode == com.google.android.gms.common.api.CommonStatusCodes.NETWORK_ERROR) throw java.io.IOException("Sin red", e)
                com.music.musicflame.data.AppLog.caught(e)
            } catch (e: com.google.firebase.FirebaseNetworkException) {
                // Sin red no es un error de la app (antes se registraba en Logs como OCULTO x2) y NO se cae a la
                // sesión anónima: con una red a medias crearía una identidad distinta a la de tu cuenta de Google.
                throw java.io.IOException("Sin red", e)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                com.music.musicflame.data.AppLog.caught(e)
            }
        }
        return auth.signInAnonymously().await().user ?: throw FriendsException("auth")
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
                val json = com.music.musicflame.data.runLogged { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                if (!response.isSuccessful) throw FriendsException(json.optString("error", response.code.toString()))
                json
            }
        }

    private suspend fun save(c: Context, state: JSONObject) {
        val array = state.optJSONArray("friends") ?: return
        prefs(c).edit()
            .putString("code", state.optString("code"))
            .putString("friends", array.toString())
            .apply()
        FriendWidgetProvider.refresh(c)
        // Fotos de Google y letra se bajan después de pintar lo que ya hay; si llegó algo, se vuelve a pintar.
        if (warmCaches(c)) FriendWidgetProvider.refresh(c)
    }

    /**
     * Baja a la caché lo que el widget necesita y no puede pedir él mismo (usa red): las fotos de Google (la mía y las
     * de mis amigos) y la letra de la canción del amigo que se ve en el widget. true si llegó algo nuevo.
     */
    suspend fun warmCaches(c: Context): Boolean = withContext(Dispatchers.IO) {
        val app = c.applicationContext
        var changed = false
        val keep = mutableSetOf<String>()
        val myPhoto = FriendAvatars.myPhotoUrlInUse(app)
        if (myPhoto.isNotBlank()) {
            keep += myPhoto
            if (FriendAvatars.download(app, myPhoto)) changed = true
        }
        friends(app).filter { it.accepted && it.avatarKind == FriendAvatars.GOOGLE && it.avatarUrl.isNotBlank() }.forEach {
            keep += it.avatarUrl
            if (FriendAvatars.download(app, it.avatarUrl)) changed = true
        }
        FriendAvatars.prune(app, keep)
        shownFriend(app)?.takeIf { it.title.isNotBlank() }?.let {
            if (FriendLyrics.fetch(app, it.title, it.artist)) changed = true
        }
        changed
    }

    /** Registra/actualiza mi perfil y baja la lista de amigos. */
    suspend fun sync(c: Context, sharing: Boolean = sharing(c)) {
        // Versión del estado En línea al empezar: si cambia mientras sincronizo, esta respuesta ya quedó vieja.
        val presenceRev = prefs(c).getLong("presence_rev", 0L)
        val name = SettingsStore.get(c).getString("user_display_name", "")?.trim().orEmpty()
            .ifBlank { GoogleSignIn.getLastSignedInAccount(c)?.displayName ?: "MusicFlame" }
        val token = FirebaseMessaging.getInstance().token.await()
        val avatar = withContext(Dispatchers.IO) { FriendAvatars.mine(c) }
        val state = call(
            c, "sync",
            mapOf(
                "name" to name, "sharing" to sharing.toString(), "fcm_token" to token,
                "avatar_kind" to avatar.kind, "avatar_url" to avatar.url,
                "avatar_icon" to avatar.icon, "avatar_seed" to avatar.seed,
                "look" to com.music.musicflame.data.ProfileLook.load(c).encode()
            )
        )
        val p = prefs(c)
        val saved = p.edit().putBoolean("enrolled", true).remove("phrase").putLong("last_sync_at", System.currentTimeMillis())
        if (p.getLong("presence_rev", 0L) == presenceRev) saved.putBoolean("sharing", sharing).putBoolean("presence_pending", false)
        saved.apply()
        lastSent = ""
        save(c, state)
    }

    fun syncInBackground(c: Context) {
        val app = c.applicationContext
        // Sin internet (p. ej. al abrir la app sin datos) no se intenta: solo generaba un FirebaseNetworkException.
        if (isEnrolled(app) && hasNetwork(app)) scope.launch { com.music.musicflame.data.runLogged { sync(app) } }
    }

    suspend fun add(c: Context, code: String) = save(c, call(c, "add", mapOf("code" to code)))
    suspend fun respond(c: Context, uid: String, accept: Boolean) =
        save(c, call(c, "respond", mapOf("friend" to uid, "accept" to accept.toString())))
    suspend fun remove(c: Context, uid: String) = save(c, call(c, "remove", mapOf("friend" to uid)))
    suspend fun setSince(c: Context, uid: String, date: String) =
        save(c, call(c, "since", mapOf("friend" to uid, "since" to date)))

    /** Guarda el mensaje que solo verá ese amigo ("" lo borra). */
    suspend fun setNote(c: Context, uid: String, note: String) =
        save(c, call(c, "note", mapOf("friend" to uid, "note" to note.trim())))

    /** Pasa el widget al siguiente amigo aceptado. */
    fun selectNext(c: Context) {
        val accepted = friends(c).filter { it.accepted }
        if (accepted.size < 2) return
        val next = accepted[(accepted.indexOfFirst { it.uid == shownFriend(c)?.uid } + 1) % accepted.size]
        prefs(c).edit().putString("selected", next.uid).apply()
    }

    suspend fun deleteMyData(c: Context) {
        if (!isEnrolled(c)) return
        call(c, "delete")
        WorkManager.getInstance(c.applicationContext).cancelUniqueWork("friends_flush")
        prefs(c).edit().clear().apply()
        FriendAvatars.clearAll(c)
        FriendLyrics.clearAll(c)
        FriendWidgetProvider.refresh(c)
    }

    /** Aviso push con lo que escucha un amigo ya conocido. */
    fun applyPush(c: Context, data: Map<String, String>) {
        val uid = data["uid"] ?: return
        val array = com.music.musicflame.data.runLogged { JSONArray(prefs(c).getString("friends", "[]")) }.getOrDefault(JSONArray())
        var found = false
        var iconChanged = false
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            if (o.optString("uid") != uid) continue
            if ((data["ts"]?.toLongOrNull() ?: 0L) < o.optLong("ts")) return
            listOf("name", "title", "artist", "since").forEach { key -> o.put(key, data[key].orEmpty()) }
            o.put("playing", data["playing"] == "true").put("ts", data["ts"]?.toLongOrNull() ?: 0L).put("accepted", true)
            o.put("pos", data["pos"]?.toLongOrNull() ?: 0L)
            data["look"]?.let { o.put("look", it) }
            data["note"]?.let { o.put("note", it) }
            // Icono: el aviso trae el tipo, la foto de Google y la semilla del Blobatar, pero no el icono de En compañía
            // (no cabe en un push). Si ese cambió, se baja con una sincronización.
            val rev = data["avatar_rev"]?.toLongOrNull()
            if (rev != null) {
                val kind = data["avatar_kind"].orEmpty().ifBlank { FriendAvatars.BLOBATAR }
                if (kind == FriendAvatars.ICON && rev != o.optLong("avatar_rev")) iconChanged = true
                o.put("avatar_kind", kind)
                    .put("avatar_url", data["avatar_url"].orEmpty())
                    .put("avatar_seed", data["avatar_seed"].orEmpty())
                    .put("avatar_rev", rev)
                if (kind != FriendAvatars.ICON) o.put("avatar_icon", "")
            }
            found = true
        }
        if (!found) {
            syncInBackground(c)
            return
        }
        prefs(c).edit().putString("friends", array.toString()).apply()
        FriendWidgetProvider.refresh(c)
        if (iconChanged) {
            syncInBackground(c)
        } else {
            scope.launch { if (com.music.musicflame.data.runLogged { warmCaches(c) }.getOrDefault(false)) FriendWidgetProvider.refresh(c) }
        }
    }

    /**
     * Se llama desde el servicio de reproducción. Espera 1.5 s para no mandar un aviso por cada salto
     * y no hace nada si el usuario no activó "compartir".
     */
    @Synchronized
    fun onPlayback(c: Context, title: String, artist: String, playing: Boolean, positionMs: Long = 0L) {
        val app = c.applicationContext
        // Solo memoria (sin red ni disco), también Desactivado: así al ponerme En línea se publica lo que suena.
        lastPlayback = Playback(title, artist, playing, positionMs.coerceAtLeast(0L), System.currentTimeMillis())
        nowJob?.cancel()
        if (!isEnrolled(app) || !sharing(app)) return
        nowJob = scope.launch {
            delay(1_500)
            val key = "$title|$artist|$playing"
            val now = System.currentTimeMillis()
            if (key == lastSent && now - lastSentAt < 10 * 60_000) return@launch
            // La posición se tomó antes de la espera de 1.5 s: si sigue sonando, ya avanzó ese tiempo.
            val pos = positionMs.coerceAtLeast(0L) + if (playing) 1_500L else 0L
            val fields = mapOf(
                "title" to title, "artist" to artist, "playing" to playing.toString(),
                "pos" to pos.toString()
            )
            // Sin internet no se gasta batería en reintentos: queda guardado y WorkManager lo manda al volver la conexión.
            if (!hasNetwork(app)) {
                storePendingNow(app, title, artist, playing, pos, now)
                enqueueFlush(app)
                return@launch
            }
            com.music.musicflame.data.runLogged {
                var attempt = 0
                while (true) {
                    try {
                        call(app, "now", fields)
                        break
                    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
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
                clearPendingNow(app) // lo que esperaba internet quedó viejo
            }.onFailure { e ->
                if (e is IOException && PresenceLogic.isRetryable((e as? FriendsException)?.code)) {
                    storePendingNow(app, title, artist, playing, pos, now)
                    enqueueFlush(app)
                }
            }
        }
    }
}
