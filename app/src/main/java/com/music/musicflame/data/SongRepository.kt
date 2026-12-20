package com.music.musicflame.data

import android.content.ContentUris
import com.music.musicflame.R
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File

fun loadSongsFromDevice(context: Context, includeGenres: Boolean = true): List<Song> {
    val songs = mutableListOf<Song>()
    val settingsRepo = SettingsRepository(context)
    // Carátulas y nombres personalizados por el usuario (ver SongCustomizationRepository).
    // Se aplican aquí para que TODAS las pantallas (canciones, álbumes, playlists, mix...)
    // muestren siempre la versión personalizada sin tener que tocarlas una por una.
    val customizations = SongCustomizationRepository(context).getAll()

    val minSeconds = settingsRepo.getDurationFilterMin()
    val maxSeconds = settingsRepo.getDurationFilterMax()
    val filterMode = settingsRepo.getDurationFilterMode()

    val minMs = minSeconds * 1000L
    val maxMs = if (maxSeconds == Int.MAX_VALUE) Long.MAX_VALUE else maxSeconds * 1000L

    // Formatos que el usuario decidió ocultar desde "Formatos de audio a
    // escuchar" (Ajustes > Canciones). Se filtra aquí, en el único punto de
    // carga de la biblioteca, para que SongScreen, AlbumScreen, búsquedas,
    // etc. nunca vean canciones de un formato oculto (ver SongLibraryHolder).
    val hiddenAudioFormats = settingsRepo.getHiddenAudioFormats()

    // Género: en Android 11+ (minSdk 31) MediaStore.Audio.Media.GENRE viene en la MISMA
    // consulta de canciones (1 query en total). Antes se hacía 1 query extra POR CADA género
    // (MediaStore.Audio.Genres + Members), un N+1 que tardaba segundos con muchos géneros.
    // Solo si el dispositivo/ROM no soporta la columna se usa ese camino viejo como respaldo.
    var genreInline = includeGenres

    val baseProjection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATA,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.YEAR
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

    val cursor = if (genreInline) {
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                baseProjection + MediaStore.Audio.Media.GENRE, selection, null, null
            )
        } catch (e: IllegalArgumentException) { com.music.musicflame.data.AppLog.caught(e);
            genreInline = false
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, baseProjection, selection, null, null
            )
        }
    } else {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, baseProjection, selection, null, null
        )
    }
    // Respaldo (rarísimo): solo si pidieron géneros y la columna directa no existe.
    val legacyGenres = if (includeGenres && !genreInline) loadGenreMapPerGenre(context) else emptyMap()

    cursor?.use {
        val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durationCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val pathCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        val albumIdCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val dateAddedCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val yearCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
        val genreCol = if (genreInline) it.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1

        while (it.moveToNext()) {
            val duration = it.getLong(durationCol)
            val fallsInsideRange = duration in minMs..maxMs
            val matchesDurationFilter = if (filterMode == "only") fallsInsideRange else !fallsInsideRange

            val path = it.getString(pathCol) ?: ""
            val rawExtension = path.substringAfterLast('.', "").lowercase()
            val isHiddenFormat = rawExtension.isNotEmpty() &&
                AudioFormatCatalog.canonicalExtension(rawExtension) in hiddenAudioFormats

            val shouldInclude = matchesDurationFilter && !isHiddenFormat

            if (shouldInclude) {
                val id = it.getLong(idCol)
                val albumId = it.getLong(albumIdCol)
                val defaultAlbumArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"), albumId
                ).toString()

                val customization = customizations[id]
                val year = it.getInt(yearCol).takeIf { y -> y > 0 }
                val genre = if (genreCol >= 0) {
                    it.getString(genreCol)?.trim()?.takeIf { g -> g.isNotEmpty() }
                } else {
                    legacyGenres[id]
                }

                songs.add(
                    Song(
                        id = id,
                        title = customization?.title ?: (it.getString(titleCol) ?: context.getString(R.string.common_unknown)),
                        artist = customization?.artist ?: (it.getString(artistCol) ?: context.getString(R.string.common_unknown_artist)),
                        album = customization?.album ?: (it.getString(albumCol) ?: context.getString(R.string.common_unknown)),
                        duration = duration,
                        path = path,
                        albumArtUri = customization?.coverUri ?: defaultAlbumArtUri,
                        hasCustomCover = customization?.coverUri != null,
                        displayTitleFormatted = customization?.displayTitleFormatted,
                        dateAdded = it.getLong(dateAddedCol),
                        // youtubeVideoId queda null para canciones locales, es lo esperado
                        year = year,
                        genre = genre
                    )
                )
            }
        }
    }
    return songs
}

/**
 * Mapa songId -> género con UNA sola query (columna Media.GENRE, Android 11+). Si el dispositivo
 * no la soporta cae al recorrido por género de [loadGenreMapPerGenre].
 */
