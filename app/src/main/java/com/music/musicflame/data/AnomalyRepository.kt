package com.music.musicflame.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tipo de problema que "Búsqueda de anomalías" (Ajustes > Canciones) puede
 * detectar para una canción. El `name` de cada entrada es lo que se persiste
 * tal cual en el JSON guardado (ver AnomalyRepository), así que no se debe
 * renombrar un valor existente sin migrar los datos ya guardados en
 * SharedPreferences de usuarios que ya hayan corrido un análisis.
 */
enum class AnomalyType(@androidx.annotation.StringRes val labelRes: Int) {
    CORRUPT_ARTWORK(com.music.musicflame.R.string.anomaly_corrupt_artwork),
    SUSPICIOUS_METADATA(com.music.musicflame.R.string.anomaly_suspicious_metadata),
    UNSUPPORTED_FORMAT(com.music.musicflame.R.string.anomaly_unsupported_format),
    ZERO_OR_TRUNCATED_DURATION(com.music.musicflame.R.string.anomaly_zero_duration),
    POSSIBLE_DUPLICATE(com.music.musicflame.R.string.anomaly_possible_duplicate)
}

/**
 * Resultado guardado de la última vez que se analizó una canción puntual:
 * qué problemas se encontraron (`types`), cuáles decidió ignorar el usuario
 * (`ignoredTypes`), y la "huella" del archivo físico (tamaño + fecha de
 * modificación) en el momento del análisis — es lo que AnomalyScanner usa
 * para decidir si hace falta volver a tocar el disco la próxima vez.
 */
data class AnomalyRecord(
    val songId: Long,
    val path: String,
    val title: String,
    val artist: String,
    val types: Set<AnomalyType>,
    val ignoredTypes: Set<AnomalyType> = emptySet(),
    val fileSize: Long,
    val fileLastModified: Long,
    val lastScannedAt: Long
) {
    /** Problemas realmente visibles en la UI: los detectados menos los que el usuario ya ignoró. */
    val visibleTypes: Set<AnomalyType> get() = types - ignoredTypes
}

/**
 * Guarda y lee, en SharedPreferences (como JSON), el resultado del último
 * análisis de "Búsqueda de anomalías", indexado por la ruta física de cada
 * canción — mismo patrón que ArtworkCacheRepository/SongCustomizationRepository.
 *
 * Por qué existe: escanear TODA la biblioteca (decodificar carátulas
 * embebidas, leer tags con jaudiotagger, etc.) es trabajo de IO pesado.
 * Guardando acá el tamaño+fecha de modificación con el que se analizó cada
 * archivo (además del título/artista efectivos que se usaron), la próxima
 * vez que el usuario presione "Buscar anomalías" AnomalyScanner puede
 * saltarse por completo cualquier canción que no haya cambiado desde el
 * último análisis y reutilizar directamente el resultado guardado, en vez
 * de re-escanear toda la biblioteca desde cero cada vez.
 */
class AnomalyRepository(context: Context) {
    private val prefs = context.getSharedPreferences("anomaly_scan_results", Context.MODE_PRIVATE)

    init {
        prefsRef = prefs
    }

    // Los resultados viven en memoria (se parsea el JSON UNA vez por proceso) y se guardan en
    // segundo plano con debounce. Antes cada get()/ignore() re-parseaba TODO el JSON y cada
    // escritura lo reserializaba completo.
    private companion object {
        const val KEY_MAP = "records_map"

        @Volatile private var prefsRef: SharedPreferences? = null
        @Volatile private var cache: MutableMap<String, AnomalyRecord>? = null
        private val lock = Any()
        private val writer = DebouncedTask(1000L) { persistNow() }

        private fun persistNow() {
            val p = prefsRef ?: return
            val snapshot = synchronized(lock) { cache?.toMap() } ?: return
            val obj = JSONObject()
            snapshot.forEach { (path, record) -> obj.put(path, record.toJson()) }
            try {
                p.edit().putString(KEY_MAP, obj.toString()).apply()
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                // Si no se pudo guardar, la próxima vez simplemente se vuelve a analizar.
            }
        }

        private fun AnomalyRecord.toJson(): JSONObject {
            val obj = JSONObject()
            obj.put("songId", songId)
            obj.put("title", title)
            obj.put("artist", artist)
            obj.put("types", JSONArray(types.map { it.name }))
            obj.put("ignoredTypes", JSONArray(ignoredTypes.map { it.name }))
            obj.put("fileSize", fileSize)
            obj.put("fileLastModified", fileLastModified)
            obj.put("lastScannedAt", lastScannedAt)
            return obj
        }
    }

