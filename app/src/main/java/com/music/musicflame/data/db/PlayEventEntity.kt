package com.music.musicflame.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una fila por cada reproducción (con fecha). song_stats solo guarda totales de toda la vida,
 * así que el Wrapped (que se calcula por rango de fechas) necesita este historial.
 */
@Entity(
    tableName = "play_events",
    indices = [Index(value = ["played_at"]), Index(value = ["song_id"])]
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "song_id") val songId: Long,
    @ColumnInfo(name = "played_at") val playedAt: Long
)

/** Resultado del GROUP BY de [PlayEventDao.playsBySong]. */
data class SongPlays(val songId: Long, val plays: Int)
