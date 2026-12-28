package com.bjtrainer.app

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashDrillTest {
    @Test fun stopsAreRandomAndTheCountCarriesOn() {
        for (decks in listOf(1, 2, 4, 6, 8)) for (pen in listOf(50, 85)) for (run in FlashRun.entries) {
            val d = FlashDrill(decks, pen, Random(decks + pen))
            val lengths = mutableSetOf<Int>()
            var count = 0; var shuffles = 0
            repeat(3_000) {
                d.go(run.cards)
                if (d.state.shuffled) { count = 0; shuffles++ }
                assertEquals(count, d.state.countAtStart)
                while (d.state.running) { count += d.next().tag; d.stopIfDue() }
                assertEquals(count, d.state.runningCount)
                lengths += d.state.cards.size
            }
            assertEquals("every length in the range comes up, and no other", run.cards.toSet(), lengths)
            assertTrue(shuffles > 1)
        }
    }
}
