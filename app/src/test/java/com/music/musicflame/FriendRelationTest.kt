package com.music.musicflame

import com.music.musicflame.friends.FriendRelation
import org.junit.Assert.assertEquals
import org.junit.Test

class FriendRelationTest {

    @Test
    fun everySavedKeyIsReadBack() {
        for (r in FriendRelation.values()) assertEquals(r, FriendRelation.of(r.key))
    }

    @Test
    fun missingOrUnknownKeyMeansFriend() {
        assertEquals(FriendRelation.FRIEND, FriendRelation.of(null))
        assertEquals(FriendRelation.FRIEND, FriendRelation.of("jefe"))
    }
}
