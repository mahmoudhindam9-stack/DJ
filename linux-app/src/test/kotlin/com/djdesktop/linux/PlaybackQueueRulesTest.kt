package com.djdesktop.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackQueueRulesTest {
    @Test
    fun orderedModeMovesForwardAndStopsAtEnd() {
        assertEquals(1, PlaybackQueueRules.nextIndex(3, 0, PlaybackMode.ORDER))
        assertEquals(2, PlaybackQueueRules.nextIndex(3, 1, PlaybackMode.ORDER))
        assertNull(PlaybackQueueRules.nextIndex(3, 2, PlaybackMode.ORDER))
    }

    @Test
    fun repeatAllWrapsAtBothEnds() {
        assertEquals(0, PlaybackQueueRules.nextIndex(3, 2, PlaybackMode.REPEAT_ALL))
        assertEquals(2, PlaybackQueueRules.previousIndex(3, 0, PlaybackMode.REPEAT_ALL))
    }

    @Test
    fun repeatOneRepeatsAutomaticallyButManualNextStillSkips() {
        assertEquals(1, PlaybackQueueRules.nextIndex(3, 1, PlaybackMode.REPEAT_ONE, automatic = true))
        assertEquals(2, PlaybackQueueRules.nextIndex(3, 1, PlaybackMode.REPEAT_ONE))
        assertEquals(0, PlaybackQueueRules.previousIndex(3, 1, PlaybackMode.REPEAT_ONE))
    }

    @Test
    fun shuffleNeverSelectsCurrentTrackWhenOtherTracksExist() {
        val next = PlaybackQueueRules.nextIndex(4, 1, PlaybackMode.SHUFFLE, randomPick = 1)
        assertNotEquals(1, next)
        assertEquals(2, next)
    }

    @Test
    fun queueStartsAtFirstTrackWhenNoCurrentIndexExists() {
        assertEquals(0, PlaybackQueueRules.nextIndex(2, -1, PlaybackMode.ORDER))
    }
}
