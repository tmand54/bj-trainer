package com.bjtrainer.app

import kotlin.random.Random

enum class Suit(val glyph: String, val red: Boolean) {
    SPADES("♠", false), HEARTS("♥", true), CLUBS("♣", false), DIAMONDS("♦", true)
}

/** [rank] runs from 1 (ace) to 13 (king). */
data class Card(val rank: Int, val suit: Suit) {
    /** Blackjack value with the ace as 1. */
    val value get() = minOf(rank, 10)

    val label get() = when (rank) {
        1 -> "A"
        11 -> "J"
        12 -> "Q"
        13 -> "K"
        else -> rank.toString()
    }

    /** Hi-Lo tag. */
    val tag get() = when (value) {
        in 2..6 -> 1
        in 7..9 -> 0
        else -> -1
    }
}

fun List<Card>.isSoft(): Boolean = any { it.rank == 1 } && sumOf { it.value } + 10 <= 21

fun List<Card>.total(): Int = sumOf { it.value } + if (isSoft()) 10 else 0

fun Int.signed(): String = if (this > 0) "+$this" else if (this < 0) "−${-this}" else "0"

/** Running count per deck still unseen. */
fun trueCount(running: Int, unseen: Int): Double = if (unseen == 0) 0.0 else running * 52.0 / unseen

class Shoe(val decks: Int, private val random: Random) {
    val size = decks * 52
    private val cards = ArrayDeque<Card>()

    val remaining get() = cards.size

    init { refill(emptyList()) }

    /** Shuffles every card back in except [onTable], which are still in play. */
    fun refill(onTable: List<Card>) {
        val all = MutableList(0) { Card(1, Suit.SPADES) }
        repeat(decks) { for (s in Suit.entries) for (r in 1..13) all += Card(r, s) }
        onTable.forEach { all -= it }
        all.shuffle(random)
        cards.clear()
        cards.addAll(all)
    }

    fun draw(): Card = cards.removeFirst()

    /** Puts known cards on top of the shoe, for tests. */
    internal fun stack(top: List<Card>) = top.asReversed().forEach { cards.addFirst(it) }
}
