package com.example.ui.reel

import com.example.ui.screens.player.seekTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class ReelMotionTest {
    @Test fun adjacentCardsTradeWidthContinuouslyInBothDirections() {
        assertEquals(1f, expansion(0f), 0f)
        assertEquals(0f, expansion(-1.1f), 0f)
        assertEquals(0f, expansion(1.1f), 0f)
        for (step in 0..100) {
            val travel = step / 100f
            assertEquals(expansion(travel), expansion(-travel), .0001f)
            assertEquals(1f, expansion(travel) + expansion(1f - travel), .0001f)
        }
    }

    @Test fun seekPreservesSubsecondsAndClampsToMediaBounds() {
        assertEquals(15370L, seekTarget(5370L, 1, 18200))
        assertEquals(18200L, seekTarget(15370L, 1, 18200))
        assertEquals(0L, seekTarget(5370L, -1, 18200))
        assertEquals(0L, seekTarget(5370L, 1, -1))
    }
}
