package com.example.ui.reel

import org.junit.Assert.assertEquals
import org.junit.Test

class ReelExploreTest {
    @Test fun everyDirectionVisitsEveryTitleBeforeRepeating() {
        for (count in (1..200) + listOf(997, 4096)) {
            val stride = exploreStride(count)
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val seen = (0 until count).map { exploreIndex(it * dx, it * dy, stride, count) }.toSet()
                assertEquals(count, seen.size)
                assertEquals(0, exploreIndex(count * dx, count * dy, stride, count))
            }
        }
    }

    @Test fun crossingASeamKeepsTheSameNeighborAndReversesExactly() {
        val count = 157
        val stride = exploreStride(count)
        for (x in listOf(-8000, -1, 0, count - 1, count)) {
            for (y in -2..2) {
                val here = exploreIndex(x, y, stride, count)
                assertEquals((here + 1) % count, exploreIndex(x + 1, y, stride, count))
                assertEquals((here + count - stride) % count, exploreIndex(x, y - 1, stride, count))
                assertEquals(here, exploreIndex(x - stride, y + 1, stride, count))
            }
        }
    }
}