internal fun loadGenreMapFromDevice(context: Context): Map<Long, String> {
    return try {
        val result = HashMap<Long, String>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.GENRE),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val genreCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.GENRE)
            while (c.moveToNext()) {
                val g = c.getString(genreCol)?.trim()
                if (!g.isNullOrEmpty()) result[c.getLong(idCol)] = g
            }
        }
        result
    } catch (e: IllegalArgumentException) { com.music.musicflame.data.AppLog.caught(e);
        loadGenreMapPerGenre(context)
    }
}

/**
 * Recorre MediaStore.Audio.Genres y, para cada género, sus canciones miembro
 * (MediaStore.Audio.Genres.Members), armando un mapa songId -> nombre de género.
 * No todos los archivos tienen género etiquetado; los que no aparecen en este
 * mapa simplemente no tendrán filtro de género disponible.
 */
internal fun loadGenreMapPerGenre(context: Context): Map<Long, String> {
    val result = mutableMapOf<Long, String>()
    try {
        val genresCursor = context.contentResolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
            null, null, null
        )
        genresCursor?.use { gc ->
            val genreIdCol = gc.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val genreNameCol = gc.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (gc.moveToNext()) {
                val genreId = gc.getLong(genreIdCol)
                val genreName = gc.getString(genreNameCol)?.trim()
                if (genreName.isNullOrEmpty()) continue

                val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                val membersCursor = context.contentResolver.query(
                    membersUri,
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null, null, null
                )
                membersCursor?.use { mc ->
                    val audioIdCol = mc.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (mc.moveToNext()) {
                        result[mc.getLong(audioIdCol)] = genreName
                    }
                }
            }
        }
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        // Si el dispositivo/fabricante no soporta bien esta tabla, simplemente
        // no habrá filtro de género disponible en vez de romper la carga de canciones.
        e.printStackTrace()
    }
    return result
}

/** Metadatos ORIGINALES de una canción en MediaStore (ignorando cualquier personalización). */
data class OriginalSongMeta(val title: String, val artist: String, val album: String)

/**
 * Consulta a MediaStore título, artista y álbum ORIGINALES de una canción en un solo cursor
 * (un único round-trip al ContentResolver en vez de tres).
 */
fun getOriginalSongMeta(context: Context, songId: Long): OriginalSongMeta {
    val unknown = context.getString(R.string.common_unknown)
    val unknownArtist = context.getString(R.string.common_unknown_artist)
    val projection = arrayOf(
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM
    )
    val selection = "${MediaStore.Audio.Media._ID} = ?"
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection, selection, arrayOf(songId.toString()), null
    )?.use { c ->
        if (c.moveToFirst()) {
            return OriginalSongMeta(
                title = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)) ?: unknown,
                artist = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)) ?: unknownArtist,
                album = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)) ?: unknown
            )
        }
    }
    return OriginalSongMeta(unknown, unknownArtist, unknown)
}

/** Título ORIGINAL de una canción. Atajo sobre [getOriginalSongMeta]. */
fun getOriginalSongTitle(context: Context, songId: Long): String = getOriginalSongMeta(context, songId).title

/** Artista ORIGINAL de una canción. Atajo sobre [getOriginalSongMeta]. */
fun getOriginalSongArtist(context: Context, songId: Long): String = getOriginalSongMeta(context, songId).artist

/** Álbum ORIGINAL de una canción. Atajo sobre [getOriginalSongMeta]. */
fun getOriginalSongAlbum(context: Context, songId: Long): String = getOriginalSongMeta(context, songId).album

/**
 * Escanea MediaStore y devuelve el set de extensiones de audio (canónicas,
 * ver AudioFormatCatalog) presentes en el dispositivo, SIN aplicar el
 * filtro de duración ni el de formatos ocultos — es justo lo contrario:
 * sirve para que el selector "Formatos de audio a escuchar" (Ajustes >
 * Canciones) sepa qué formatos existen de verdad en la biblioteca del
 * usuario, incluyendo los que él mismo ya ocultó, para poder listarlos y
 * dejarlo reactivarlos si quiere.
 */
fun detectPresentAudioExtensions(context: Context): Set<String> {
    val result = mutableSetOf<String>()
    val projection = arrayOf(MediaStore.Audio.Media.DATA)
    val cursor = context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null
    )
    cursor?.use {
        val pathCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        while (it.moveToNext()) {
            val path = it.getString(pathCol) ?: continue
            val rawExtension = path.substringAfterLast('.', "").lowercase()
            if (rawExtension.isNotEmpty()) {
                result.add(AudioFormatCatalog.canonicalExtension(rawExtension))
            }
        }
    }
    return result
}

/** Consulta a MediaStore la carátula ORIGINAL (por álbum) de una canción, sin personalización. */
fun getDefaultAlbumArtUri(context: Context, songId: Long): String? {
    val projection = arrayOf(MediaStore.Audio.Media.ALBUM_ID)
    val selection = "${MediaStore.Audio.Media._ID} = ?"
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection, selection, arrayOf(songId.toString()), null
    )?.use { c ->
        if (c.moveToFirst()) {
            val albumId = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID))
            return ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"), albumId
            ).toString()
        }
    }
    return null
}