package com.music.musicflame.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface PlayEventDao {
    @Insert
    suspend fun insert(event: PlayEventEntity)

    @Query("SELECT COUNT(*) FROM play_events")
    suspend fun count(): Int

    /** Reproducciones por canción dentro de [from, to] (ms epoch). */
    @Query(
        "SELECT song_id AS songId, COUNT(*) AS plays FROM play_events " +
            "WHERE played_at BETWEEN :from AND :to GROUP BY song_id"
    )
    suspend fun playsBySong(from: Long, to: Long): List<SongPlays>
}
