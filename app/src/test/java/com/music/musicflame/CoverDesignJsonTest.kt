package com.music.musicflame

import com.music.musicflame.data.CoverDesign
import com.music.musicflame.data.CoverFigure
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guardar e importar diseños de carátula: un archivo dañado no debe romper la app. */
class CoverDesignJsonTest {

    private val star = CoverDesign(
        id = "a", name = "Estrella", figure = CoverFigure.STAR, sides = 7,
        roundness = 0.5f, transparency = 0.25f, depth = 0.75f, rotation = 90f
    )

    @Test
    fun savingAndReadingKeepsEveryField() {
        val heart = CoverDesign(id = "b", figure = CoverFigure.HEART)
        val json = CoverDesign.listToJson(listOf(star, heart))
        assertEquals(listOf(star, heart), CoverDesign.listFromJson(json))
    }

    @Test
    fun emptyOrBrokenTextGivesAnEmptyList() {
        for (bad in listOf(null, "", "   ", "no es json", "{}", "[1, 2")) {
            assertTrue("$bad", CoverDesign.listFromJson(bad).isEmpty())
        }
    }

    @Test
    fun repeatedIdsAndJunkEntriesAreDropped() {
        val json = """[1, {"id":"a","name":"uno"}, {"id":"a","name":"dos"}, {"name":"sin id"}]"""
        assertEquals(listOf("uno"), CoverDesign.listFromJson(json).map { it.name })
    }

    @Test
    fun designWithoutIdIsRejected() {
        assertNull(CoverDesign.fromJson(JSONObject("""{"name":"x"}""")))
    }

    @Test
    fun unknownFigureBecomesPolygonAndValuesAreClamped() {
        val d = CoverDesign.fromJson(JSONObject("""{"id":"a","figure":"DRAGON","sides":500}"""))!!
        assertEquals(CoverFigure.POLYGON, d.figure)
        assertEquals(12, d.sides)
    }

    @Test
    fun oldDesignsGetNeutralDepthAndRotation() {
        val d = CoverDesign.fromJson(JSONObject("""{"id":"a","sides":5}"""))!!
        assertEquals(CoverDesign.DEFAULT_DEPTH, d.depth, 0f)
        assertEquals(0f, d.rotation, 0f)
    }

    @Test
    fun longNamesAreCut() {
        val d = star.copy(name = "x".repeat(80)).sanitized()
        assertEquals(CoverDesign.MAX_NAME_LENGTH, d.name.length)
    }
}
