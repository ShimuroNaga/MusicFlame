package com.music.musicflame.together

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.MutableData
import com.google.firebase.database.Query
import com.google.firebase.database.Transaction
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.data.SongLibraryHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import kotlin.math.abs
import com.music.musicflame.R

/**
 * Modo "En compañía": varias personas escuchan lo mismo a la vez.
 *
 * Cómo funciona (v1):
 *  - Firebase Realtime Database solo guarda ESTADO (qué suena, play/pausa, posición).
 *    Cada persona reproduce el archivo desde su propia biblioteca.
 *  - Si a un invitado le falta la canción, lo marca en rooms/{code}/members/{uid}/missing;
 *    al anfitrión le sale "a tu amigo le falta esta canción, ¿subirla?". Si acepta, el archivo
 *    (máx. 25 MB) se sube al bucket "salas" de Supabase Storage, la ruta va en state/filePath,
 *    los invitados lo descargan solos y lo reproducen. Todo se borra al cerrar la sala.
 *  - El anfitrión (quien crea la sala) publica su estado; los demás lo siguen.
 *  - Los relojes se alinean con .info/serverTimeOffset para compensar la latencia.
 *
 * Estructura en la base de datos:
 *   rooms/{code}/meta     { hostUid, hostName, createdAt, controllerUid }
 *   rooms/{code}/members/{uid} { name, online, joinedAt, slot, avatar?, missing? }
 *   rooms/{code}/slots/{0..7}  uid   (cupo de MAX_MEMBERS que exigen las reglas; ver registerPresence)
 *   rooms/{code}/owners/{uid}  { name, since }          (hasta MAX_OWNERS propietarios; el anfitrión es uno)
 *   rooms/{code}/banned/{uid}  = true                    (expulsados: no pueden volver a ESTA sala)
 *   rooms/{code}/queue/{id}    { title, artist, duration, addedBy, addedByName, pos, addedAt }
 *   rooms/{code}/skipVotes/{uid} = trackId              (votos para saltar la canción actual)
 *   rooms/{code}/state    { title, artist, duration, isPlaying, positionMs, updatedAt, filePath,
 *                           trackId, addedBy, addedByName }
 *
 * v2 (varios propietarios, "opción B"):
 *  - Solo los PROPIETARIOS eligen canciones. Quien tiene el control (controllerUid) es el dueño de
 *    la canción que suena y es el ÚNICO que publica `state`; los demás lo siguen.
 *  - Si otro propietario elige una canción mientras suena una, va a la lista de espera (queue).
 *    Si nadie tiene el control, la reproduce al instante (toma el control con una transacción).
 *  - Al terminar la canción el control pasa al autor de la siguiente de la cola (solo él tiene el
 *    archivo). Si la cola se vacía, el control queda libre.
 *  - Más de la mitad de los propietarios conectados puede saltar la canción votando; el
 *    controlador puede saltarla solo.
 *  - Si el anfitrión o el controlador se caen, el propietario conectado más antiguo asciende.
 */