    // Debe llamarse con [lock] tomado.
    private fun memory(): MutableMap<String, AnomalyRecord> {
        cache?.let { return it }
        val result = HashMap<String, AnomalyRecord>()
        val json = prefs.getString(KEY_MAP, null)
        if (json != null) {
            try {
                val obj = JSONObject(json)
                obj.keys().forEach { path ->
                    val entry = obj.optJSONObject(path) ?: return@forEach
                    entry.toRecord(path)?.let { result[path] = it }
                }
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                result.clear()
            }
        }
        cache = result
        return result
    }

    /** Todos los resultados guardados, indexados por ruta física del archivo (copia). */
    fun getAll(): Map<String, AnomalyRecord> = synchronized(lock) { HashMap(memory()) }

    fun get(path: String): AnomalyRecord? = synchronized(lock) { memory()[path] }

    /**
     * Guarda/actualiza el resultado de un análisis reciente para varias canciones a la vez
     * (una sola escritura a disco, diferida, en vez de una por canción).
     */
    fun saveAll(records: List<AnomalyRecord>) {
        if (records.isEmpty()) return
        synchronized(lock) {
            val m = memory()
            records.forEach { record -> m[record.path] = record }
        }
        writer.request()
    }

    /** Marca un tipo de problema puntual como ignorado para una canción (no borra el registro, solo lo oculta). */
    fun ignore(path: String, type: AnomalyType) {
        val changed = synchronized(lock) {
            val m = memory()
            val existing = m[path]
            if (existing == null || type in existing.ignoredTypes) {
                false // no existe, o ya estaba ignorado: no reescribas por gusto
            } else {
                m[path] = existing.copy(ignoredTypes = existing.ignoredTypes + type)
                true
            }
        }
        // Acción explícita del usuario: se guarda ya, no dentro de la ventana del debounce.
        if (changed) writer.flushNow()
    }

    /**
     * Quita del cache las canciones que ya no existen en la biblioteca actual
     * (se borraron o se movieron), para que los resultados guardados no
     * sigan arrastrando para siempre entradas de archivos fantasma.
     */
    fun pruneMissing(currentPaths: Set<String>) {
        val changed = synchronized(lock) {
            val m = memory()
            val before = m.size
            m.keys.retainAll(currentPaths)
            m.size != before
        }
        if (changed) writer.request()
    }

    private fun JSONObject.toRecord(path: String): AnomalyRecord? {
        return try {
            AnomalyRecord(
                songId = optLong("songId"),
                path = path,
                title = optString("title"),
                artist = optString("artist"),
                types = optJSONArray("types").toTypeSet(),
                ignoredTypes = optJSONArray("ignoredTypes").toTypeSet(),
                fileSize = optLong("fileSize"),
                fileLastModified = optLong("fileLastModified"),
                lastScannedAt = optLong("lastScannedAt")
            )
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            null
        }
    }

    private fun JSONArray?.toTypeSet(): Set<AnomalyType> {
        if (this == null) return emptySet()
        val result = mutableSetOf<AnomalyType>()
        for (i in 0 until length()) {
            try {
                result.add(AnomalyType.valueOf(getString(i)))
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                // Tipo desconocido (ej. guardado por una versión futura de la app); se ignora sin romper el resto.
            }
        }
        return result
    }
}
