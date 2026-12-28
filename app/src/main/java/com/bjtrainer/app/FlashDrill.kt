package com.bjtrainer.app

import kotlin.random.Random

/** Immutable snapshot of a flash drill. */
data class Flash(
    val started: Boolean = false,
    val running: Boolean = false,
    /** Cards flashed since the last stop. */
    val cards: List<Card> = emptyList(),
    val runningCount: Int = 0,
    val countAtStart: Int = 0,
    val unseen: Int,
    val shuffled: Boolean = true,
) {
    val stopped get() = started && !running
}

/** Flashes cards from a shoe and stops after a random number of them. The count carries on between stops. */
class FlashDrill(val decks: Int, val penetration: Int, private val random: Random = Random.Default) {
    private val shoe = Shoe(decks, random)
    private var target = 0

    var state = Flash(unseen = shoe.remaining)
        private set

    /** Starts the next run, which will stop after a number of cards in [range]. */
    fun go(range: IntRange) {
        check(!state.running)
        val used = shoe.size - shoe.remaining
        // Shuffling early when the run might not fit means the end of the shoe never gives the stop away.
        val shuffle = used * 100 >= shoe.size * penetration || shoe.remaining < range.last
        if (shuffle) shoe.refill(emptyList())
        target = range.random(random)
        val count = if (shuffle) 0 else state.runningCount
        state = Flash(
            started = true, running = true, runningCount = count, countAtStart = count,
            unseen = shoe.remaining, shuffled = shuffle || used == 0,
        )
    }

    fun next(): Card {
        check(state.running && state.cards.size < target)
        val card = shoe.draw()
        state = state.copy(
            cards = state.cards + card,
            runningCount = state.runningCount + card.tag,
            unseen = shoe.remaining,
        )
        return card
    }

    /** Ends the run if its last card has been shown. */
    fun stopIfDue() {
        if (state.running && state.cards.size == target) state = state.copy(running = false)
    }
}