class TogetherManager(
    context: Context,
    internal val playerManager: MusicPlayerManager
) {
    enum class Status { IDLE, CONNECTING, CONNECTED, DISCONNECTED, ERROR }

    data class Member(
        val uid: String,
        val name: String,
        val online: Boolean,
        val isHost: Boolean,
        /** Clave de la canción que a este invitado le falta (la que suena en la sala), si aplica. */
        val missing: String? = null,
        /** Icono de la persona (JPEG pequeño en base64), si lo puso en Ajustes → Cuenta. */
        val avatar: String? = null,
        /** Hora (del servidor) en que entró; decide quién sobra si la sala se pasa de MAX_MEMBERS. */
        val joinedAt: Long = 0L,
        /** Anillo y nota (texto de ProfileLook). */
        val look: String? = null
    )

    /** Pregunta que se le muestra al anfitrión cuando a alguien le falta la canción. */
    data class UploadPrompt(
        val key: String,
        val title: String,
        val artist: String,
        val who: List<String>,
        val sizeBytes: Long,
        val tooBig: Boolean
    )

    /** Un propietario de la sala (puede elegir canciones y votar). */
    data class Owner(val uid: String, val name: String, val since: Long)

    /** Una canción en la lista de espera. [pos] decide el orden (menor = antes). */
    data class QueueItem(
        val id: String,
        val title: String,
        val artist: String,
        val duration: Long,
        val addedBy: String,
        val addedByName: String,
        val pos: Double
    )

    internal data class HostState(
        val title: String,
        val artist: String,
        val duration: Long,
        val isPlaying: Boolean,
        val positionMs: Long,
        val updatedAt: Long,
        val filePath: String? = null,
        val trackId: String? = null,
        val addedBy: String? = null,
        val addedByName: String? = null
    ) {
        val key: String get() = songKey(title, artist)
    }

    internal val appContext = context.applicationContext
    internal val prefs = appContext.getSharedPreferences("together_prefs", Context.MODE_PRIVATE)
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init { current = this }

    internal val db: FirebaseDatabase by lazy { FirebaseDatabase.getInstance(DB_URL) }
    internal val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    // ---------- Estado observable por la UI ----------
    var userName by mutableStateOf(prefs.getString(KEY_NAME, null) ?: defaultName())
        private set
    var roomCode by mutableStateOf<String?>(prefs.getString(KEY_ROOM, null))
        internal set
    var status by mutableStateOf(Status.IDLE)
        internal set
    var isHost by mutableStateOf(prefs.getBoolean(KEY_IS_HOST, false))
        internal set
    var statusDetail by mutableStateOf("")
        internal set
    /** Texto "Título – Artista" de lo que suena en la sala (para mostrar a los invitados). */
    var nowPlayingText by mutableStateOf<String?>(null)
        internal set
    /** Si no tienes la canción del anfitrión, aquí va su nombre. */
    var missingSongText by mutableStateOf<String?>(null)
        internal set
    val members = mutableStateListOf<Member>()
    /** Anfitrión: alguien no tiene la canción que suena → preguntar si se sube. */
    private var uploadPromptState by mutableStateOf<UploadPrompt?>(null)
    var uploadPrompt: UploadPrompt?
        get() = uploadPromptState
        internal set(value) {
            uploadPromptState = value
            syncUploadNotification(value)
        }
    internal var notifiedPrompt: UploadPrompt? = null
    /** "Subiendo…" / "Descargando…" mientras hay una transferencia en curso. */
    var transferText by mutableStateOf<String?>(null)
        internal set
    /** Avance 0f..1f de la subida/descarga en curso; null = aún no se sabe (barra indeterminada). */
    var transferProgress by mutableStateOf<Float?>(null)
        internal set
    private val _busy = mutableStateOf(false)
    val busy: State<Boolean> = _busy

    // ---------- Propietarios, lista de espera y votos ----------
    val owners = mutableStateListOf<Owner>()
    val queue = mutableStateListOf<QueueItem>()
    /** Quién tiene el control ahora (dueño de la canción que suena). null = nadie, sala libre. */
    var controllerUid by mutableStateOf<String?>(null)
        internal set
    /** Nombre de quien puso la canción que suena (para la etiqueta "añadida por"). */
    var nowAddedByName by mutableStateOf<String?>(null)
        internal set
    /** Votos válidos para saltar la canción actual. */
    var skipVotes by mutableStateOf(0)
        internal set
    var iVotedSkip by mutableStateOf(false)
        internal set

    // ---------- Chat de la sala ----------
    /** Un mensaje del chat. Si [isSystem], es un aviso discreto ([event] = "mute"/"unmute", [text] = nombre afectado). */
    data class ChatMessage(
        val id: String,
        val uid: String,
        val name: String,
        val text: String,
        val at: Long,
        val isSystem: Boolean = false,
        val event: String? = null,
        /** Si es una respuesta: id, autor y texto (recortado) del mensaje citado. Se guarda una copia del texto
         *  para que la cita siga viéndose aunque el original se borre o salga de los últimos CHAT_LIMIT. */
        val replyId: String? = null,
        val replyUid: String? = null,
        val replyName: String? = null,
        val replyText: String? = null
    )

    val chat = mutableStateListOf<ChatMessage>()
    internal val chatMutedUids = mutableStateListOf<String>()
    /** Iconos vistos en la sala (uid -> base64), para que los mensajes de quien ya se fue conserven su icono. */
    val chatAvatars = mutableStateMapOf<String, String>()
    /** true mientras el panel del chat está abierto (no se avisa ni se cuentan no leídos). */
    var chatVisible by mutableStateOf(false)
        internal set
    var chatUnread by mutableStateOf(0)
        internal set
    /** La notificación del chat pide abrir el chat directamente (lo consume TogetherScreen). */
    var openChatRequested by mutableStateOf(false)
    /** true mientras el chat está a pantalla completa: MainActivity oculta sus barras y el chat trae las suyas. */
    var chatScreenOpen by mutableStateOf(false)

    internal var chatQuery: Query? = null
    internal var chatListener: ValueEventListener? = null
    internal var chatMutedRef: DatabaseReference? = null
    internal var chatMutedListener: ValueEventListener? = null
    internal var chatBaselineDone = false
    internal val chatUnreadLines = ArrayList<String>()
    internal var lastChatSentAt = 0L

    val iAmChatMuted: Boolean get() = myUid()?.let { it in chatMutedUids } == true
    fun isChatMuted(uid: String): Boolean = uid in chatMutedUids

    internal var overflowJob: Job? = null

    internal fun myUid(): String? = try { auth.currentUser?.uid } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err); null }
    val isOwner: Boolean get() = myUid()?.let { me -> owners.any { it.uid == me } || (owners.isEmpty() && isHost) } == true
    val isController: Boolean get() = controllerUid != null && controllerUid == myUid()
    val ownersOnline: Int get() = owners.count { o -> members.any { it.uid == o.uid && it.online } }
    /** Votos necesarios para saltar: más de la mitad de los propietarios conectados. */
    val skipNeeded: Int get() = ownersOnline / 2 + 1
    val canAddOwner: Boolean get() = owners.size < MAX_OWNERS
    /** Mi uid de Firebase (para saber qué elementos de la cola son míos). */
    val currentUid: String? get() = myUid()

    /** Canción que suena ahora en la sala, si existe en este teléfono (para pintar su carátula). */
    fun nowPlayingSong(): Song? {
        nowPlayingText // se lee a propósito: así la pantalla se actualiza al cambiar la canción
        if (isController) return playerManager.currentSong.value
        val st = latestHostState ?: return null
        return findLocalSong(st) ?: downloadedSongFor(st)
    }

    /** Carátula/archivo de un elemento de la cola, si la canción está en este teléfono. */
    fun localSongFor(item: QueueItem): Song? =
        myQueuedSongs[item.id] ?: findLocalSong(item.title, item.artist, item.duration)

    /** Botón "Saltar canción" (solo el controlador; los demás propietarios votan). */
    fun skipCurrent() {
        if (isController) scope.launch { advanceQueue() }
    }

    /** Código llegado por enlace musicflame://sala/CODIGO. MainActivity lo deja aquí. */
    var pendingDeepLinkCode by mutableStateOf<String?>(null)

    /** La UI lo asigna para mostrar Toasts. */
    var onToast: ((String) -> Unit)? = null

    /** Enlace https (tocable en WhatsApp, etc.); la página docs/sala/ abre la app con musicflame://sala/CODIGO. */
    val roomLink: String? get() = roomCode?.let { WEB_LINK_BASE + it }
    val onlineCount: Int get() = members.count { it.online }

    // ---------- Internos ----------
    private var serverOffset = 0L
    private var offsetListener: ValueEventListener? = null
    internal var metaRef: DatabaseReference? = null
    internal var membersRef: DatabaseReference? = null
    internal var stateRef: DatabaseReference? = null
    internal var metaListener: ValueEventListener? = null
    internal var membersListener: ValueEventListener? = null
    internal var stateListener: ValueEventListener? = null
    internal var publishJobs = mutableListOf<Job>()
    internal var hostUid: String? = null

    internal var ownersRef: DatabaseReference? = null
    internal var queueRef: DatabaseReference? = null
    internal var votesRef: DatabaseReference? = null
    internal var ownersListener: ValueEventListener? = null
    internal var queueListener: ValueEventListener? = null
    internal var votesListener: ValueEventListener? = null
    internal val voteMap = mutableMapOf<String, String>()          // uid -> trackId votado
    internal val myQueuedSongs = mutableMapOf<String, Song>()      // id en la cola -> mi canción (la que subí)
    private var bypassInterceptor = false                         // true mientras la sala misma reproduce
    internal var claiming = false                                  // estoy tomando el control (transacción)
    internal var iHaveTrack = false                                // estoy reproduciendo una canción de la sala
    private var lastAdvanceAt = 0L
    private var advancing = false
    internal var idleJob: Job? = null
    internal var takeoverJob: Job? = null
    internal var promotionJob: Job? = null
    /** Id de la canción actual de la sala (cambia con cada canción, aunque sea la misma repetida). */
    internal var currentTrackId by mutableStateOf<String?>(null)
    internal var lastHostPlaying: Boolean? = null
    internal var lastRequestedKey: String? = null
    internal var lastRequestedAt = 0L

    // Presencia (se re-registra cada vez que Firebase reconecta).
    internal var connectedRef: DatabaseReference? = null
    internal var connectedListener: ValueEventListener? = null
    internal var myPresenceRef: DatabaseReference? = null

    // Compartir canciones (Supabase Storage).
    internal val uploadedPaths = mutableMapOf<String, String>()   // songKey -> ruta en el bucket (anfitrión)
    internal val declinedKeys = mutableSetOf<String>()            // canciones que el anfitrión rechazó subir
    internal var uploading = false
    internal val downloaded = mutableMapOf<String, Song>()        // songKey -> canción descargada (invitado)
    internal var downloadingKey: String? = null
    internal var latestHostState: HostState? = null
    internal var reportedMissing: String? = null

    init {
        // Ganchos del reproductor: así tocar una canción o "siguiente" respeta las reglas de la sala.
        playerManager.playInterceptor = { song -> onPlayRequested(song) }
        playerManager.skipInterceptor = { onSkipRequested() }
        playerManager.onTrackEnded = { onTrackEnded() }
        // Si quedó una sala guardada de la sesión anterior, se ofrece reconectar (no se une sola).
        if (roomCode != null) { status = Status.DISCONNECTED; statusDetail = appContext.getString(R.string.tgm_saved_room) }
        // Archivos que quedaron en Supabase de una sesión anterior (la app se cerró sin cerrar la sala).
        cleanupOrphanUploads()
        // El desfase con el reloj del servidor ya NO se escucha aquí: antes abría la conexión de Firebase
        // en cada arranque aunque nunca se usara "En compañía". Ahora se pide al crear/unirse/reconectar.
    }

    /** Escucha el desfase con el reloj del servidor (una sola vez, la primera vez que se entra a una sala). */
    private fun ensureServerOffsetListener() {
        if (offsetListener != null) return
        try {
            offsetListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) { serverOffset = s.getValue(Long::class.java) ?: 0L }
                override fun onCancelled(e: DatabaseError) {}
            }
            db.getReference(".info/serverTimeOffset").addValueEventListener(requireNotNull(offsetListener) { "offsetListener es null" })
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            com.music.musicflame.data.AppLog.e(TAG, com.music.musicflame.data.LogText.of("e_firebase"), t)
        }
    }

    internal fun serverNow() = System.currentTimeMillis() + serverOffset

    internal fun toast(msg: String) { onToast?.invoke(msg) }

    // ================= API pública =================

    fun changeUserName(name: String) {
        userName = name.take(24)
        prefs.edit().putString(KEY_NAME, userName).apply()
        val code = roomCode ?: return
        val uid = auth.currentUser?.uid ?: return
        if (status == Status.CONNECTED) db.getReference("rooms/$code/members/$uid/name").setValue(userName.ifBlank { appContext.getString(R.string.tgm_guest) })
    }

    /** Publica (o quita) mi icono en la sala abierta. Lo llama TogetherAvatar al guardar/borrar. */
    fun refreshAvatar() {
        val code = roomCode ?: return
        val uid = auth.currentUser?.uid ?: return
        if (status != Status.CONNECTED) return
        val b64 = TogetherAvatar.load(appContext)
        db.getReference("rooms/$code/members/$uid/avatar").setValue(b64)
    }

    /** Publica mi anillo y nota en la sala abierta. */
    fun refreshLook() {
        val code = roomCode ?: return
        val uid = auth.currentUser?.uid ?: return
        if (status != Status.CONNECTED) return
        // Escritura aparte: si las reglas de Firebase aún no admiten "look", entrar a la sala sigue funcionando.
        db.getReference("rooms/$code/members/$uid/look")
            .setValue(com.music.musicflame.data.ProfileLook.load(appContext).encode())
    }

    /** "+ Crear sala". */
    fun createRoom() {
        ensureServerOffsetListener()
        if (_busy.value) return
        _busy.value = true
        scope.launch {
            try {
                if (roomCode != null) leaveInternal(removeRemote = true)
                status = Status.CONNECTING; statusDetail = appContext.getString(R.string.tgm_creating)
                val user = ensureAuth()
                var created: String? = null
                repeat(5) {
                    if (created != null) return@repeat
                    val code = generateCode()
                    try {
                        db.getReference("rooms/$code/meta").setValue(
                            mapOf(
                                "hostUid" to user.uid,
                                "hostName" to displayName(),
                                "createdAt" to ServerValue.TIMESTAMP
                            )
                        ).await()
                        created = code
                    } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
                        Log.w(TAG, "No se pudo usar el código $code", t)
                    }
                }
                val code = created ?: throw IllegalStateException(
                    appContext.getString(R.string.tgm_create_failed)
                )
                hostUid = user.uid
                // El anfitrión es el primer propietario de la sala.
                try {
                    db.getReference("rooms/$code/owners/${user.uid}").setValue(
                        mapOf("name" to displayName(), "since" to ServerValue.TIMESTAMP)
                    ).await()
                } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t); Log.w(TAG, "No se pudo registrar al anfitrión como propietario", t) }
                persistRoom(code, true)
                attach(code, user.uid)
                toast(appContext.getString(R.string.tgm_room_created, code))
            } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
                fail(t)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Unirse pegando el código (o el enlace completo). */
    fun joinRoom(input: String) {
        ensureServerOffsetListener()
        val code = parseCode(input)
        if (!isValidCode(code)) { toast(appContext.getString(R.string.tgm_invalid_code)); return }
        if (_busy.value) return
        _busy.value = true
        scope.launch {
            try {
                if (roomCode != null && roomCode != code) leaveInternal(removeRemote = true)
                status = Status.CONNECTING; statusDetail = appContext.getString(R.string.tgm_joining)
                val user = ensureAuth()
                val meta = db.getReference("rooms/$code/meta").get().await()
                if (!meta.exists()) {
                    status = Status.IDLE; statusDetail = ""
                    toast(appContext.getString(R.string.tgm_room_not_found))
                    return@launch
                }
                if (isBanned(code, user.uid)) {
                    status = Status.IDLE; statusDetail = ""
                    toast(appContext.getString(R.string.tgm_banned_here))
                    return@launch
                }
                hostUid = meta.child("hostUid").getValue(String::class.java)
                persistRoom(code, hostUid == user.uid)
                attach(code, user.uid)
                toast(appContext.getString(R.string.tgm_connected_to, code))
            } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
                fail(t)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Botón Conectar (después de haberte desconectado, o al abrir la app con sala guardada). */
    fun connect() {
        val code = roomCode ?: return
        if (_busy.value || status == Status.CONNECTED) return
        _busy.value = true
        scope.launch {
            try {
                status = Status.CONNECTING; statusDetail = "Conectando…"
                val user = ensureAuth()
                val meta = db.getReference("rooms/$code/meta").get().await()
                if (!meta.exists()) {
                    toast(appContext.getString(R.string.tgm_room_gone))
                    leaveInternal(removeRemote = false)
                    return@launch
                }
                if (isBanned(code, user.uid)) {
                    toast(appContext.getString(R.string.tgm_banned_here))
                    leaveInternal(removeRemote = false)
                    return@launch
                }
                hostUid = meta.child("hostUid").getValue(String::class.java)
                isHost = hostUid == user.uid
                attach(code, user.uid)
            } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
                fail(t)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Botón Desconectar: dejas de sincronizar, pero conservas la sala para volver. */
    fun disconnect() {
        val code = roomCode ?: return
        val uid = auth.currentUser?.uid
        if (isController) releaseControlNow()   // la sala queda libre y el siguiente de la cola toma el turno
        detach()
        if (uid != null) {
            // Queda offline (y sin "missing"); la lista de la sala ya no lo muestra.
            try {
                db.getReference("rooms/$code/members/$uid")
                    .updateChildren(mapOf<String, Any?>("online" to false, "missing" to null))
            } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
        }
        status = Status.DISCONNECTED
        statusDetail = appContext.getString(R.string.tgm_disconnected_hint)
        nowPlayingText = null; missingSongText = null; nowAddedByName = null
        uploadPrompt = null; transferText = null; transferProgress = null
    }

    /** Botón Reconectar: reinicia la conexión con Firebase y vuelve a sincronizar. */
    fun reconnect() {
        ensureServerOffsetListener()
        val code = roomCode ?: return
        if (_busy.value) return
        _busy.value = true
        scope.launch {
            try {
                status = Status.CONNECTING; statusDetail = "Reconectando…"
                detach()
                db.goOffline(); delay(400); db.goOnline()
                val user = ensureAuth()
                val meta = db.getReference("rooms/$code/meta").get().await()
                if (!meta.exists()) {
                    toast(appContext.getString(R.string.tgm_room_gone))
                    leaveInternal(removeRemote = false)
                    return@launch
                }
                if (isBanned(code, user.uid)) {
                    toast(appContext.getString(R.string.tgm_banned_here))
                    leaveInternal(removeRemote = false)
                    return@launch
                }
                hostUid = meta.child("hostUid").getValue(String::class.java)
                isHost = hostUid == user.uid
                lastHostPlaying = null
                attach(code, user.uid)
                toast("Reconectado")
            } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
                fail(t)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Salir de la sala del todo. Si eres anfitrión, la sala se cierra para todos. */
    fun leave() {
        scope.launch { leaveInternal(removeRemote = true) }
    }

    fun release() {
        playerManager.playInterceptor = null
        playerManager.skipInterceptor = null
        playerManager.onTrackEnded = null
        if (isController) releaseControlNow()
        detach()
        offsetListener?.let { try { db.getReference(".info/serverTimeOffset").removeEventListener(it) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);} }
        scope.cancel()
    }

    // ================= Conexión y listeners =================

    internal fun startPublishing() {
        // Publica al instante cuando cambia la canción, play/pausa o el id de pista…
        publishJobs += scope.launch {
            snapshotFlow {
                val s = playerManager.currentSong.value
                Triple(s?.let { songKey(it.title, it.artist) }, playerManager.isPlayingState.value, currentTrackId)
            }.collect { publishNow(); evaluateMissing() }
        }
        // …y cada 3 s para que los demás corrijan el desfase (y detecten saltos de barra).
        publishJobs += scope.launch {
            while (isActive) {
                delay(PUBLISH_EVERY_MS)
                if (isController && playerManager.isPlayingState.value) publishNow()
            }
        }
    }

    /** Solo publica quien tiene el control y está reproduciendo una canción de la sala. */
    internal fun publishNow() {
        if (!isController || !iHaveTrack) return
        val ref = stateRef ?: return
        val me = myUid() ?: return
        val trackId = currentTrackId ?: return
        val song = playerManager.currentSong.value ?: return
        // Si ya subí ESTA canción, los demás la descargan desde filePath.
        val filePath = uploadedPaths[songKey(song.title, song.artist)]
        val data = mutableMapOf<String, Any>(
            "title" to song.title,
            "artist" to song.artist,
            "duration" to playerManager.duration.coerceAtLeast(0L),
            "isPlaying" to playerManager.isPlayingState.value,
            "positionMs" to playerManager.currentPosition,
            "updatedAt" to ServerValue.TIMESTAMP,
            "trackId" to trackId,
            "addedBy" to me,
            "addedByName" to displayName()
        )
        if (filePath != null) data["filePath"] = filePath
        nowPlayingText = songDisplay(song.title, song.artist)
        nowAddedByName = displayName()
        ref.setValue(data)
    }

    // ================= Invitado: seguir al anfitrión =================

    internal fun findLocalSong(st: HostState): Song? = findLocalSong(st.title, st.artist, st.duration)

    internal fun findLocalSong(title: String, artist: String, duration: Long): Song? {
        val all = SongLibraryHolder.songs
        all.firstOrNull { songKey(it.title, it.artist) == songKey(title, artist) }?.let { return it }
        // Respaldo: mismo título y duración parecida (±3 s), por si el artista está escrito distinto.
        val t = normalize(title)
        return all.firstOrNull {
            normalize(it.title) == t && (duration <= 0L || abs(it.duration - duration) <= 3000L)
        }
    }

    internal enum class Claim { WON, LOST, ERROR }

    internal fun onlineUids(): Set<String> = members.filter { it.online }.map { it.uid }.toSet()

    /** Reproduce SIN pasar por el interceptor (lo usa la propia sala). */
    internal fun playLocal(song: Song) {
        bypassInterceptor = true
        try { playerManager.playSong(song, listOf(song)) } finally { bypassInterceptor = false }
    }

    /** Gancho de MusicPlayerManager.playSong: true = la sala se encargó (no reproducir aquí). */
    private fun onPlayRequested(song: Song): Boolean {
        if (bypassInterceptor) return false
        if (roomCode == null || status != Status.CONNECTED) return false
        if (!isOwner) { toast(appContext.getString(R.string.tgq_only_owners)); return true }
        if (isController) { playAsController(song); return true }
        scope.launch { claimOrEnqueue(song) }
        return true
    }

    /** Gancho de skipNext: el controlador salta; otro propietario vota; un oyente no puede. */
    private fun onSkipRequested(): Boolean {
        if (roomCode == null || status != Status.CONNECTED) return false
        if (!isOwner) { toast(appContext.getString(R.string.tgq_only_owners)); return true }
        if (isController) { scope.launch { advanceQueue() }; return true }
        if (controllerUid == null) return false      // sala libre: nada que votar
        toggleSkipVote()
        return true
    }

    /** Fin de canción (o repetición): si yo tengo el control, sigue la cola. */
    private fun onTrackEnded() {
        if (roomCode == null || status != Status.CONNECTED || !isController || !iHaveTrack) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAdvanceAt < 2500) return       // evita doble aviso (fin de pista + repetición)
        lastAdvanceAt = now
        scope.launch { advanceQueue() }
    }

    /** Elijo una canción sin tener el control: si la sala está libre la tomo; si no, va a la espera. */
    private suspend fun claimOrEnqueue(song: Song) {
        val code = roomCode ?: return
        val me = myUid() ?: return
        claiming = true
        try {
            when (claimTransaction(code, me)) {
                Claim.WON -> { controllerUid = me; playAsController(song) }
                Claim.LOST -> enqueue(song)
                Claim.ERROR -> {
                    // Casi seguro: las reglas de Firebase aún no tienen la versión con propietarios.
                    toast(appContext.getString(R.string.tgq_rules_hint))
                    playLocal(song)
                }
            }
        } finally {
            claiming = false
        }
    }

    internal suspend fun claimTransaction(code: String, me: String): Claim = suspendCoroutine { cont ->
        db.getReference("rooms/$code/meta/controllerUid").runTransaction(object : Transaction.Handler {
            override fun doTransaction(d: MutableData): Transaction.Result {
                return if (d.getValue(String::class.java) == null) { d.value = me; Transaction.success(d) }
                else Transaction.abort()
            }
            override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                cont.resume(when { error != null -> Claim.ERROR; committed -> Claim.WON; else -> Claim.LOST })
            }
        })
    }

    /** Cambia [path] de [from] a [to] solo si todavía vale [from] (relevos de control y de anfitrión). */
    internal suspend fun swapValue(path: String, from: String, to: String?): Boolean = suspendCoroutine { cont ->
        db.getReference(path).runTransaction(object : Transaction.Handler {
            override fun doTransaction(d: MutableData): Transaction.Result {
                return if (d.getValue(String::class.java) == from) { d.value = to; Transaction.success(d) }
                else Transaction.abort()
            }
            override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                cont.resume(error == null && committed)
            }
        })
    }

    private var currentTrackKey: String? = null

    /** Soy el controlador: esta canción es MÍA y la publico para todos. */
    internal fun playAsController(song: Song) {
        val key = songKey(song.title, song.artist)
        val prevKey = currentTrackKey
        if (prevKey != null && prevKey != key) scope.launch { cleanupUpload(prevKey) }
        currentTrackKey = key
        iHaveTrack = true
        lastAdvanceAt = SystemClock.elapsedRealtime()
        playLocal(song)
        currentTrackId = UUID.randomUUID().toString()   // después de playLocal: se publica con la canción nueva
        nowPlayingText = songDisplay(song.title, song.artist)
        nowAddedByName = displayName()
        missingSongText = null; reportMissing(null)
        latestHostState = null
        clearSkipVotes()
    }

    /** Añade mi canción a la lista de espera (queda al final). */
    internal suspend fun enqueue(song: Song, silent: Boolean = false): Boolean {
        val code = roomCode ?: return false
        val me = myUid() ?: return false
        if (queue.size >= TogetherQueueLogic.MAX_QUEUE) {
            toast(appContext.getString(R.string.tgq_queue_full, TogetherQueueLogic.MAX_QUEUE)); return false
        }
        try {
            val pos = TogetherQueueLogic.positionBetween(queue.maxOfOrNull { it.pos }, null)
            val ref = db.getReference("rooms/$code/queue").push()
            val id = ref.key ?: return false
            myQueuedSongs[id] = song
            ref.setValue(
                mapOf(
                    "title" to song.title.take(200),
                    "artist" to song.artist.take(200),
                    "duration" to song.duration,
                    "addedBy" to me,
                    "addedByName" to displayName(),
                    "pos" to pos,
                    "addedAt" to ServerValue.TIMESTAMP
                )
            ).await()
            if (!silent) toast(appContext.getString(R.string.tgq_added_to_queue, song.title))
            return true
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            fail(t)
            return false
        }
    }

    /**
     * Termina la canción actual y sigue la cola. Solo lo ejecuta el controlador.
     *  - Si la siguiente (de un autor conectado) es mía: la reproduzco.
     *  - Si es de otro: le paso el control (solo él tiene el archivo).
     *  - Si no hay nadie: la sala queda libre.
     */
    internal suspend fun advanceQueue() {
        if (advancing) return
        advancing = true
        try {
            val me = myUid() ?: return
            if (roomCode == null || !isController) return
            cleanupUpload(currentTrackKey); currentTrackKey = null
            clearSkipVotes()
            val skipped = mutableSetOf<String>()
            while (true) {
                val items = queue.filter { it.id !in skipped }
                val idx = TogetherQueueLogic.firstPlayableIndex(items.map { it.addedBy }, onlineUids())
                if (idx < 0) { playerManager.pause(); playerManager.seekTo(0); releaseControlNow(); return }
                val next = items[idx]
                if (next.addedBy == me) {
                    val song = myQueuedSongs[next.id] ?: findLocalSong(next.title, next.artist, next.duration)
                    removeQueueItem(next.id)
                    if (song == null) {
                        skipped += next.id
                        toast(appContext.getString(R.string.tgq_song_not_found, next.title))
                        continue
                    }
                    playAsController(song)
                    return
                }
                handOff(next.addedBy)
                return
            }
        } finally {
            advancing = false
        }
    }

    /** Me pasaron el control sin canción en curso: toca la primera de la cola que me corresponda. */
    internal suspend fun takeTurn() {
        if (!isController || iHaveTrack || claiming || advancing) return
        advanceQueue()
    }

    private suspend fun handOff(toUid: String) {
        val code = roomCode ?: return
        val me = myUid() ?: return
        // Antes de soltar el control limpio lo publicado: nadie debe seguir una canción que ya terminó.
        try { db.getReference("rooms/$code/state").removeValue() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
        if (swapValue("rooms/$code/meta/controllerUid", me, toUid)) {
            iHaveTrack = false; lastHostPlaying = null; lastRequestedKey = null
            playerManager.pause()
        }
    }

    /** Suelto el control (sala libre). No espera respuesta: sirve también al salir o desconectar. */
    internal fun releaseControlNow() {
        val code = roomCode ?: return
        if (!isController) return
        iHaveTrack = false; lastHostPlaying = null; lastRequestedKey = null
        nowPlayingText = null; nowAddedByName = null
        try {
            db.getReference("rooms/$code/state").removeValue()
            db.getReference("rooms/$code/skipVotes").removeValue()
            db.getReference("rooms/$code/meta/controllerUid").removeValue()
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            Log.w(TAG, "No se pudo soltar el control", t)
        }
    }

    /** Propietario (no controlador): vota para saltar la canción actual, o retira su voto. */
    fun toggleSkipVote() = toggleSkipVoteImpl()

    /** Quitar de la cola: cada quien lo suyo; el anfitrión puede quitar cualquiera. */
    fun removeFromQueue(item: QueueItem) = removeFromQueueImpl(item)

    /** Arrastrar: mueve el elemento [from] al lugar [to] (solo propietarios). */
    fun moveQueueItem(from: Int, to: Int) = moveQueueItemImpl(from, to)

    fun addOwner(uid: String) = addOwnerImpl(uid)

    fun removeOwner(uid: String) = removeOwnerImpl(uid)

    /** La pantalla del chat avisa si está abierta: al abrirla se borran los no leídos y la notificación. */
    fun setChatOpen(visible: Boolean) = setChatOpenImpl(visible)

    /**
     * Envía [text] al chat de la sala. Si [replyTo] no es null, el mensaje va como respuesta a ese mensaje
     * (se guarda quién lo escribió y una copia recortada de su texto). Devuelve true si se mandó.
     */
    fun sendChat(text: String, replyTo: ChatMessage? = null): Boolean = sendChatImpl(text, replyTo)

    /** Cada quien borra lo suyo; los propietarios pueden borrar cualquier mensaje (no los avisos del sistema). */
    fun canDeleteChat(m: ChatMessage): Boolean = canDeleteChatImpl(m)

    fun deleteChat(m: ChatMessage) = deleteChatImpl(m)

    /** Un propietario puede expulsar/perdonar del chat a quien no sea propietario ni él mismo. */
    fun canModerateChat(m: ChatMessage): Boolean = canModerateChatImpl(m)

    /** Expulsa (muted = true) o perdona (false) a [m].uid del chat y deja un aviso discreto. */
    fun setChatMuted(m: ChatMessage, muted: Boolean) = setChatMutedImpl(m, muted)

    fun kickMember(uid: String) = kickMemberImpl(uid)

    /** Cambio de anfitrión: el elegido pasa a ser propietario (si no lo era) y anfitrión. */
    fun transferHost(uid: String) = transferHostImpl(uid)

    /** El anfitrión pulsó "Subir". */
    fun confirmUpload() = confirmUploadImpl()

    /** El anfitrión pulsó "Ahora no" (no se vuelve a preguntar por esa canción). */
    fun dismissUploadPrompt() = dismissUploadPromptImpl()

    private suspend fun ensureAuth(): com.google.firebase.auth.FirebaseUser {
        auth.currentUser?.let { return it }
        // 1) Con tu cuenta de Google (si ya iniciaste sesión en la app).
        try {
            val token = com.music.musicflame.data.freshGoogleIdToken(appContext)
            if (token != null) {
                val cred = GoogleAuthProvider.getCredential(token, null)
                auth.signInWithCredential(cred).await().user?.let { return it }
            }
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            Log.w(TAG, "Auth con Google falló, uso anónimo", t)
        }
        // 2) Respaldo: sesión anónima (hay que activarla en Firebase → Authentication).
        return auth.signInAnonymously().await().user
            ?: throw IllegalStateException(appContext.getString(R.string.tgm_firebase_signin_failed))
    }

    internal fun displayName() = userName.trim().take(40).ifBlank { appContext.getString(R.string.tgm_guest) }

    // Por defecto: el nombre que puso en el asistente de primer uso (editable aquí), luego Google, luego "Invitado".
    private fun defaultName(): String =
        com.music.musicflame.data.SettingsStore.get(appContext).getString("user_display_name", "")?.trim().orEmpty()
            .ifBlank { GoogleSignIn.getLastSignedInAccount(appContext)?.displayName ?: appContext.getString(R.string.tgm_guest) }

    /** Si el usuario aún no editó su nombre aquí, vuelve a tomar el del asistente de primer uso. */
    fun refreshDefaultName() {
        if (prefs.getString(KEY_NAME, null) == null) userName = defaultName()
    }

    internal fun persistRoom(code: String, host: Boolean) {
        roomCode = code; isHost = host
        prefs.edit().putString(KEY_ROOM, code).putBoolean(KEY_IS_HOST, host).apply()
    }

    internal fun fail(t: Throwable, friendly: String? = null) {
        com.music.musicflame.data.AppLog.e(TAG, com.music.musicflame.data.LogText.of("e_together"), t)
        val msg = friendly ?: when {
            t.message?.contains("permission denied", true) == true ->
                appContext.getString(R.string.tgm_firebase_denied)
            t.message?.contains("network", true) == true -> appContext.getString(R.string.tgm_no_internet)
            else -> t.message ?: appContext.getString(R.string.tgm_unknown_error_cap)
        }
        status = if (roomCode != null) Status.DISCONNECTED else Status.ERROR
        statusDetail = msg
        toast(msg)
    }

    private fun generateCode(): String {
        val rnd = SecureRandom()
        return buildString { repeat(CODE_LEN) { append(ALPHABET[rnd.nextInt(ALPHABET.length)]) } }
    }

    companion object {
        internal const val TAG = "MusicFlameTogether"
        private const val DB_URL = "https://musicflame-x-789-default-rtdb.firebaseio.com"
        private const val KEY_NAME = "user_name"
        internal const val KEY_ROOM = "room_code"
        internal const val KEY_IS_HOST = "is_host"
        internal const val KEY_UPLOADED = "uploaded_paths"
        internal const val DOWNLOAD_DIR = "together"
        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // sin 0/O/1/I para no confundir
        private const val CODE_LEN = 6
        const val MAX_MEMBERS = 8
        /** Nombre actual de En compañía (el que ven los demás y el que da forma al blobatar). */
        fun currentName(context: Context): String {
            val guest = context.getString(R.string.tgm_guest)
            val saved = context.getSharedPreferences("together_prefs", Context.MODE_PRIVATE).getString(KEY_NAME, null)
            val global = com.music.musicflame.data.SettingsStore.get(context).getString("user_display_name", "")?.trim().orEmpty()
            return (saved ?: global.ifBlank { null } ?: GoogleSignIn.getLastSignedInAccount(context)?.displayName ?: guest).trim().ifBlank { guest }
        }
        /** Instancia activa, para que los botones de la notificación lleguen al manager. */
        @Volatile var current: TogetherManager? = null
        internal const val CHAT_LIMIT = 100              // mensajes que se cargan/muestran
        internal const val CHAT_MAX_CHARS = 300
        internal const val CHAT_REPLY_PREVIEW_CHARS = 100   // tope de la cita (igual en firebase/database.rules.json)
        internal const val CHAT_MIN_INTERVAL_MS = 700L
        const val MAX_OWNERS = 4                  // máximo 4 propietarios: el anfitrión + 3 más
        /** Página que abre la app con el código (ver docs/sala/index.html; hay que activar GitHub Pages). */
        const val WEB_LINK_BASE = "https://shimuronaga.github.io/MusicFlame/sala/#"
        private const val PUBLISH_EVERY_MS = 3000L
        internal const val DRIFT_LIMIT_MS = 1500L
        internal const val TAKEOVER_GRACE_MS = 8000L    // espera antes de relevar a un controlador caído
        internal const val PROMOTION_GRACE_MS = 8000L   // espera antes de ascender si el anfitrión se cae
        internal const val OVERFLOW_GRACE_MS = 5000L    // margen antes de expulsar a quien sobra del tope de miembros

        /** Formato de un código de sala: 6 caracteres del ALPHABET (sin 0/O/1/I). */
        private val CODE_REGEX = Regex("^[A-HJ-NP-Z2-9]{6}$")

        /** true si [code] tiene exactamente el formato de un código de sala. */
        fun isValidCode(code: String): Boolean = CODE_REGEX.matches(code)

        /**
         * Código de un enlace musicflame://sala/ABC123, o null si no es válido. Es ESTRICTO: no limpia ni
         * "arregla" caracteres (a diferencia de [parseCode]); un enlace mal formado simplemente se ignora.
         */
        fun parseDeepLinkCode(segment: String?): String? =
            segment?.trim()?.uppercase()?.takeIf { isValidCode(it) }

        /** Acepta el código solo o el enlace musicflame://sala/ABC123. */
        fun parseCode(input: String): String =
            input.trim().substringAfterLast('/').substringBefore('?').uppercase().filter { it.isLetterOrDigit() }

        private fun songDisplay(title: String, artist: String) = if (artist.isBlank()) title else "$title – $artist"
        private fun normalize(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        internal fun songKey(title: String, artist: String) = normalize(title) + "|" + normalize(artist)
    }
}