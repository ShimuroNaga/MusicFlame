package com.music.musicflame

import com.music.musicflame.data.Song
import com.music.musicflame.together.TogetherBatchLogic as B
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Presupuesto y orden del lote de "En compañía". */
class TogetherBatchLogicTest {

    private fun song(id: Long) = Song(id = id, title = "t$id", artist = "a", duration = 1L, path = "/$id.mp3")

    @Test
    fun budgetIncludesTheExactLimit() {
        assertTrue(B.fits(0L, B.BUDGET_BYTES))
        assertFalse(B.fits(1L, B.BUDGET_BYTES))
    }

    @Test
    fun tappedSongGoesFirst() {
        val list = listOf(song(1), song(2), song(3))
        assertEquals(listOf(3L, 1L, 2L), B.orderFor(list[2], list, setOf(1L, 2L, 3L)).map { it.id })
    }

    @Test
    fun uncheckedTappedSongKeepsListOrder() {
        val list = listOf(song(1), song(2), song(3))
        assertEquals(listOf(1L, 2L), B.orderFor(list[2], list, setOf(2L, 1L)).map { it.id })
    }
}
