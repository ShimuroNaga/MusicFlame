package com.music.musicflame

import com.music.musicflame.friends.PresenceLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Amigos: reglas de En línea / Desactivado y del envío que espera internet. */
class PresenceLogicTest {

    private val now = 1_000_000_000L

    @Test
    fun idleSyncIsSkippedOnlyWhenEverythingIsQuiet() {
        assertTrue(PresenceLogic.skipIdleSync(false, false, 2, false, now - 60_000L, now))
    }

    @Test
    fun onlineNeverSkipsSync() {
        assertFalse(PresenceLogic.skipIdleSync(true, false, 2, false, now - 60_000L, now))
    }

    @Test
    fun pendingChangeNeverSkipsSync() {
        assertFalse(PresenceLogic.skipIdleSync(false, true, 2, false, now - 60_000L, now))
    }

    @Test
    fun aVisibleFriendNeverSkipsSync() {
        assertFalse(PresenceLogic.skipIdleSync(false, false, 2, true, now - 60_000L, now))
    }

    @Test
    fun withoutFriendsLoadedItDoesSync() {
        assertFalse(PresenceLogic.skipIdleSync(false, false, 0, false, now - 60_000L, now))
    }

    @Test
    fun staleSyncIsRefreshedAfterTwelveHours() {
        assertFalse(PresenceLogic.skipIdleSync(false, false, 2, false, now - PresenceLogic.IDLE_RESYNC_MS - 1, now))
        assertFalse(PresenceLogic.skipIdleSync(false, false, 2, false, 0L, now))
    }

    @Test
    fun clockGoingBackwardsDoesNotSkip() {
        assertFalse(PresenceLogic.skipIdleSync(false, false, 2, false, now + 5_000L, now))
    }

    @Test
    fun permanentErrorsAreNotRetried() {
        assertFalse(PresenceLogic.isRetryable("not_registered"))
        assertFalse(PresenceLogic.isRetryable("invalid_token"))
        assertTrue(PresenceLogic.isRetryable("too_fast"))
        assertTrue(PresenceLogic.isRetryable("server"))
        assertTrue(PresenceLogic.isRetryable("503"))
        assertTrue(PresenceLogic.isRetryable(null))
    }

    @Test
    fun positionAdvancesOnlyWhilePlaying() {
        assertEquals(15_000L, PresenceLogic.adjustedPosition(10_000L, true, 100_000L, 105_000L))
        assertEquals(10_000L, PresenceLogic.adjustedPosition(10_000L, false, 100_000L, 105_000L))
        assertEquals(10_000L, PresenceLogic.adjustedPosition(10_000L, true, 105_000L, 100_000L))
        assertEquals(0L, PresenceLogic.adjustedPosition(-5L, false, 0L, 0L))
        assertEquals(36_000_000L, PresenceLogic.adjustedPosition(35_999_000L, true, 0L, 10_000L))
    }
}
