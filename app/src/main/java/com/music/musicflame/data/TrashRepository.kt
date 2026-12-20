package com.music.musicflame.data

import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import com.music.musicflame.R

data class TrashedSong(
    val song: Song,
    val deletedAt: Long
)

data class TrashedPlaylist(
    val playlist: Playlist,
    val deletedAt: Long
)

class TrashRepository(private val context: Context) { // Hacemos el context accesible en toda la clase
    private val prefs = context.getSharedPreferences("trash", Context.MODE_PRIVATE)
    private val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000

    companion object {
        // Caché en memoria compartida por todas las instancias (se crean varias: SongScreen, MixScreen,
        // FullScreenPlayer, MainActivity). Antes cada getTrash() leía SharedPreferences y parseaba el
        // JSON completo en el hilo principal. Solo esta clase escribe "trash", así que se mantiene
        // sincronizada en saveTrash().
        @Volatile private var cachedTrash: List<TrashedSong>? = null

        // Estado observable por Compose: cualquier pantalla que lea [trashedSongsState] o
        // [trashedIdsState] se recompone al instante cuando se mueve/restaura/borra algo. Antes
        // TrashScreen y SongScreen copiaban la papelera una sola vez y no se enteraban de los cambios.
        private val trashState = mutableStateOf<List<TrashedSong>>(emptyList())
        private val trashIdsState = mutableStateOf<Set<Long>>(emptySet())
        @Volatile private var stateSeeded = false

        // Escritura a disco en segundo plano y COALESCIDA: antes cada cambio armaba el JSON de toda la
        // papelera (cientos de canciones) en el hilo principal, y borrar/restaurar de una en una lo repetía
        // N veces (O(n²)) = trabones. Ahora el estado en memoria se publica al instante y solo la última
        // versión pendiente se serializa y guarda en un hilo aparte.
        private val persistExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "trash-persist").apply { isDaemon = true } }
        private val pendingPersist = AtomicReference<List<TrashedSong>?>(null)

        /** Canciones en papelera (leerlo dentro de un @Composable te suscribe a cambios). */
        val trashedSongsState: List<TrashedSong> get() = trashState.value

        /** IDs de canciones en papelera, como Set para búsquedas O(1). */
        val trashedIdsState: Set<Long> get() = trashIdsState.value

        private fun publish(list: List<TrashedSong>) {
            trashState.value = list
            trashIdsState.value = list.mapTo(HashSet(list.size * 2)) { it.song.id }
            stateSeeded = true
        }
    }

    /** Siembra el estado observable la primera vez (lee la caché/JSON una sola vez). */
    fun ensureObservable() {
        if (!stateSeeded) publish(getTrash())
    }

    fun getTrash(): List<TrashedSong> {
        cachedTrash?.let { return it }
        return synchronized(Companion) {
            cachedTrash ?: parseTrash().also { cachedTrash = it }
        }
    }

    private fun parseTrash(): List<TrashedSong> {
        val json = prefs.getString("trash", "[]") ?: "[]"
        val array = JSONArray(json)
        val result = mutableListOf<TrashedSong>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                TrashedSong(
                    song = Song(
                        id = obj.getLong("id"),
                        title = obj.getString("title"),
                        artist = obj.getString("artist"),
                        duration = obj.getLong("duration"),
                        path = obj.getString("path")
                    ),
                    deletedAt = obj.getLong("deletedAt")
                )
            )
        }
        return result
    }

    // --- NUEVO MÉTODO INTELIGENTE PARA LA SELECCIÓN MÚLTIPLE ---
    fun moveToTrash(songs: List<Song>) {
        if (songs.isEmpty()) return

        val trash = getTrash().toMutableList()
        var movedCount = 0
        val now = System.currentTimeMillis()

        val already = trash.mapTo(HashSet()) { it.song.id }
        songs.forEach { song ->
            if (already.add(song.id)) {
                trash.add(TrashedSong(song, now))
                movedCount++
            }
        }

        saveTrash(trash)

        // El mismo repositorio se encarga de avisar al usuario
        Toast.makeText(context, context.getString(R.string.trash_songs_moved, movedCount), Toast.LENGTH_SHORT).show()
    }

    fun addToTrash(song: Song) {
        val trash = getTrash().toMutableList()
        if (trash.none { it.song.id == song.id }) {
            trash.add(TrashedSong(song, System.currentTimeMillis()))
            saveTrash(trash)
        }
    }

    fun deleteFromTrash(songId: Long) {
        val items = getTrash().filter { it.song.id != songId }
        saveTrash(items)
    }

    fun restoreSong(songId: Long) {
        deleteFromTrash(songId)
    }

    /** Restaura varias de una sola vez (una sola escritura, no una por canción). */
    fun restoreSongs(songIds: Collection<Long>) = forget(songIds)

    // --- BORRADO PERMANENTE (Android 11+, minSdk 31) ---
    // CAUSA DEL BUG "el botón en vez de borrar la regresa": con scoped storage la app solo tiene
    // READ_MEDIA_AUDIO, así que File.delete() y ContentResolver.delete() sobre audios de otras
    // apps fallan (SecurityException o false). Antes ese error se tragaba y el registro se
    // quitaba igual de la papelera: el archivo seguía en disco y la canción reaparecía en la
    // librería. Ahora el borrado real lo hace el sistema con MediaStore.createDeleteRequest
    // (TrashScreen) y aquí SOLO se quita el registro cuando el archivo ya no existe.

    /** IDs (de [songIds]) que todavía existen en MediaStore. */
    fun existingMediaIds(songIds: Collection<Long>): Set<Long> {
        val found = mutableSetOf<Long>()
        songIds.distinct().chunked(400).forEach { chunk ->
            val marks = chunk.joinToString(",") { "?" }
            try {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media._ID} IN ($marks)",
                    chunk.map { it.toString() }.toTypedArray(),
                    null
                )?.use { c -> while (c.moveToNext()) found.add(c.getLong(0)) }
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                // Si no se puede consultar, se asume que existen: no se quita nada de la papelera.
                found.addAll(chunk)
            }
        }
        return found
    }

    /** Quita de la papelera los registros de canciones que YA fueron borradas del dispositivo. */
    fun forget(songIds: Collection<Long>) {
        if (songIds.isEmpty()) return
        val gone = songIds.toSet()
        saveTrash(getTrash().filter { it.song.id !in gone })
    }

    fun purgeExpired() {
        val now = System.currentTimeMillis()
        val trash = getTrash()
        val expired = trash.filter { now - it.deletedAt > thirtyDaysMs }
        // Solo se olvida lo que de verdad se pudo borrar (o ya no existía). Lo que el sistema no
        // deja borrar sin confirmación se queda en la papelera hasta que el usuario lo confirme.
        val purged = expired.filter { item ->
            val file = File(item.song.path)
            !file.exists() || file.delete()
        }.map { it.song.id }.toSet()
        if (purged.isNotEmpty()) saveTrash(trash.filter { it.song.id !in purged })

        // Playlists en papelera: solo se limpia la entrada, NUNCA se tocan las canciones
        val trashPlaylists = getTrashedPlaylists()
        saveTrashedPlaylists(trashPlaylists.filter { now - it.deletedAt <= thirtyDaysMs })
    }

    // --- PAPELERA DE PLAYLISTS (solo borra el contenedor, jamás las canciones dentro) ---
    fun getTrashedPlaylists(): List<TrashedPlaylist> {
        val json = prefs.getString("trash_playlists", "[]") ?: "[]"
        val array = JSONArray(json)
        val result = mutableListOf<TrashedPlaylist>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val songIds = mutableListOf<Long>()
            val songsArray = obj.getJSONArray("songIds")
            for (j in 0 until songsArray.length()) songIds.add(songsArray.getLong(j))
            result.add(
                TrashedPlaylist(
                    playlist = Playlist(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        songIds = songIds,
                        customCoverUri = if (obj.has("customCoverUri")) obj.getString("customCoverUri") else null
                    ),
                    deletedAt = obj.getLong("deletedAt")
                )
            )
        }
        return result
    }

    fun trashPlaylist(playlist: Playlist) {
        val trash = getTrashedPlaylists().toMutableList()
        if (trash.none { it.playlist.id == playlist.id }) {
            trash.add(TrashedPlaylist(playlist, System.currentTimeMillis()))
            saveTrashedPlaylists(trash)
        }
    }

    fun restorePlaylistFromTrash(playlistId: String) {
        val items = getTrashedPlaylists().filter { it.playlist.id != playlistId }
        saveTrashedPlaylists(items)
    }

    fun deletePlaylistPermanently(playlistId: String) {
        val items = getTrashedPlaylists().filter { it.playlist.id != playlistId }
        saveTrashedPlaylists(items)
    }

    private fun saveTrashedPlaylists(trash: List<TrashedPlaylist>) {
        val array = JSONArray()
        trash.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.playlist.id)
            obj.put("name", item.playlist.name)
            if (item.playlist.customCoverUri != null) obj.put("customCoverUri", item.playlist.customCoverUri)
            val songs = JSONArray()
            item.playlist.songIds.forEach { songs.put(it) }
            obj.put("songIds", songs)
            obj.put("deletedAt", item.deletedAt)
            array.put(obj)
        }
        prefs.edit().putString("trash_playlists", array.toString()).apply()
    }

    fun daysRemaining(deletedAt: Long): Int {
        val elapsed = System.currentTimeMillis() - deletedAt
        val remaining = thirtyDaysMs - elapsed
        return (remaining / (24 * 60 * 60 * 1000)).toInt().coerceAtLeast(0)
    }

    private fun saveTrash(trash: List<TrashedSong>) {
        val snapshot = trash.toList()
        cachedTrash = snapshot
        publish(snapshot) // la UI se entera YA, sin esperar al disco
        pendingPersist.set(snapshot)
        persistExecutor.execute {
            val latest = pendingPersist.getAndSet(null) ?: return@execute // otro ejecutor ya guardó la más nueva
            val array = JSONArray()
            latest.forEach { item ->
                val obj = JSONObject()
                obj.put("id", item.song.id)
                obj.put("title", item.song.title)
                obj.put("artist", item.song.artist)
                obj.put("duration", item.song.duration)
                obj.put("path", item.song.path)
                obj.put("deletedAt", item.deletedAt)
                array.put(obj)
            }
            prefs.edit().putString("trash", array.toString()).apply()
        }
    }
}
