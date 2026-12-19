package com.example.ui.reel

import org.junit.Assert.*
import org.junit.Test

class ReelNavigationTest {
    @Test fun personSearchAndSeriesCreditsDecodeWithTheAppAdapter() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory()).build()
        val item = moshi.adapter(com.example.api.TmdbItemDto::class.java).fromJson(
            """{"id":101,"media_type":"person","known_for":[{"id":123,"media_type":"tv","name":"Sample"}]}"""
        )
        assertEquals("Sample", item?.knownFor?.single()?.name)
        val credits = moshi.adapter(com.example.api.TmdbTitleCredits::class.java).fromJson(
            """{"created_by":[{"name":"Sam"}],"credits":{"cast":[{"name":"Alex","profile_path":"/sample.jpg"}]}}"""
        )
        assertEquals("Sam", credits?.creators?.single()?.name)
        assertEquals("/sample.jpg", credits?.credits?.cast?.single()?.profilePath)
    }

    @Test fun partialLastStripIsFilledWithNeighbors() {
        assertEquals(1, filmWindowStart(11, 12))
        assertEquals(0, filmWindowStart(0, 1))
        assertEquals(22, filmWindowStart(27, 40))
        assertEquals(listOf(4, 3, 4), filmSlots(11).groupBy { it.col }.values.map { it.size })
    }

    @Test fun arrowsStayInCatalogAndEveryTitleIsReachable() {
        for (count in 1..74) {
            val visited = mutableSetOf(0)
            val queue = ArrayDeque(listOf(0))
            while (queue.isNotEmpty()) {
                val index = queue.removeFirst()
                val start = filmWindowStart(index, count)
                assertTrue(index - start in filmSlots(minOf(11, count)).indices)
                for ((x, y) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                    val next = moveFilm(index, count, x, y)
                    assertTrue(next in 0 until count)
                    if (visited.add(next)) queue.add(next)
                }
            }
            assertEquals(count, visited.size)
        }
    }

    @Test fun elapsedTimeAndRingHandleMissingOrStaleProgress() {
        assertEquals(0f, watchFraction(390, 0), 0f)
        assertEquals(0f, watchFraction(-1, 1000), 0f)
        assertEquals(1f, watchFraction(201, 200), 0f)
        assertEquals(.25f, watchFraction(100, 400), 0f)
        assertEquals("00:00", watchTime(-3))
        assertEquals("42:18", watchTime(2538000))
        assertEquals("2:44:00", watchTime(9840000))
    }
}
