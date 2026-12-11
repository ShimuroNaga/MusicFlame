package com.music.musicflame.wrapped

import com.music.musicflame.R
import androidx.annotation.StringRes
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.music.musicflame.data.Song
import com.music.musicflame.data.SongLibraryHolder
import com.music.musicflame.data.StatsRepository
import com.music.musicflame.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** Checkpoint del año: 1/4 (1 abr), mitad (1 jul), 3/4 (1 oct), fin de año (1 dic). */
enum class WrappedCheckpoint(val month: Int, @StringRes val labelRes: Int) {
    QUARTER(4, R.string.wr_cp_quarter), HALF(7, R.string.wr_cp_half),
    THREE_QUARTERS(10, R.string.wr_cp_three_quarters), YEAR_END(12, R.string.wr_cp_year_end)
}

data class WrappedSong(val song: Song, val plays: Int, val minutes: Long, val hours: Double)
data class WrappedArtist(val name: String, val plays: Int, val minutes: Long, val albums: Int)
data class WrappedGenre(val name: String, val plays: Int)

data class WrappedData(
    val year: Int,
    val checkpoint: WrappedCheckpoint?,
    val totalMinutes: Long,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val totalPlays: Int,
    val top5: List<WrappedSong>,
    val top20: List<WrappedSong>,
    val topArtists: List<WrappedArtist>,
    val topGenres: List<WrappedGenre>,
    /** true = no había historial con fechas; se usaron los totales de toda la vida (song_stats). */
    val isLifetimeFallback: Boolean
)

data class WrappedUiState(
    val loading: Boolean = true,
    val data: WrappedData? = null
)

/** El Wrapped aparece solo en los meses de checkpoint: abril, julio, octubre y diciembre. */
fun isWrappedSeason(today: LocalDate = LocalDate.now()): Boolean =
    WrappedCheckpoint.entries.any { it.month == today.monthValue }

/**
 * Apertura automática: la primera vez que se abre la app en un mes de checkpoint (desde el día 1),
 * una sola vez por mes. Sin botón: no hay forma de abrirlo a mano salvo el botón Admin del dueño.
 */
object WrappedAutoOpen {
    private const val KEY = "wrapped_last_shown_key"

    /** Clave del mes pendiente ("2026-12") o null si no es temporada o ya se mostró este mes. */
    fun pendingKey(context: android.content.Context, today: LocalDate = LocalDate.now()): String? {
        if (!isWrappedSeason(today)) return null
        val key = "${today.year}-${today.monthValue}"
        val prefs = com.music.musicflame.data.SettingsStore.get(context)
        return if (prefs.getString(KEY, null) == key) null else key
    }

    fun markShown(context: android.content.Context, key: String) {
        com.music.musicflame.data.SettingsStore.get(context).edit().putString(KEY, key).apply()
    }
}

class WrappedViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(WrappedUiState())
    val state: StateFlow<WrappedUiState> = _state.asStateFlow()

    init { load() }

    fun load(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { compute(today) }
            _state.value = WrappedUiState(loading = false, data = data)
        }
    }

    /** Igual que [load] pero esperable: devuelve los datos ya calculados (para decidir la apertura automática). */
    suspend fun reload(today: LocalDate = LocalDate.now()): WrappedData {
        val data = withContext(Dispatchers.IO) { compute(today) }
        _state.value = WrappedUiState(loading = false, data = data)
        return data
    }

    /** Último checkpoint ya alcanzado este año (null si todavía no llega el 1 de abril). */
    private fun checkpointFor(today: LocalDate): WrappedCheckpoint? =
        WrappedCheckpoint.entries.lastOrNull { today >= LocalDate.of(today.year, it.month, 1) }

    private suspend fun compute(today: LocalDate): WrappedData {
        val ctx = getApplication<Application>()
        val zone = ZoneId.systemDefault()
        val from = LocalDate.of(today.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = System.currentTimeMillis()

        // 1) Reproducciones por canción dentro del año (hasta hoy).
        val dao = AppDatabase.getInstance(ctx).playEventDao()
        var fallback = false
        var plays: Map<Long, Int> = dao.playsBySong(from, to).associate { it.songId to it.plays }

        // 2) Usuarios que actualizan: aún no hay historial con fechas -> totales de toda la vida.
        if (plays.isEmpty() && dao.count() == 0) {
            plays = StatsRepository(ctx).getAllStats()
                .filterValues { it.playCount > 0 }
                .mapValues { it.value.playCount }
            fallback = plays.isNotEmpty()
        }

        // 3) Unir con la biblioteca (artista/álbum/género/duración). Canciones borradas se omiten.
        val byId = SongLibraryHolder.songs.associateBy { it.id }
        val rows = plays.mapNotNull { (id, n) -> byId[id]?.let { it to n } }

        fun minutesOf(s: Song, n: Int) = s.duration * n / 60_000L          // duración en ms
        fun hoursOf(s: Song, n: Int) = n * (s.duration / 1000.0) / 3600.0

        val ranked = rows
            .sortedWith(compareByDescending<Pair<Song, Int>> { it.second }.thenByDescending { it.first.duration })
            .map { (s, n) -> WrappedSong(s, n, minutesOf(s, n), hoursOf(s, n)) }

        val artists = rows.groupBy { it.first.artist.trim() }
            .filterKeys { it.isNotBlank() && !it.equals("<unknown>", true) }
            .map { (name, list) ->
                WrappedArtist(
                    name = name,
                    plays = list.sumOf { it.second },
                    minutes = list.sumOf { minutesOf(it.first, it.second) },
                    albums = list.map { it.first.album }.distinct().size
                )
            }
            .sortedWith(compareByDescending<WrappedArtist> { it.plays }.thenByDescending { it.minutes })

        val genres = rows.mapNotNull { (s, n) ->
            s.genre?.trim()?.takeIf { it.isNotBlank() && !it.equals("<unknown>", true) && !it.equals("unknown", true) }
                ?.let { it to n }
        }.groupBy({ it.first }, { it.second })
            .map { (g, ns) -> WrappedGenre(g, ns.sum()) }
            .sortedByDescending { it.plays }

        return WrappedData(
            year = today.year,
            checkpoint = checkpointFor(today),
            totalMinutes = ranked.sumOf { it.minutes },
            uniqueSongs = ranked.size,
            uniqueArtists = artists.size,
            totalPlays = ranked.sumOf { it.plays },
            top5 = ranked.take(5),
            top20 = ranked.take(20),
            topArtists = artists.take(5),
            topGenres = genres.take(6),
            isLifetimeFallback = fallback
        )
    }
}
